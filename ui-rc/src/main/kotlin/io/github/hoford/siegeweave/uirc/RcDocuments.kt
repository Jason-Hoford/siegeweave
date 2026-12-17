package io.github.hoford.siegeweave.uirc

import android.content.Context
import org.json.JSONObject

/** Sizes shared by the documents and the host, in dp. They come from the generator (`index.json`). */
class RcLayout internal constructor(
    json: JSONObject,
) {
    val topBar: Int = json.getInt("topBar")
    val bottomBar: Int = json.getInt("bottomBar")
    private val slotWidth = json.getInt("slotWidth")
    private val slotGap = json.getInt("slotGap")
    private val barPadding = json.getInt("barPadding")
    val cardWidth: Int = json.getInt("cardWidth")
    val fabricatorCard: Int = json.getInt("fabricatorCard")
    private val armyBase = json.getInt("armyBase")
    val sideCard: Int = json.getInt("sideCard")
    val actionWidth: Int = json.getInt("actionWidth")
    val actionHeight: Int = json.getInt("actionHeight")
    val hintWidth: Int = json.getInt("hintWidth")
    val hintHeight: Int = json.getInt("hintHeight")
    val netWidth: Int = json.getInt("netWidth")
    val netHeight: Int = json.getInt("netHeight")

    /** Width of the build palette when a mission offers [count] structures. */
    fun paletteWidth(count: Int): Int = count * (slotWidth + slotGap) + 2 * barPadding

    /** Width of the army panel when a mission offers [count] units. */
    fun armyWidth(count: Int): Int = armyBase + count * (slotWidth + slotGap)
}

/** The compiled `.rc` documents packaged with the app, by name. */
class RcDocuments(
    private val context: Context,
) {
    private val cache = HashMap<String, ByteArray>()
    private val names: Set<String>

    val layout: RcLayout
    val settings: List<String>

    init {
        val index = JSONObject(context.assets.open("$FOLDER/index.json").use { it.readBytes().decodeToString() })
        layout = RcLayout(index.getJSONObject("layout"))
        val ids = index.getJSONArray("settings")
        settings = List(ids.length()) { ids.getString(it) }
        val documents = index.getJSONArray("documents")
        names = (0 until documents.length()).mapTo(HashSet()) { documents.getString(it) }
    }

    fun has(name: String): Boolean = name in names

    private fun bytes(name: String): ByteArray =
        cache.getOrPut(name) { context.assets.open("$FOLDER/$name.rc").use { it.readBytes() } }

    /** Puts document [name] on [panel]. */
    fun show(
        panel: RcPanel,
        name: String,
    ) = panel.setDocument(name, bytes(name))

    companion object {
        private const val FOLDER = "rc"

        fun missionDocument(
            kind: String,
            mission: Int,
        ): String = "${kind}_${mission.toString().padStart(2, '0')}"
    }
}
