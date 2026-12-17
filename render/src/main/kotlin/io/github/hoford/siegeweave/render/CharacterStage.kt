package io.github.hoford.siegeweave.render

/**
 * Where the few things drawn as live RemoteCompose documents are each frame: cores, ships and minerals. The app
 * shows each as an animated document in an Android view on top of the libGDX map.
 *
 * The render thread fills a frame while it draws ([begin], [add], [publish]); the UI thread reads the latest one
 * once per display frame ([read]). Positions are view pixels, y down.
 */
class CharacterStage(
    private val capacity: Int = 64,
) {
    class Frame(
        capacity: Int,
    ) {
        var count = 0
        val id = IntArray(capacity)

        /** One of the constants below. */
        val doc = IntArray(capacity)
        val x = FloatArray(capacity)
        val y = FloatArray(capacity)

        /** Side of the document's square, in pixels. */
        val size = FloatArray(capacity)
        val team = IntArray(capacity)
        val secondPilot = BooleanArray(capacity)

        /** Degrees clockwise from up the screen. */
        val heading = FloatArray(capacity)
        val thrust = FloatArray(capacity)

        /** A drop in this since the last frame is a hit. */
        val health = FloatArray(capacity)
        val alpha = FloatArray(capacity)
    }

    private val lock = Any()
    private var back = Frame(capacity)
    private var front = Frame(capacity)

    private var clearLeft = Float.MAX_VALUE
    private var clearBottom = 0f

    /** Render thread: the corner of the screen right of [left] and above [bottom] stays empty, for the small map. */
    fun keepClear(
        left: Float,
        bottom: Float,
    ) {
        clearLeft = left
        clearBottom = bottom
    }

    /** Render thread: starts this frame's list. */
    fun begin() {
        back.count = 0
    }

    /** Render thread: one document. Dropped silently past the capacity. */
    fun add(
        id: Int,
        doc: Int,
        x: Float,
        y: Float,
        size: Float,
        team: Int = 0,
        secondPilot: Boolean = false,
        heading: Float = 0f,
        thrust: Float = 0f,
        health: Float = 1f,
        alpha: Float = 1f,
    ) {
        val f = back
        val i = f.count
        if (i >= capacity || (x + size * 0.4f > clearLeft && y - size * 0.4f < clearBottom)) return
        f.id[i] = id
        f.doc[i] = doc
        f.x[i] = x
        f.y[i] = y
        f.size[i] = size
        f.team[i] = team
        f.secondPilot[i] = secondPilot
        f.heading[i] = heading
        f.thrust[i] = thrust
        f.health[i] = health
        f.alpha[i] = alpha
        f.count = i + 1
    }

    /** Render thread: makes the list just filled the one readers see. */
    fun publish() {
        synchronized(lock) {
            val f = front
            front = back
            back = f
        }
    }

    /** Render thread: nothing is on stage any more. */
    fun clear() {
        keepClear(Float.MAX_VALUE, 0f)
        begin()
        publish()
    }

    /** UI thread: hands [block] the latest frame, valid only inside the call. */
    fun read(block: (Frame) -> Unit) = synchronized(lock) { block(front) }

    companion object {
        const val CORE: Int = 0
        const val SHIP: Int = 1
        const val ORE: Int = 2
        const val ORE_RICH: Int = 3

        /** Documents by the constants above. */
        val DOCUMENTS: List<String> = listOf("core", "ship", "ore", "ore_rich")

        fun coreId(team: Int): Int = -1 - team

        fun shipId(seat: Int): Int = -10 - seat
    }
}
