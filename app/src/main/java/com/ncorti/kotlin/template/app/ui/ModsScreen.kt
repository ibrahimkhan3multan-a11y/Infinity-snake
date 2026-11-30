package com.ncorti.kotlin.template.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncorti.kotlin.template.app.AppState
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.mod.ImportResult
import com.ncorti.kotlin.template.app.mod.ModParser

/** The example shown by "COPY EXAMPLE": small, valid, and it touches every kind of content. */
const val EXAMPLE_MOD = """{
  "name": "Neon Pack",
  "version": "1.0",
  "author": "me",
  "description": "A tiny example mod.",
  "skins": [
    { "name": "Hot Pink", "head": "#FF3DAA", "tail": "#7B2FF7", "glow": true, "cost": 200 }
  ],
  "powers": [
    { "name": "Iron Boost", "effects": ["shield", "dash"], "duration": [3, 6], "cooldown": [30, 15], "cost": 120 }
  ],
  "pellets": [
    { "name": "Mega Berry", "color": "#FF5C8A", "value": 40, "weight": 8, "give": { "energy": 30 } }
  ],
  "modes": [
    { "name": "Tiny Rumble", "description": "Small map, lots of bots.", "arena": "small", "bots": 20, "speed": 1.15 }
  ],
  "codes": [
    { "code": "NEONPACK", "coins": 250, "skin": "hot-pink" }
  ]
}"""

/** Import mods (zip or mod.json), paste a mod made by an AI, copy the AI guide, and switch mods on or off. */
@Composable
fun ModsScreen(app: AppState) {
    val s = app.settings
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<ImportResult?>(null) }
    var pasted by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            result = try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { readLimited(it, ModParser.MAX_ZIP_BYTES + 1) }
                if (bytes == null) ImportResult(false, "Could not open that file.") else s.mods.importFile(bytes)
            } catch (e: Exception) {
                ImportResult(false, "Could not read that file: ${e.message}")
            }
            if (result?.ok == true) app.audio.play(Sfx.POWER)
        }
    }

    ScreenFrame("Mods", onBack = { app.back() }) {
        Text(
            "Mods add skins, powers, pellets, game modes and codes from a small mod.json file (inside a .zip or on its own). " +
                "Mods are plain data: they never run code and never use the internet. They work in offline games; " +
                "online rooms use only the built-in content so everyone sees the same game.",
            color = Neon.Dim, fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton(
                "IMPORT MOD (.zip / .json)",
                { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/json", "text/plain", "application/octet-stream", "*/*")) },
                Modifier.weight(1f).height(48.dp), accent = Neon.Lime,
            )
            NeonButton(
                "COPY AI GUIDE",
                {
                    val text = runCatching { ctx.assets.open("MODDING.md").bufferedReader().use { it.readText() } }.getOrNull()
                    if (text == null) {
                        note = "The guide is missing from this build."
                    } else {
                        copy(ctx, "Infinity Snake modding guide", text)
                        note = "Guide copied. Paste it into any AI chat and say what mod you want."
                    }
                },
                Modifier.weight(1f).height(48.dp), accent = Neon.Cyan,
            )
        }
        XPanelM {
            Text("PASTE A MOD", color = Neon.Cyan, fontWeight = FontWeight.Black, fontSize = 13.sp)
            Text("Asked an AI for a mod? Paste its mod.json text here.", color = Neon.Text, fontSize = 12.sp)
            OutlinedTextField(
                value = pasted,
                onValueChange = { pasted = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 160.dp),
                placeholder = { Text("{ \"name\": \"My Mod\", ... }", color = Neon.Dim, fontSize = 12.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(color = Neon.Text, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Neon.Cyan, unfocusedBorderColor = Neon.Dim, cursorColor = Neon.Cyan,
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton(
                    "IMPORT PASTED MOD",
                    {
                        result = s.mods.importText(pasted)
                        if (result?.ok == true) {
                            pasted = ""
                            app.audio.play(Sfx.POWER)
                        }
                    },
                    Modifier.weight(1f).height(44.dp), accent = Neon.Lime,
                )
                NeonButton(
                    "COPY EXAMPLE",
                    { copy(ctx, "Infinity Snake example mod", EXAMPLE_MOD); note = "Example mod copied." },
                    Modifier.weight(1f).height(44.dp), accent = Neon.Violet,
                )
            }
        }
        result?.let { r ->
            XPanelM {
                Text(r.message, color = if (r.ok) Neon.Lime else Neon.Pink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                r.warnings.forEach { Text("• $it", color = Neon.Amber, fontSize = 12.sp) }
            }
        }
        if (note.isNotEmpty()) Text(note, color = Neon.Lime, fontSize = 12.sp)

        Text("YOUR MODS", color = Neon.Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        if (s.mods.mods.isEmpty()) {
            Text("No mods yet. Import one above.", color = Neon.Dim, fontSize = 13.sp)
        }
        for (e in s.mods.mods) {
            XPanelM {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.mod.name, color = Neon.Text, fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text(
                            listOf(e.mod.version.ifBlank { null }?.let { "v$it" }, e.mod.author.ifBlank { null }?.let { "by $it" })
                                .filterNotNull().joinToString("  ·  ").ifEmpty { e.mod.id },
                            color = Neon.Dim, fontSize = 11.sp,
                        )
                    }
                    Switch(checked = e.enabled, onCheckedChange = { s.mods.setEnabled(e.mod.id, it) })
                }
                if (e.mod.description.isNotBlank()) Text(e.mod.description, color = Neon.Text, fontSize = 12.sp)
                Text("Adds: ${e.mod.summary}", color = Neon.Cyan, fontSize = 12.sp)
                e.mod.warnings.forEach { Text("• $it", color = Neon.Amber, fontSize = 11.sp) }
                NeonButton("DELETE", { s.mods.delete(e.mod.id) }, Modifier.height(38.dp), primary = false, accent = Neon.Pink)
            }
        }
        Text(
            "Where it shows up: skins in SKINS, powers in the SHOP, modes under the MODES button on the menu, pellets on the map, codes under REDEEM A CODE.",
            color = Neon.Dim, fontSize = 12.sp,
        )
    }
}

/** Reads at most [limit] bytes (so a huge file can't fill the memory). */
private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < limit) {
        val n = input.read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

private fun copy(ctx: Context, label: String, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
private fun XPanelM(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Neon.Surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}
