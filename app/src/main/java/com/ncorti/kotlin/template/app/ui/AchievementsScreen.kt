package com.ncorti.kotlin.template.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncorti.kotlin.template.app.AppState
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.game.Achievement
import com.ncorti.kotlin.template.app.game.Achievements
import com.ncorti.kotlin.template.app.game.Rarity
import kotlinx.coroutines.delay

private fun rarityColor(r: Rarity) = Color(r.color)

/** Every achievement, earned ones first, rarest first. Percentages are the author's estimates, not measured. */
@Composable
fun AchievementsScreen(app: AppState) {
    val s = app.settings
    val have = s.achUnlocked
    val sorted = Achievements.all.sortedWith(
        compareByDescending<Achievement> { it.id in have }.thenBy { it.percent },
    )
    ScreenFrame("Achievements", onBack = { app.back() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Neon.Surface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "${have.size} / ${Achievements.TOTAL} earned",
                color = Neon.Text,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (r in Rarity.values()) {
                    val total = Achievements.all.count { it.rarity == r }
                    val got = Achievements.all.count { it.rarity == r && it.id in have }
                    Text("${r.label} $got/$total", color = rarityColor(r), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                "The percentages are the author's estimates of how many players might earn each one. " +
                    "This game is offline and collects nothing, so they are not measured. " +
                    "Rare, epic, legendary and mythic achievements also pay free wheel spins.",
                color = Neon.Dim,
                fontSize = 11.sp,
            )
        }
        for (a in sorted) AchievementRow(a, a.id in have)
    }
}

@Composable
private fun AchievementRow(a: Achievement, earned: Boolean) {
    val col = rarityColor(a.rarity)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (earned) Neon.Surface else Color(0xFF110C20))
            .border(1.dp, if (earned) col.copy(alpha = 0.8f) else Color(0xFF241A3F), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (earned) "★" else "☆", color = if (earned) col else Neon.Dim, fontSize = 22.sp)
        Column(Modifier.weight(1f)) {
            Text(
                a.title,
                color = if (earned) Neon.Text else Neon.Dim,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            Text(a.desc, color = Neon.Dim, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(a.rarity.label.uppercase(), color = col, fontWeight = FontWeight.Black, fontSize = 11.sp)
            Text("≈ ${a.percentText}", color = Neon.Dim, fontSize = 11.sp)
            if (a.spinReward > 0) Text("+${a.spinReward} spin${if (a.spinReward > 1) "s" else ""}", color = Neon.Amber, fontSize = 10.sp)
        }
    }
}

/** A small banner that announces newly earned achievements, one after another. Never blocks touches. */
@Composable
fun AchievementToast(app: AppState) {
    val first = app.settings.achToasts.firstOrNull() ?: return
    LaunchedEffect(first) {
        app.audio.play(Sfx.FANFARE)
        delay(3200)
        app.settings.achToasts.remove(first)
    }
    val col = rarityColor(first.rarity)
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 8.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xEE14002B))
                .border(2.dp, col, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("ACHIEVEMENT  ·  ${first.rarity.label.uppercase()}", color = col, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(first.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Text(
                first.desc + if (first.spinReward > 0) "  +${first.spinReward} free spin${if (first.spinReward > 1) "s" else ""}" else "",
                color = Neon.Text,
                fontSize = 11.sp,
            )
        }
    }
}
