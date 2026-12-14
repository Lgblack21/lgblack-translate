package com.lgblack.translate.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.models.ModelState
import com.lgblack.translate.ui.LocalAppContainer
import kotlinx.coroutines.launch

fun ModelState.tone(): StatusTone = when (this) {
    ModelState.Ready -> StatusTone.OK
    is ModelState.Downloading, ModelState.Checking -> StatusTone.WARN
    is ModelState.Error -> StatusTone.ERROR
    ModelState.NotInstalled -> StatusTone.IDLE
}

fun ModelState.label(): String = when (this) {
    ModelState.Ready -> "Siap"
    ModelState.Checking -> "Memeriksa…"
    ModelState.NotInstalled -> "Belum diunduh"
    is ModelState.Downloading -> progress?.let { "Mengunduh ${(it * 100).toInt()}%" } ?: "Mengunduh…"
    is ModelState.Error -> "Error"
}

/** Lets the user install / remove the two offline models needed for live subtitles. */
@Composable
fun ModelSetupCard(modifier: Modifier = Modifier, showManage: Boolean = false) {
    val c = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val asr by c.asrModels.state.collectAsStateWithLifecycle()
    val mt by c.translator.modelState.collectAsStateWithLifecycle()
    val sizeMb = c.asrModels.spec.totalBytes / 1_000_000

    LGCard(modifier, title = "Model offline (gratis, tanpa internet setelah diunduh)") {
        ModelRow(
            title = "Pengenalan suara Inggris",
            detail = "${c.asrModels.spec.displayName} · ±$sizeMb MB",
            state = asr,
            onDownload = c.asrModels::download,
            onCancel = c.asrModels::cancelDownload,
            onDelete = if (showManage) c.asrModels::delete else null,
        )
        ModelRow(
            title = "Terjemahan Inggris → Indonesia",
            detail = "Google ML Kit · ±30 MB",
            state = mt,
            onDownload = { scope.launch { c.translator.downloadModel() } },
            onCancel = null,
            onDelete = if (showManage) ({ scope.launch { c.translator.deleteModel() } }) else null,
        )
        if (asr !is ModelState.Ready || mt !is ModelState.Ready) {
            Text(
                "Unduh sekali (sebaiknya lewat Wi-Fi). Setelah itu terjemahan berjalan sepenuhnya di tablet.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ModelRow(
    title: String,
    detail: String,
    state: ModelState,
    onDownload: () -> Unit,
    onCancel: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusDot(state.tone())
            Spacer(Modifier.width(8.dp))
            Text(state.label(), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(8.dp))
            when (state) {
                ModelState.NotInstalled, is ModelState.Error -> Button(onClick = onDownload) {
                    Text(if (state is ModelState.Error) "Coba lagi" else "Unduh")
                }
                is ModelState.Downloading -> if (onCancel != null) TextButton(onClick = onCancel) { Text("Batal") }
                ModelState.Ready -> if (onDelete != null) OutlinedButton(onClick = onDelete) { Text("Hapus") }
                ModelState.Checking -> Unit
            }
        }
        if (state is ModelState.Downloading) {
            val p = state.progress
            if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (state is ModelState.Error) {
            Text(state.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}
