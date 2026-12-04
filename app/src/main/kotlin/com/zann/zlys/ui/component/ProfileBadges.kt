// ProfileBadges.kt
//
// 20 badge estetik 2D (datar, satu warna + simbol putih). Owner yang memberikannya lewat panel Owner,
// dan badge terlihat oleh siapa pun yang membuka profil pemiliknya.

package com.zann.zlys.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.zlys.online.OnlineProfile

/** Badge estetik 2D: [glyph] putih di atas lingkaran datar berwarna [color]. */
enum class ProfileBadge(val key: String, val label: String, val glyph: String, val color: Color) {
    MOONLIGHT("moonlight", "Moonlight", "\u263E", Color(0xFF6C7BD9)),
    SUNRISE("sunrise", "Sunrise", "\u2600", Color(0xFFFF9F5A)),
    SAKURA("sakura", "Sakura", "\u2740", Color(0xFFFF8FB8)),
    STARLIGHT("starlight", "Starlight", "\u2726", Color(0xFFFFD166)),
    AURORA("aurora", "Aurora", "\u2735", Color(0xFF3DDBB0)),
    VELVETROSE("velvetrose", "Velvet Rose", "\u2765", Color(0xFFD64572)),
    OCEANWAVE("oceanwave", "Ocean Wave", "\u223F", Color(0xFF38A8E8)),
    NEONPULSE("neonpulse", "Neon Pulse", "\u26A1", Color(0xFF9B5CFF)),
    GOLDENHOUR("goldenhour", "Golden Hour", "\u2742", Color(0xFFE8B23A)),
    FROST("frost", "Frost", "\u2744", Color(0xFF8FD3F4)),
    MIDNIGHT("midnight", "Midnight", "\u2605", Color(0xFF3B3F8C)),
    LAVENDER("lavender", "Lavender", "\u273F", Color(0xFFB79CED)),
    EMBER("ember", "Ember", "\u2668", Color(0xFFFF5B3A)),
    CROWN("crown", "Crown", "\u265B", Color(0xFFF0B429)),
    COMET("comet", "Comet", "\u2604", Color(0xFF5CC8FF)),
    CLOUDNINE("cloudnine", "Cloud Nine", "\u2601", Color(0xFF9DB8D6)),
    MINTBREEZE("mintbreeze", "Mint Breeze", "\u2618", Color(0xFF4FD6A0)),
    VINYL("vinyl", "Vinyl", "\u266B", Color(0xFF444B5A)),
    ORCHID("orchid", "Orchid", "\u2698", Color(0xFFC95CC9)),
    ECLIPSE("eclipse", "Eclipse", "\u25D0", Color(0xFF7A4DB8));

    companion object {
        fun fromKey(k: String): ProfileBadge? = entries.firstOrNull { it.key == k }
    }
}

/** Badge 2D datar berbentuk segi enam tajam: isi satu warna, garis tepi tipis lebih terang, simbol putih. */
@Composable
fun BadgeDisc(color: Color, glyph: String, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            fun hex(k: Float) = Path().apply {
                val cx = w / 2f; val cy = h / 2f; val r = w / 2f * k
                for (i in 0 until 6) {
                    val a = Math.toRadians((60 * i - 90).toDouble())
                    val x = cx + (r * Math.cos(a)).toFloat(); val y = cy + (r * Math.sin(a)).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(hex(1f), color)
            drawPath(hex(0.84f), Color.White.copy(alpha = 0.35f), style = Stroke(width = w * 0.035f))
        }
        Text(glyph, color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Baris badge di profil: developer, owner (dari tag), lalu badge estetik pemberian Owner.
 * Dipakai di profil sendiri dan profil orang lain, jadi isinya sama persis.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ProfileBadgeRow(online: OnlineProfile?, songs: Int, modifier: Modifier = Modifier) {
    val tag = online?.badgeTag.orEmpty().uppercase()
    val isZann = online?.username.equals("zann", ignoreCase = true)
    val items = buildList<Triple<String, Color, String>> {
        if (isZann || tag == "DEVELOPER") add(Triple("</>", Color(0xFF1ED6A0), "Developer"))
        if (isZann || tag == "OWNER") add(Triple("\u26A1", Color(0xFFFFC21A), "Owner"))
        if (songs >= 10) add(Triple("\u266A", Color(0xFFB388FF), "Pendengar aktif"))
        online?.badges.orEmpty().mapNotNull { ProfileBadge.fromKey(it) }.forEach { add(Triple(it.glyph, it.color, it.label)) }
    }
    if (items.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (glyph, color, _) -> BadgeDisc(color, glyph, 48.dp) }
    }
}

/** Pemilih badge untuk panel Owner. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BadgeGrantPicker(granted: Set<String>, onChange: (Set<String>) -> Unit) {
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProfileBadge.entries.forEach { b ->
                val on = b.key in granted
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (on) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                        .clickable { onChange(if (on) granted - b.key else granted + b.key) }
                        .padding(8.dp),
                ) {
                    BadgeDisc(b.color, b.glyph, 36.dp)
                    Spacer(Modifier.height(4.dp))
                    Text(b.label, color = Color.White, fontSize = 10.sp)
                }
            }
        }
    }
}
