package io.github.hoford.siegeweave.render

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.utils.ScreenUtils

/** Plain dark, behind the full-screen menus. */
class BackdropScreen : ScreenAdapter() {
    override fun render(delta: Float) = ScreenUtils.clear(0.06f, 0.08f, 0.11f, 1f)
}
