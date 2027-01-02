package io.github.hoford.siegeweave.app

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Android views for local controller feedback and TV remote navigation. No simulation authority. */
internal class PlayOverlay(private val root: FrameLayout, private val hudHeight: Int) {
    private val density = root.resources.displayMetrics.density
    private fun dp(n: Int) = (density * n).toInt()
    private val cyan = 0xff64eaff.toInt()
    private val gold = 0xffffc65d.toInt()
    private val paper = 0xffedf6ff.toInt()
    private val ink = 0xf5081727.toInt()
    private fun surface(fill: Int, trim: Int) = GradientDrawable().apply {
        cornerRadius = dp(9).toFloat()
        setColor(fill)
        setStroke(dp(1).coerceAtLeast(1), trim)
    }

    private fun label(size: Float, color: Int) = TextView(root.context).apply {
        gravity = Gravity.CENTER
        textSize = size
        setTextColor(color)
        typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private val rails = listOf(cyan, gold).mapIndexed { i, color ->
        LinearLayout(root.context).apply {
            visibility = View.GONE
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = surface(ink, color)
            val edge = if (i == 0) Gravity.LEFT else Gravity.RIGHT
            root.addView(this, FrameLayout.LayoutParams(dp(90), -1, edge).apply {
                setMargins(dp(4), hudHeight + dp(8), dp(4), dp(8))
            })
            for (j in 0..4) {
                val line = label(listOf(13f, 10f, 15f, 11f, 11f)[j], if (j % 2 == 0) color else paper)
                if (j == 0) line.text = "P${i + 1}"
                line.setAutoSizeTextTypeUniformWithConfiguration(7, listOf(14, 11, 16, 12, 12)[j], 1, 1)
                line.setPadding(dp(3), 0, dp(3), 0)
                line.maxLines = if (j == 4) 5 else 2
                addView(line, LinearLayout.LayoutParams(-1, 0, listOf(1f, 1f, 1.5f, 1.5f, 3f)[j]))
            }
        }
    }

    init {
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            for (rail in rails) {
                val width = (root.width * .14f).toInt() - dp(8)
                if (width > 0 && rail.layoutParams.width != width) rail.layoutParams = rail.layoutParams.apply { this.width = width }
            }
        }
    }

    fun panels(enabled: Boolean) {
        for (rail in rails) rail.visibility = if (enabled) View.VISIBLE else View.GONE
    }

    fun cards(left: PilotCard, right: PilotCard, settings: ControllerSettings) {
        fun key(action: PadAction) = listOf("A", "B", "Start", "X", "Y")[settings.actions.indexOf(action)]
        listOf(left, right).forEachIndexed { i, card ->
            val flight = card.mode == "FLIGHT"
            val prompt = card.prompt.lines().joinToString("\n") { line ->
                when {
                    line.startsWith("X ") -> key(PadAction.ARMY) + line.drop(1)
                    line.startsWith("Y ") -> key(PadAction.INTERACT) + line.drop(1)
                    else -> line
                }
            }
            val steps = if (flight) prompt else "L1  ‹    ›  R1\n\n$prompt\n${key(PadAction.BACK)}   Back"
            listOf(card.mode, card.title, card.detail, steps).forEachIndexed { j, text ->
                (rails[i].getChildAt(j + 1) as TextView).text = text
            }
        }
    }

    private val viewer: FrameLayout = FrameLayout(root.context).apply {
        visibility = View.GONE
        root.addView(this, FrameLayout.LayoutParams(-1, -1))
        setOnClickListener { if (bar.visibility == View.VISIBLE && !ended) hide.run() else reveal() }
    }
    private val bar: LinearLayout = LinearLayout(root.context).apply {
        background = surface(ink, 0xff476782.toInt())
        gravity = Gravity.CENTER
        visibility = View.GONE
        viewer.addView(this, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(14)
        })
    }
    private val tip = label(12f, paper).apply {
        text = "Tap or press OK for camera and exit"
        setPadding(dp(12), dp(7), dp(12), dp(7))
        background = surface(ink, cyan)
        viewer.addView(this, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(18)
        })
    }
    private val hide: Runnable = Runnable { bar.visibility = View.GONE; tip.visibility = View.GONE }
    private var ended = false
    private var focus = 0
    private var current = 0
    private var choose: (Int) -> Unit = {}

    fun watch(players: Int, terminal: Boolean, select: (Int) -> Unit) {
        choose = select
        ended = terminal
        current = 0
        focus = 0
        viewer.visibility = View.VISIBLE
        bar.removeAllViews()
        val items = if (terminal) listOf("Retry", "Leave") else listOf("Full map") + (1..players).map { "P$it" } + "Leave"
        items.forEachIndexed { index, name ->
            val button = label(14f, paper).apply {
                text = name
                setOnClickListener { focus = index; activate() }
            }
            bar.addView(button, LinearLayout.LayoutParams(dp(76), dp(44)).apply { setMargins(dp(3), dp(5), dp(3), dp(5)) })
        }
        root.removeCallbacks(hide)
        if (terminal) reveal() else {
            bar.visibility = View.GONE
            tip.visibility = View.VISIBLE
            root.postDelayed(hide, 4200)
        }
    }

    fun clear() {
        root.removeCallbacks(hide)
        viewer.visibility = View.GONE
        panels(false)
        choose = {}
    }

    private fun activate() {
        if (focus == bar.childCount - 1) return choose(-2)
        current = focus
        hide.run()
        choose(current - 1)
    }

    fun key(direction: Int) {
        if (bar.visibility != View.VISIBLE) {
            focus = current
            reveal()
        } else if (direction == 2) {
            if (ended) { focus = bar.childCount - 1; reveal() } else hide.run()
        } else if (direction == 0) activate()
        else {
            focus = (focus + direction).mod(bar.childCount)
            reveal()
        }
    }

    private fun reveal() {
        tip.visibility = View.GONE
        bar.visibility = View.VISIBLE
        for (i in 0 until bar.childCount) {
            val button = bar.getChildAt(i) as TextView
            val color = if (i == bar.childCount - 1) 0xffffa28e.toInt() else cyan
            button.background = surface(if (i == focus) color else ink, if (i == current && !ended) color else ink)
            button.setTextColor(if (i == focus) ink else color)
        }
        root.removeCallbacks(hide)
        if (!ended) root.postDelayed(hide, 4200)
    }
}
