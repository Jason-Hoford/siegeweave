package io.github.hoford.siegeweave.uirc

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.remote.player.view.RemoteComposePlayer

/** Receives a document's host actions: the action name and its optional value. */
fun interface RcActionListener {
    fun onAction(
        name: String,
        value: String?,
    )
}

/**
 * One RemoteCompose document on screen, in the View player.
 *
 * The panel is a hit region: every touch inside its bounds stays with it, so the battlefield underneath only
 * sees touches that land outside all panels. Values go in as named float variables and are pushed to the
 * player only when they change; taps come back as named host actions.
 *
 * Use from the UI thread only. The player's host API (setLocalFloat, the action callback) is marked
 * library-group-only in this alpha, hence the lint suppression.
 */
@SuppressLint("RestrictedApi", "ViewConstructor")
class RcPanel(
    context: Context,
    private val listener: RcActionListener,
) : FrameLayout(context) {
    private val player = RemoteComposePlayer(context)
    private val sent = HashMap<String, Float>()

    /** The variables the document on show reads. */
    private var declared: Set<String> = emptySet()
    private var captured = false

    /** Name of the document on show, or "" before the first one. */
    var documentName: String = ""
        private set

    /**
     * Sees every touch before the document does. Returning true takes the gesture over: the document gets a
     * cancel, and the rest of the gesture goes only to this watcher. Used to drag a tower out of the build menu.
     */
    var touchWatcher: ((MotionEvent) -> Boolean)? = null

    init {
        // Cores, ships and minerals move in this window on every frame. Without a layer each of those frames
        // would draw this whole document again, shape by shape.
        player.setLayerType(LAYER_TYPE_HARDWARE, null)
        addView(player, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** Shows the compiled document [bytes]. Values set earlier are sent again to the new document. */
    fun setDocument(
        name: String,
        bytes: ByteArray,
    ) {
        if (name == documentName) return
        documentName = name
        player.setDocument(bytes)
        val document = player.document.document
        document.clearActionCallbacks()
        document.addActionCallback { action, value -> listener.onAction(action, value?.toString()) }
        declared = player.namedFloats.toHashSet()
        for ((variable, value) in sent) if (variable in declared) player.setLocalFloat(variable, value)
        player.invalidate()
    }

    /**
     * Sets the named float variable [name]. Does nothing if it already has that value; if the document does not
     * read it, only remembers it for the next one.
     */
    fun set(
        name: String,
        value: Float,
    ) {
        if (sent.put(name, value) == value || name !in declared) return
        player.setLocalFloat(name, value)
        // The player does not redraw by itself when a host value changes.
        player.invalidate()
    }

    fun set(
        name: String,
        on: Boolean,
    ) = set(name, if (on) 1f else 0f)

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) captured = false
        val take = touchWatcher?.invoke(event) ?: false
        if (!captured && take) {
            captured = true
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        if (!captured) super.dispatchTouchEvent(event)
        return true
    }
}
