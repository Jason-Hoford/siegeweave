package io.github.hoford.siegeweave.net

/** Seat comes from the host's approved Wi-Fi ticket, never a command supplied by a guest. */
class TrioGuest(
    val seat: Int,
    private val wire: Transport,
) : Transport by wire {
    init {
        require(seat == 1 || seat == 3)
    }
}

/** One listener, two independent TCP writers. Alternate readers so neither can monopolize a frame. */
class TrioHost(
    private val first: Transport,
    private val second: Transport,
) : Transport {
    var source = 1
        private set
    override val open: Boolean get() = first.open && second.open
    override val pending: Int get() = maxOf(first.pending, second.pending)

    private fun peer(seat: Int) = if (seat == 1) first else second

    override fun send(frame: ByteArray) {
        first.send(frame)
        second.send(frame)
    }

    fun relay(frame: ByteArray) = peer(4 - source).send(frame)

    fun reply(frame: ByteArray) = peer(source).send(frame)

    override fun poll(): ByteArray? {
        repeat(2) {
            source = 4 - source
            peer(source).poll()?.let { return it }
        }
        return null
    }

    override fun close() {
        first.close()
        second.close()
    }
}
