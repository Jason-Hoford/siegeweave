package io.github.hoford.siegeweave.net

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/** Only accept literal addresses on the current private IPv4 subnet. Never resolve arbitrary DNS input. */
class LocalNetwork(
    val address: Inet4Address,
    private val prefix: Int,
) {
    init {
        require(address.isSiteLocalAddress && prefix in 1..30)
    }

    fun contains(other: InetAddress): Boolean {
        if (other !is Inet4Address || !other.isSiteLocalAddress || other == address) return false
        val a = address.address
        val b = other.address
        return (0 until prefix).all { bit ->
            val mask = 128 shr (bit % 8)
            (a[bit / 8].toInt() and mask) == (b[bit / 8].toInt() and mask)
        }
    }

    fun parse(text: String): java.net.InetSocketAddress? {
        val port = text.substringAfter(':', "").toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
        val parts = text.substringBefore(':').split('.')
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for ((i, part) in parts.withIndex()) {
            val n = part.toIntOrNull() ?: return null
            if (n !in 0..255 || n.toString() != part) return null
            bytes[i] = n.toByte()
        }
        return InetAddress.getByAddress(bytes).takeIf(::contains)?.let { java.net.InetSocketAddress(it, port) }
    }
}

/**
 * Before starting the game protocol, compare a short number on both screens.
 * The ticket lives for this room only. This is for trusted local Wi-Fi, with no encryption.
 */
class RoomGate(
    private val game: UUID,
    private val trio: Boolean = false,
) {
    private val partners = mutableMapOf<UUID, Pair<InetAddress, Int>>()
    var assignedSeat = 1
        private set

    fun releaseWaitingSeat(seat: Int) {
        partners.entries.removeAll { it.value.second == seat }
    }

    private var refused: UUID? = null

    class Declined : IOException()

    fun accept(
        socket: Socket,
        active: () -> Boolean,
        prompt: (String, (Boolean) -> Unit) -> Unit,
    ): Boolean {
        socket.soTimeout = 3000
        val input = DataInputStream(socket.getInputStream())
        if (input.readInt() != MAGIC || UUID(input.readLong(), input.readLong()) != game) return false
        val ticket = UUID(input.readLong(), input.readLong())
        if (ticket == refused) {
            socket.getOutputStream().write(NO)
            return false
        }
        if (ticket !in partners) {
            if (partners.size >= if (trio) 2 else 1) {
                socket.getOutputStream().write(NO)
                return false
            }
            val decision = ArrayBlockingQueue<Boolean>(1)
            prompt(code(ticket)) { decision.offer(it) }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
            while (true) {
                if (!active() || System.nanoTime() >= deadline) return false
                val approved = decision.poll(150, TimeUnit.MILLISECONDS) ?: continue
                if (!approved) {
                    refused = ticket
                    socket.getOutputStream().write(NO)
                    return false
                }
                break
            }
        } else if (socket.inetAddress != partners[ticket]?.first) {
            return false
        }
        assignedSeat = partners[ticket]?.second ?: if (partners.values.any { it.second == 1 }) 3 else 1
        socket.getOutputStream().write(
            if (!trio) {
                YES
            } else if (assignedSeat == 1) {
                FIRST
            } else {
                SECOND
            },
        )
        if (input.read() != YES) return false
        partners[ticket] = socket.inetAddress to assignedSeat
        socket.soTimeout = 0
        return true
    }

    companion object {
        private const val MAGIC = 0x43504C31
        private const val YES = 1
        private const val NO = 2
        private const val FIRST = 3
        private const val SECOND = 4

        fun code(ticket: UUID): String =
            ((ticket.leastSignificantBits and Long.MAX_VALUE) % 1000000).toString().padStart(6, '0')

        fun request(
            socket: Socket,
            game: UUID,
            ticket: UUID,
        ): Int {
            // Two simultaneous requests may wait for two consecutive approval dialogs.
            socket.soTimeout = 70000
            val out = DataOutputStream(socket.getOutputStream())
            out.writeInt(MAGIC)
            out.writeLong(game.mostSignificantBits)
            out.writeLong(game.leastSignificantBits)
            out.writeLong(ticket.mostSignificantBits)
            out.writeLong(ticket.leastSignificantBits)
            out.flush()
            val seat =
                when (socket.getInputStream().read()) {
                    YES -> 0
                    FIRST -> 1
                    SECOND -> 3
                    NO -> throw Declined()
                    else -> throw IOException("Room unavailable")
                }
            out.writeByte(YES)
            out.flush()
            socket.soTimeout = 0
            return seat
        }
    }
}
