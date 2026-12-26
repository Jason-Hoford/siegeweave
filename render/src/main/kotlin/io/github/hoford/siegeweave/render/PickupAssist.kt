package io.github.hoford.siegeweave.render

/** A manual drop suppresses auto-grab until the pilot leaves the mineral cluster. */
internal class PickupAssist {
    private var released = false

    fun dropped() {
        released = true
    }

    fun approach(oreId: Int?): Boolean {
        if (oreId == null) released = false
        return oreId != null && !released
    }
}
