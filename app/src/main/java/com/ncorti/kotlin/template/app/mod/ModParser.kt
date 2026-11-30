package com.ncorti.kotlin.template.app.mod

import com.ncorti.kotlin.template.app.game.CodeReward
import com.ncorti.kotlin.template.app.game.Pellets
import com.ncorti.kotlin.template.app.game.PelletKind
import com.ncorti.kotlin.template.app.game.Power
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Skin
import com.ncorti.kotlin.template.app.game.Skins
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A game mode from a mod: one of the four built-in rule sets plus overrides. Offline play only. */
class ModMode(
    val id: String,
    val name: String,
    val description: String,
    /** The built-in [com.ncorti.kotlin.template.app.game.GameMode] it builds on (0 classic, 1 bombs, 2 shrink, 3 frenzy). */
    val base: Int,
    val bots: Int?,
    /** Wall radius in world units, or null for the chosen map size. */
    val arena: Float?,
    val food: Float,
    val speed: Float,
    val startMass: Float?,
    val walls: Boolean?,
    val specialPellets: Float,
)

/** Everything one mod adds, already checked and clamped. */
class LoadedMod(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val skins: List<Skin>,
    val powers: List<Power>,
    /** Pellets with provisional ids; the store gives them their final ids. */
    val pellets: List<PelletKind>,
    val modes: List<ModMode>,
    val codes: Map<String, CodeReward>,
    /** Things that were skipped or fixed, in plain words. */
    val warnings: List<String>,
    /** The mod.json text, kept so the mod can be loaded again on the next start. */
    val raw: String,
) {
    val summary: String
        get() = listOf(
            skins.size to "skin", powers.size to "power", pellets.size to "pellet", modes.size to "mode", codes.size to "code",
        ).filter { it.first > 0 }.joinToString(", ") { "${it.first} ${it.second}${if (it.first == 1) "" else "s"}" }
            .ifEmpty { "nothing yet" }
}

sealed class ParseResult {
    class Ok(val mod: LoadedMod) : ParseResult()
    class Fail(val message: String) : ParseResult()
}

/**
 * Reads mod.json. Mods are data only: nothing in a mod is ever run as code. The reader is forgiving on purpose:
 * unknown fields are ignored and a bad entry is skipped with a warning instead of rejecting the whole mod.
 */
object ModParser {
    const val MAX_SKINS = 30
    const val MAX_POWERS = 20
    const val MAX_PELLETS = 20
    const val MAX_MODES = 10
    const val MAX_CODES = 30
    const val MAX_JSON_BYTES = 1_000_000
    const val MAX_ZIP_BYTES = 5_000_000
    const val MAX_ZIP_ENTRIES = 200

    /** Pulls mod.json out of a zip (it may sit in the root or in one folder), or null if there is none. */
    fun manifestFromZip(bytes: ByteArray): String? {
        if (bytes.size > MAX_ZIP_BYTES) return null
        var best: String? = null
        var bestDepth = Int.MAX_VALUE
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var count = 0
            var e = zin.nextEntry
            while (e != null && count < MAX_ZIP_ENTRIES) {
                count++
                val name = e.name.replace('\\', '/')
                val base = name.substringAfterLast('/')
                if (!e.isDirectory && base.equals("mod.json", ignoreCase = true) && !name.contains("__MACOSX")) {
                    val depth = name.count { it == '/' }
                    if (depth < bestDepth) {
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = zin.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_JSON_BYTES) return null
                            out.write(buf, 0, n)
                        }
                        best = out.toString("UTF-8")
                        bestDepth = depth
                    }
                }
                e = zin.nextEntry
            }
        }
        return best
    }

    /** Accepts the text of a mod.json, or the bytes of a zip that holds one (detected by the "PK" header). */
    fun parseFile(bytes: ByteArray): ParseResult {
        if (bytes.size > MAX_ZIP_BYTES) return ParseResult.Fail("That file is too big for a mod (limit 5 MB).")
        val isZip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        val text = if (isZip) {
            try {
                manifestFromZip(bytes)
            } catch (e: Exception) {
                return ParseResult.Fail("Could not open the zip: ${e.message ?: "unreadable"}")
            } ?: return ParseResult.Fail("The zip has no mod.json inside. Put mod.json at the top of the zip.")
        } else {
            if (bytes.size > MAX_JSON_BYTES) return ParseResult.Fail("That file is too big for a mod.json (limit 1 MB).")
            String(bytes, Charsets.UTF_8)
        }
        return parse(text)
    }

    fun parse(text: String): ParseResult {
        val root = try {
            JSONObject(text.trim().removePrefix("﻿"))
        } catch (e: JSONException) {
            return ParseResult.Fail("mod.json is not valid JSON: ${e.message?.take(120)}")
        }
        val warnings = ArrayList<String>()
        val name = root.optString("name").trim()
        if (name.isEmpty()) return ParseResult.Fail("mod.json needs a \"name\".")
        val id = slug(root.optString("id").ifBlank { name }).ifEmpty { return ParseResult.Fail("The mod \"id\" needs letters or digits.") }

        // Skins
        val skins = ArrayList<Skin>()
        val skinIds = HashMap<String, Int>()
        eachItem(root, "skins", MAX_SKINS, warnings) { i, o ->
            val sn = o.optString("name").trim()
            if (sn.isEmpty()) return@eachItem "needs a name"
            val head = color(o.opt("head")) ?: return@eachItem "\"head\" must be a colour like \"#FF3DAA\""
            val tail = color(o.opt("tail")) ?: head
            val key = slug(o.optString("key").ifBlank { sn })
            val sid = Skins.FIRST_MOD_ID + (Math.floorMod("$id/skin/$key".hashCode(), 800_000))
            if (skinIds.containsKey(key)) return@eachItem "key \"$key\" is used twice"
            skinIds[key] = sid
            skins.add(Skin(sid, sn.take(24), o.optInt("cost", 300).coerceIn(0, 100_000), head, tail, o.optBoolean("glow", true), o.optBoolean("rainbow", false)))
            null
        }

        // Powers
        val powers = ArrayList<Power>()
        val powerIds = HashMap<String, String>()
        eachItem(root, "powers", MAX_POWERS, warnings) { i, o ->
            val pn = o.optString("name").trim()
            if (pn.isEmpty()) return@eachItem "needs a name"
            val raw = ArrayList<String>()
            o.optJSONArray("effects")?.let { a -> for (k in 0 until a.length()) raw.add(a.optString(k).trim().lowercase()) }
            o.optString("effect").trim().lowercase().takeIf { it.isNotEmpty() }?.let { raw.add(it) }
            val valid = raw.filter { it in Powers.effectIds }.distinct()
            val bad = raw.filter { it !in Powers.effectIds }
            if (bad.isNotEmpty()) warnings.add("powers[$i] \"$pn\": unknown effect ${bad.joinToString { "\"$it\"" }} ignored")
            if (valid.isEmpty()) return@eachItem "needs at least one valid effect (one of: ${Powers.effectIds.joinToString()})"
            val key = slug(o.optString("key").ifBlank { pn })
            val pid = "$id.$key"
            if (powerIds.containsKey(key)) return@eachItem "key \"$key\" is used twice"
            powerIds[key] = pid
            val (d1, d5) = pair(o.opt("duration"), 4f, 0f, 120f)
            val (c1, c5) = pair(o.opt("cooldown"), 40f, 1f, 600f)
            powers.add(
                Power(
                    pid, pn.take(20), o.optString("description").ifBlank { valid.joinToString(" + ") { e -> Powers.byId(e)?.name ?: e } }.take(160),
                    o.optInt("cost", 100).coerceIn(0, 100_000), d1, if (o.opt("duration") is JSONArray) d5 else d1 * 2f,
                    c1, if (o.opt("cooldown") is JSONArray) c5 else (c1 * 0.5f).coerceAtLeast(1f), valid,
                ),
            )
            null
        }

        // Pellets
        val pellets = ArrayList<PelletKind>()
        val pelletKeys = HashSet<String>()
        eachItem(root, "pellets", MAX_PELLETS, warnings) { i, o ->
            val pn = o.optString("name").trim()
            if (pn.isEmpty()) return@eachItem "needs a name"
            val c1 = color(o.opt("color")) ?: return@eachItem "\"color\" must be a colour like \"#FFD700\""
            val c2 = color(o.opt("color2")) ?: 0xFFFFFFFF.toInt()
            val key = slug(o.optString("key").ifBlank { pn })
            if (!pelletKeys.add(key)) return@eachItem "key \"$key\" is used twice"
            val give = LinkedHashMap<String, Float>()
            o.optJSONObject("give")?.let { g ->
                for (k in g.keys()) {
                    val kk = k.lowercase()
                    if (kk in Pellets.giveKeys || kk == "coins") {
                        give[kk] = g.optDouble(k, 0.0).toFloat().coerceIn(0f, if (kk == "coins") 1000f else 600f)
                    } else {
                        warnings.add("pellets[$i] \"$pn\": unknown give \"$k\" ignored")
                    }
                }
            }
            pellets.add(
                PelletKind(
                    -1, pn.take(24), o.optString("description").take(120), c1, c2,
                    o.optDouble("value", 10.0).toFloat().coerceIn(1f, 500f), o.optInt("weight", 10).coerceIn(1, 100), give,
                ),
            )
            null
        }

        // Modes
        val modes = ArrayList<ModMode>()
        val modeKeys = HashSet<String>()
        eachItem(root, "modes", MAX_MODES, warnings) { i, o ->
            val mn = o.optString("name").trim()
            if (mn.isEmpty()) return@eachItem "needs a name"
            val key = slug(o.optString("key").ifBlank { mn })
            if (!modeKeys.add(key)) return@eachItem "key \"$key\" is used twice"
            val base = when (o.optString("base", "classic").trim().lowercase()) {
                "bombs", "bomb" -> 1
                "shrink", "shrinking" -> 2
                "frenzy" -> 3
                else -> 0
            }
            val arena = when (val a = o.opt("arena")) {
                is Number -> a.toFloat().coerceIn(1500f, 6000f)
                is String -> when (a.trim().lowercase()) { "small" -> 2600f; "normal" -> 4200f; "large" -> 6000f; else -> null }
                else -> null
            }
            modes.add(
                ModMode(
                    "$id.$key", mn.take(24), o.optString("description").take(140), base,
                    if (o.has("bots")) o.optInt("bots", 22).coerceIn(0, 40) else null,
                    arena,
                    o.optDouble("food", 1.0).toFloat().coerceIn(0.2f, 3f),
                    o.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2f),
                    if (o.has("startMass")) o.optDouble("startMass", 10.0).toFloat().coerceIn(5f, 300f) else null,
                    if (o.has("walls")) o.optBoolean("walls") else null,
                    o.optDouble("specialPellets", 1.0).toFloat().coerceIn(0f, 10f),
                ),
            )
            null
        }

        // Codes
        val codes = LinkedHashMap<String, CodeReward>()
        eachItem(root, "codes", MAX_CODES, warnings) { i, o ->
            val code = o.optString("code").trim().uppercase().filter { it.isLetterOrDigit() }
            if (code.length < 3) return@eachItem "\"code\" needs at least 3 letters or digits"
            val coins = o.optInt("coins", 0).coerceIn(0, 100_000)
            val skin = o.opt("skin")?.let { v ->
                val key = slug(v.toString())
                skinIds[key] ?: v.toString().toIntOrNull()?.takeIf { n -> Skins.all.any { it.id == n } }
            }
            val power = o.opt("power")?.let { v ->
                val key = slug(v.toString())
                powerIds[key] ?: v.toString().trim().lowercase().takeIf { it in Powers.effectIds }
            }
            if (o.has("skin") && skin == null) warnings.add("codes[$i] $code: skin \"${o.opt("skin")}\" not found, ignored")
            if (o.has("power") && power == null) warnings.add("codes[$i] $code: power \"${o.opt("power")}\" not found, ignored")
            if (coins == 0 && skin == null && power == null) return@eachItem "gives nothing"
            if (codes.containsKey(code)) return@eachItem "code $code is used twice"
            codes[code] = CodeReward(coins = coins, skin = skin, power = power)
            null
        }

        if (skins.isEmpty() && powers.isEmpty() && pellets.isEmpty() && modes.isEmpty() && codes.isEmpty()) {
            warnings.add("This mod doesn't add anything yet (no valid skins, powers, pellets, modes or codes).")
        }
        return ParseResult.Ok(
            LoadedMod(
                id, name.take(40), root.optString("version").take(16), root.optString("author").take(40),
                root.optString("description").take(240), skins, powers, pellets, modes, codes, warnings, text,
            ),
        )
    }

    /** Runs [block] on each object of the array [field]; a returned message means "skip this one" and becomes a warning. */
    private fun eachItem(root: JSONObject, field: String, max: Int, warnings: MutableList<String>, block: (Int, JSONObject) -> String?) {
        val arr = root.optJSONArray(field) ?: return
        if (arr.length() > max) warnings.add("$field: only the first $max are used")
        for (i in 0 until minOf(arr.length(), max)) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                warnings.add("$field[$i] skipped: must be an object { ... }")
                continue
            }
            val problem = try {
                block(i, o)
            } catch (e: Exception) {
                "could not be read (${e.message})"
            }
            if (problem != null) warnings.add("$field[$i] skipped: $problem")
        }
    }

    fun slug(s: String): String = s.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(32)

    /** "#RGB", "#RRGGBB", "#AARRGGBB" (the # is optional) or a few names. Returns an opaque ARGB int. */
    fun color(v: Any?): Int? {
        val s = (v as? String)?.trim()?.lowercase() ?: return null
        val named = mapOf(
            "red" to 0xFFFF4D4D, "orange" to 0xFFFF9A3D, "yellow" to 0xFFFFE066, "gold" to 0xFFFFD700, "green" to 0xFF4DFF88,
            "lime" to 0xFF7CFF3A, "cyan" to 0xFF2DE2E6, "aqua" to 0xFF2DE2E6, "blue" to 0xFF4D7CFF, "purple" to 0xFFB06BFF,
            "violet" to 0xFFB06BFF, "pink" to 0xFFFF3DAA, "white" to 0xFFFFFFFF, "black" to 0xFF111111, "grey" to 0xFF9AA0B5,
            "gray" to 0xFF9AA0B5, "teal" to 0xFF14B8A6,
        )
        named[s]?.let { return it.toInt() }
        var hex = s.removePrefix("#")
        if (hex.length == 3) hex = hex.map { "$it$it" }.joinToString("")
        if (hex.length != 6 && hex.length != 8) return null
        val n = hex.toLongOrNull(16) ?: return null
        return if (hex.length == 6) (0xFF000000L or n).toInt() else n.toInt()
    }

    /** A number, or [level 1, level 5] pair, clamped to [lo, hi]. */
    private fun pair(v: Any?, default: Float, lo: Float, hi: Float): Pair<Float, Float> = when (v) {
        is JSONArray -> {
            val a = v.optDouble(0, default.toDouble()).toFloat().coerceIn(lo, hi)
            val b = v.optDouble(1, a.toDouble()).toFloat().coerceIn(lo, hi)
            a to b
        }
        is Number -> v.toFloat().coerceIn(lo, hi).let { it to it }
        else -> default.coerceIn(lo, hi).let { it to it }
    }
}
