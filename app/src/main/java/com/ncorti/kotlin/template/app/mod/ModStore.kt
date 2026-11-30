package com.ncorti.kotlin.template.app.mod

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ncorti.kotlin.template.app.game.Codes
import com.ncorti.kotlin.template.app.game.PelletKind
import com.ncorti.kotlin.template.app.game.Pellets
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Skins
import java.io.File

class ModEntry(val mod: LoadedMod, val enabled: Boolean)

/** What happened when a mod was imported (for the Mods screen). */
class ImportResult(val ok: Boolean, val message: String, val warnings: List<String> = emptyList())

/** Mod modes (offline play). Set by the mod store. */
object ModModes {
    var list: List<ModMode> = emptyList()
    fun byId(id: String): ModMode? = if (id.isEmpty()) null else list.firstOrNull { it.id == id }
}

/**
 * Keeps imported mods on the phone (one mod.json per mod in the app's private folder) and plugs the enabled ones into
 * the game. Mods only add data; they never run code and never touch the network.
 */
class ModStore(private val dir: File, private val sp: SharedPreferences) {
    var mods by mutableStateOf<List<ModEntry>>(emptyList())
        private set

    init {
        load()
    }

    private fun disabledIds(): Set<String> = (sp.getString("mods_disabled", "") ?: "").split(",").filter { it.isNotEmpty() }.toSet()

    private fun load() {
        val off = disabledIds()
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.sortedBy { it.name } ?: emptyList()
        val list = ArrayList<ModEntry>()
        for (f in files) {
            val r = try {
                ModParser.parse(f.readText())
            } catch (e: Exception) {
                null
            }
            if (r is ParseResult.Ok) list.add(ModEntry(r.mod, r.mod.id !in off))
        }
        mods = list
        apply()
    }

    fun importFile(bytes: ByteArray): ImportResult = finish(ModParser.parseFile(bytes))

    fun importText(text: String): ImportResult = finish(ModParser.parse(text))

    private fun finish(r: ParseResult): ImportResult {
        if (r is ParseResult.Fail) return ImportResult(false, r.message)
        val mod = (r as ParseResult.Ok).mod
        try {
            dir.mkdirs()
            File(dir, "${mod.id}.json").writeText(mod.raw)
        } catch (e: Exception) {
            return ImportResult(false, "Could not save the mod on this phone: ${e.message}")
        }
        val replaced = mods.any { it.mod.id == mod.id }
        sp.edit().putString("mods_disabled", (disabledIds() - mod.id).joinToString(",")).apply()
        mods = mods.filter { it.mod.id != mod.id } + ModEntry(mod, true)
        apply()
        val what = if (replaced) "Updated" else "Added"
        return ImportResult(true, "$what \"${mod.name}\": ${mod.summary}.", mod.warnings)
    }

    fun setEnabled(id: String, on: Boolean) {
        val off = if (on) disabledIds() - id else disabledIds() + id
        sp.edit().putString("mods_disabled", off.joinToString(",")).apply()
        mods = mods.map { if (it.mod.id == id) ModEntry(it.mod, on) else it }
        apply()
    }

    fun delete(id: String) {
        runCatching { File(dir, "$id.json").delete() }
        sp.edit().putString("mods_disabled", (disabledIds() - id).joinToString(",")).apply()
        mods = mods.filter { it.mod.id != id }
        apply()
    }

    /** Plugs the enabled mods into the game's content lists. */
    private fun apply() {
        val on = mods.filter { it.enabled }.map { it.mod }
        Skins.mods = on.flatMap { it.skins }
        Powers.mods = on.flatMap { it.powers }
        val pellets = ArrayList<PelletKind>()
        for (m in on) for (p in m.pellets) {
            if (pellets.size >= Pellets.MAX_MODS) break
            val k = pellets.size + Pellets.FIRST_MOD_ID
            pellets.add(PelletKind(k, p.name, p.desc, p.color, p.color2, p.value, p.weight, p.give))
        }
        Pellets.mods = pellets
        ModModes.list = on.flatMap { it.modes }
        val codes = LinkedHashMap<String, com.ncorti.kotlin.template.app.game.CodeReward>()
        for (m in on) codes.putAll(m.codes)
        Codes.mods = codes
    }
}
