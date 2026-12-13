package com.lgblack.translate.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lgblack.translate.ui.components.PlannedModuleCard
import com.lgblack.translate.ui.components.ScreenHeader

@Composable
fun OcrScreen() = PlannedScreen(
    title = "OCR Translate",
    subtitle = "Terjemahkan subtitle dan teks yang tampil di layar",
    milestone = "Milestone 3",
    description = "Pengenalan teks memakai ML Kit Text Recognition (on-device). Layar ini belum memproses gambar apa pun.",
    features = listOf(
        "OCR dari screenshot / tangkapan manual",
        "OCR frame video dari capture card UVC (Milestone 4)",
        "Deteksi perubahan teks & deduplikasi subtitle",
        "Overlay terjemahan di atas area teks",
    ),
)

@Composable
fun DubbingScreen() = PlannedScreen(
    title = "Voice Dubbing",
    subtitle = "Suara bahasa Indonesia untuk dialog terjemahan",
    milestone = "Milestone 5",
    description = "Text-to-Speech bahasa Indonesia. Belum ada suara yang diputar dari layar ini.",
    features = listOf(
        "Pilihan suara (TTS Android id-ID & suara cloud via gateway)",
        "Kecepatan bicara dapat diatur",
        "Ducking audio asli",
        "Sinkronisasi dengan subtitle terjemahan",
    ),
)

@Composable
private fun PlannedScreen(title: String, subtitle: String, milestone: String, description: String, features: List<String>) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader(title, subtitle)
        PlannedModuleCard(milestone, description, features, Modifier.fillMaxWidth())
    }
}
