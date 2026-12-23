package io.github.hoford.siegeweave.render

/** Five seconds at up to 240 Hz. No per-frame allocations and no samples from the victory screen. */
internal class FrameWindow {
    private val micros = IntArray(1536)
    private var count = 0
    private var slow = 0
    private var severe = 0

    fun add(delta: Float) {
        if (delta <= 0f || count == micros.size) return
        micros[count++] = (delta * 1_000_000).toInt()
        if (delta > 0.033f) slow++
        if (delta > 0.050f) severe++
    }

    fun report(): String {
        if (count == 0) return "empty"
        micros.sort(0, count)

        fun percentile(p: Int) = micros[(count * p - 1) / 100]
        val result =
            "frames=$count p50us=${percentile(50)} p95us=${percentile(95)} p99us=${percentile(99)}" +
                " worstUs=${micros[count - 1]} over33=$slow over50=$severe"
        count = 0
        slow = 0
        severe = 0
        return result
    }
}
