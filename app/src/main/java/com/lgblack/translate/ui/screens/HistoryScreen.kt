package com.lgblack.translate.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.subtitle.SubtitleLine
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.ScreenHeader
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen() {
    val c = LocalAppContainer.current
    val lines by c.history.lines.collectAsStateWithLifecycle()
    val timeFormat = DateFormat.getTimeInstance(DateFormat.MEDIUM)

    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ScreenHeader("Riwayat Terjemahan", "Subtitle sesi ini (disimpan di memori)")
            }
            if (lines.isNotEmpty()) OutlinedButton(onClick = c.history::clear) { Text("Hapus") }
        }
        if (lines.isEmpty()) {
            LGCard(Modifier.fillMaxWidth()) {
                Text("Riwayat masih kosong", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Setiap kalimat yang dikenali dan diterjemahkan akan tercatat di sini, " +
                        "saat Live atau OCR Live berjalan.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(lines, key = { it.id }) { line ->
                    LGCard(Modifier.fillMaxWidth()) {
                        Text(
                            "${timeFormat.format(Date(line.timestampMillis))} · ${line.origin}" +
                                (line.latencyMillis?.let { " · $it ms" } ?: "") +
                                when {
                                    line.awaitingCloud -> " · menunggu Claude…"
                                    line.provider == SubtitleLine.PROVIDER_CLOUD -> " · Claude"
                                    line.provider == SubtitleLine.PROVIDER_MLKIT -> " · ML Kit"
                                    else -> ""
                                },
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(line.source, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(line.translated ?: if (line.translationFailed) "(terjemahan gagal)" else "…", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
