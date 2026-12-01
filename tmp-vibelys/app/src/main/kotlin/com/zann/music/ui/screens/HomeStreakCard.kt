package com.zann.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zann.music.data.stats.ListeningStats
import com.zann.music.data.stats.StreakCalculator
import com.zann.music.data.stats.activeDates
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import java.time.LocalDate

/** Kartu streak di Beranda; ketuk untuk membuka halaman Streak. */
@Composable
fun HomeStreakCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val snapshot by ListeningStats.snapshot.collectAsState()
    val info = StreakCalculator.compute(snapshot.activeDates(), LocalDate.now())
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(VyoraGroupedCell)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (info.current > 0) "🔥" else "💤", style = MaterialTheme.typography.headlineSmall)
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                if (info.current > 0) "${info.current} hari beruntun" else "Mulai streak-mu hari ini",
                color = VyoraText, style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (info.todayActive) "Hari ini sudah aman · terpanjang ${info.longest} hari"
                else "Dengarkan lagu hari ini agar apinya tetap menyala",
                color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
