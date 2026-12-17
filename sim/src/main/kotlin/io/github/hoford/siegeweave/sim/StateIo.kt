package io.github.hoford.siegeweave.sim

/**
 * One pass over the simulation's state. Saving, loading and hashing all run the same code
 * (`x = io.int(x)`): a writer hands back what it was given, and a reader hands back what was saved. So a field
 * cannot be saved and then forgotten on load.
 */
interface StateIo {
    /** True when the values handed back are the ones to keep. */
    val loading: Boolean

    fun int(v: Int): Int
}

internal fun StateIo.long(v: Long): Long {
    val high = int((v ushr 32).toInt())
    val low = int(v.toInt())
    return (high.toLong() shl 32) or (low.toLong() and 0xFFFFFFFFL)
}

internal fun StateIo.bool(v: Boolean): Boolean = int(if (v) 1 else 0) != 0

internal fun StateIo.ints(
    a: IntArray,
    count: Int = a.size,
) {
    for (i in 0 until count) a[i] = int(a[i])
}

internal class StateWriter : StateIo {
    private var data = IntArray(4096)
    private var size = 0
    override val loading: Boolean get() = false

    override fun int(v: Int): Int {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = v
        return v
    }

    fun result(): IntArray = data.copyOf(size)
}

internal class StateReader(
    private val data: IntArray,
) : StateIo {
    private var at = 0
    override val loading: Boolean get() = true

    override fun int(v: Int): Int {
        require(at < data.size) { "saved state is too short" }
        return data[at++]
    }

    val finished: Boolean get() = at == data.size
}

/** FNV-1a over the state's ints. */
internal class StateHasher : StateIo {
    var hash: Long = BASIS
        private set
    override val loading: Boolean get() = false

    fun reset() {
        hash = BASIS
    }

    override fun int(v: Int): Int {
        hash = (hash xor (v.toLong() and 0xFFFFFFFFL)) * PRIME
        hash = hash xor (hash ushr 29)
        return v
    }

    private companion object {
        val BASIS: Long = 0xCBF29CE484222325uL.toLong()
        const val PRIME: Long = 0x100000001B3L
    }
}
