package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.sim.Command
import io.github.hoford.siegeweave.sim.CommandFeed
import io.github.hoford.siegeweave.sim.Simulation
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val WATCH = 0x53570101
private const val LIMIT = 3
private const val BACKLOG = 120

/** Separate read-only TCP stream. No spectator input enters the player session. */
class SpectatorHost(
    address: InetAddress,
    private val identity: LocalIdentity,
    private val allowed: (InetAddress) -> Boolean,
) : Closeable {
    private class Viewer(val socket: Socket) {
        val packets = ArrayBlockingQueue<ByteArray>(BACKLOG)
        @Volatile var ready = false
        var joined = false
    }

    private val viewers = CopyOnWriteArrayList<Viewer>()
    private val listener = ServerSocket(0, LIMIT, address)
    val address = address.hostAddress
    val port get() = listener.localPort
    val count get() = viewers.count { it.ready }

    init {
        thread(isDaemon = true, name = "watch-accept") {
            while (!listener.isClosed) {
                val socket = runCatching { listener.accept() }.getOrNull() ?: break
                if (!allowed(socket.inetAddress) || viewers.size >= LIMIT || listener.isClosed) {
                    socket.close()
                    continue
                }
                val viewer = Viewer(socket)
                viewers.add(viewer)
                thread(isDaemon = true, name = "watch-writer") {
                    try {
                        socket.use {
                            it.soTimeout = 4000
                            it.tcpNoDelay = true
                            val input = DataInputStream(it.getInputStream())
                            val output = DataOutputStream(it.getOutputStream().buffered())
                            if (input.readInt() != WATCH || input.readUTF() != identity.appVersion ||
                                input.readUTF() != identity.contentHash
                            ) return@use
                            viewer.ready = true
                            while (!listener.isClosed && !it.isClosed) {
                                val bytes = viewer.packets.poll(1, TimeUnit.SECONDS)
                                // Empty frames keep paused matches alive and detect disconnected screens.
                                output.writeInt(bytes?.size ?: 0)
                                if (bytes != null) output.write(bytes)
                                output.flush()
                            }
                        }
                    } catch (_: java.io.IOException) {
                        // A spectator leaving never interrupts a player.
                    } finally {
                        viewers.remove(viewer)
                    }
                }
            }
        }
    }

    /** Render thread only. Called before stepping, including while paused. */
    fun admit(sim: Simulation) {
        if (viewers.none { it.ready && !it.joined }) return
        val setup = sim.setup
        val start = Protocol.encode(Message.Start(setup.seed, setup.mission.number, setup.difficulty.id, false))
        val snapshot = Protocol.encode(Message.Snapshot(setup.players, sim.tick, 0, 0, sim.save(), emptyList()))
        for (v in viewers) {
            if (v.ready && !v.joined) {
                v.packets.add(start)
                v.packets.add(snapshot)
                v.joined = true
            }
        }
    }

    /** Encode once regardless of screen count. Never wait for a slow screen. */
    fun publish(tick: Int, commands: List<Command>) {
        if (viewers.isEmpty()) return
        val bytes = Protocol.encode(Message.Cmd(tick, commands))
        for (v in viewers) {
            if (v.joined && !v.packets.offer(bytes)) {
                viewers.remove(v)
                runCatching { v.socket.close() }.getOrDefault(Unit)
            }
        }
    }

    override fun close() {
        listener.close()
        viewers.forEach { runCatching { it.socket.close() }.getOrDefault(Unit) }
    }
}

class SpectatorFeed : CommandFeed, Closeable {
    private val socket = Socket()
    private val frames = ArrayBlockingQueue<Message.Cmd>(BACKLOG)
    @Volatile var disconnected = false
        private set
    val queued get() = frames.size

    /** Blocking network loop. The caller constructs the local simulation from the first two frames. */
    fun receive(
        endpoint: InetSocketAddress,
        identity: LocalIdentity,
        start: (Message.Start, Message.Snapshot) -> Unit,
    ) {
        try {
            socket.connect(endpoint, 4000)
            socket.soTimeout = 6000
            val out = DataOutputStream(socket.getOutputStream())
            out.writeInt(WATCH)
            out.writeUTF(identity.appVersion)
            out.writeUTF(identity.contentHash)
            out.flush()
            val input = DataInputStream(socket.getInputStream().buffered())
            fun next(): Message {
                while (true) {
                    val n = input.readInt()
                    if (n == 0) continue
                    require(n in 1..(1 shl 20))
                    return Protocol.decode(ByteArray(n).also(input::readFully))
                }
            }
            val info = next() as Message.Start
            val snapshot = next() as Message.Snapshot
            require(snapshot.epoch in 1..3 && snapshot.tick >= 0)
            start(info, snapshot)
            var tick = snapshot.tick
            while (!socket.isClosed) {
                val step = next() as Message.Cmd
                require(step.applyTick == tick++)
                if (!frames.offer(step, 2, TimeUnit.SECONDS)) break
            }
        } finally {
            disconnected = true
            socket.close()
        }
    }

    override fun ready(tick: Int) = frames.peek()?.applyTick == tick
    override fun take(tick: Int) = frames.remove().commands
    override fun submit(tick: Int, command: Command) = -1
    override fun stepped(sim: Simulation) {}
    override fun close() = socket.close()
}
