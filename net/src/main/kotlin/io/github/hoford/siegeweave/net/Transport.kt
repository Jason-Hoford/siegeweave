package io.github.hoford.siegeweave.net

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * A reliable, ordered link to the other phone that carries whole frames. Nothing here blocks: [send] queues
 * and [poll] returns at once, so the render thread can use it directly.
 */
interface Transport {
    /** False once the link has failed or been closed. Frames already received can still be polled. */
    val open: Boolean
    val pending: Int get() = 0

    fun send(frame: ByteArray)

    /** The next received frame, or null if none is waiting. */
    fun poll(): ByteArray?

    fun close()
}

/**
 * A [Transport] over any pair of byte streams: a TCP socket here, a Bluetooth RFCOMM socket in the app.
 * Frames are length-prefixed (4 bytes, big endian). A reader thread and a writer thread do the blocking I/O.
 */
class StreamTransport(
    input: InputStream,
    output: OutputStream,
    name: String,
    /** Closes the underlying socket. Called once. */
    private val closeStreams: () -> Unit,
) : Transport {
    private val incoming = LinkedBlockingQueue<ByteArray>(QUEUE_LIMIT)
    private val bufferedBytes = AtomicInteger()
    override val pending: Int get() = outgoing.size
    private val outgoing = LinkedBlockingQueue<ByteArray>(QUEUE_LIMIT)

    @Volatile
    override var open: Boolean = true
        private set

    private val reader =
        Thread({
            try {
                val data = DataInputStream(input.buffered())
                while (open) {
                    val length = data.readInt()
                    if (length < 0 || length > MAX_FRAME) throw IOException("bad frame length $length")
                    if (bufferedBytes.addAndGet(length) > 4 * MAX_FRAME) throw IOException("inbound data limit")
                    val frame = ByteArray(length)
                    data.readFully(frame)
                    if (!incoming.offer(frame)) throw IOException("inbound queue full")
                }
            } catch (_: IOException) {
                // The link is gone; fall through to close.
            }
            close()
        }, "$name-read")

    private val writer =
        Thread({
            try {
                val data = DataOutputStream(output.buffered())
                while (open) {
                    val frame = outgoing.take()
                    if (frame === STOP) break
                    data.writeInt(frame.size)
                    data.write(frame)
                    // Send at once when nothing else is waiting: lockstep frames are small and urgent.
                    if (outgoing.isEmpty()) data.flush()
                }
            } catch (_: IOException) {
                // As above.
            } catch (_: InterruptedException) {
                // Closing.
            }
            close()
        }, "$name-write")

    init {
        reader.isDaemon = true
        writer.isDaemon = true
        reader.start()
        writer.start()
    }

    override fun send(frame: ByteArray) {
        if (open && !outgoing.offer(frame)) close()
    }

    override fun poll(): ByteArray? {
        val frame = incoming.poll() ?: return null
        bufferedBytes.addAndGet(-frame.size)
        return frame
    }

    override fun close() {
        synchronized(this) {
            if (!open) return
            open = false
        }
        outgoing.offer(STOP)
        try {
            closeStreams()
        } catch (_: IOException) {
            // Already closed.
        }
    }

    companion object {
        /** Largest frame accepted. A snapshot of a busy level is a few kilobytes. */
        const val MAX_FRAME: Int = 1 shl 20
        private const val QUEUE_LIMIT = 256
        private val STOP = ByteArray(0)
    }
}

/** TCP sockets as transports, for emulators, tests and phones joined through `adb forward`. */
object Tcp {
    fun listen(port: Int): ServerSocket = ServerSocket(port)

    /** Waits for one joiner. Blocks. */
    fun accept(server: ServerSocket): Transport = wrap(server.accept(), "tcp-host")

    /** Connects to a host. Blocks for up to [timeoutMillis]. */
    fun connect(
        host: String,
        port: Int,
        timeoutMillis: Int = 5000,
    ): Transport {
        val socket = Socket()
        socket.connect(InetSocketAddress(host, port), timeoutMillis)
        return wrap(socket, "tcp-join")
    }

    fun wrap(
        socket: Socket,
        name: String,
    ): Transport {
        socket.tcpNoDelay = true
        return StreamTransport(socket.getInputStream(), socket.getOutputStream(), name) { socket.close() }
    }
}

/** Two transports joined in memory, for tests. */
class PipeTransport private constructor(
    private val inbox: ConcurrentLinkedQueue<ByteArray>,
    private val outbox: ConcurrentLinkedQueue<ByteArray>,
    private val state: BooleanArray,
) : Transport {
    override val open: Boolean get() = state[0]

    /** While true, sent frames are thrown away, as if the link had silently died. */
    var dropping: Boolean = false

    override fun send(frame: ByteArray) {
        if (open && !dropping) outbox += frame
    }

    override fun poll(): ByteArray? = inbox.poll()

    override fun close() {
        state[0] = false
    }

    companion object {
        fun pair(): Pair<PipeTransport, PipeTransport> {
            val a = ConcurrentLinkedQueue<ByteArray>()
            val b = ConcurrentLinkedQueue<ByteArray>()
            val state = booleanArrayOf(true)
            return Pair(PipeTransport(a, b, state), PipeTransport(b, a, state))
        }
    }
}
