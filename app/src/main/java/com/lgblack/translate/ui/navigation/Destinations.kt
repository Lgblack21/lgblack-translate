package com.lgblack.translate.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.ui.graphics.vector.ImageVector

enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Beranda", Icons.Rounded.Home),
    Live("live", "Live", Icons.Rounded.GraphicEq),
    Ocr("ocr", "OCR", Icons.Rounded.DocumentScanner),
    Dubbing("dubbing", "Dubbing", Icons.Rounded.RecordVoiceOver),
    History("history", "Riwayat", Icons.Rounded.History),
    Devices("devices", "Perangkat", Icons.Rounded.Usb),
    Settings("settings", "Pengaturan", Icons.Rounded.Settings),
}
