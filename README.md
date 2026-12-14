# LGBlack Translate

Platform terjemahan **audio & layar real-time** (Inggris → Indonesia) untuk gaming, film, TV, dan streaming.
Dioptimalkan untuk **Samsung Galaxy Tab S9 Ultra** (Android 14+), mode lanskap.

```
PS5 / TV → tangkap audio/video → kenali bahasa Inggris → terjemahkan ke Indonesia → subtitle bilingual di tablet & TV
```

## Status implementasi

| Milestone | Modul | Status |
|---|---|---|
| **1 — Fondasi Android** | Proyek Gradle, UI Compose (7 layar), izin mikrofon, `AudioRecord` 16 kHz mono PCM16, level meter real-time, VAD berbasis energi, noise suppression (jika tersedia), Start/Stop, pemilihan input audio (termasuk USB Audio), preview subtitle bilingual + pengaturan gaya, deteksi perangkat USB (UVC/UAC), GitHub Actions | ✅ Diimplementasikan, dikompilasi, unit test lulus. **Belum diuji di tablet fisik.** |
| **2 — Terjemahan live (offline, gratis)** | ASR streaming on-device (sherpa-onnx + model Kroko EN), terjemahan on-device (Google ML Kit EN→ID), subtitle Inggris parsial live + bilingual final, riwayat, latensi nyata, unduh model terverifikasi SHA-256 | ✅ Diimplementasikan, dikompilasi, unit test lulus; model & konfigurasi diuji di PC (lihat bawah). **Belum diuji di tablet fisik.** Opsi AI cloud (lebih natural) belum dibuat. |
| 3 — OCR | ML Kit, OCR screenshot / frame video, deduplikasi | ⚪ Antarmuka `OcrEngine` saja |
| 4 — Hardware | Streaming UVC, layar eksternal, output subtitle browser TV | ⚪ Deteksi USB sudah ada; antarmuka `SubtitleOutput` |
| 5 — Dubbing AI | TTS Indonesia, pilihan suara, mixing | ⚪ Antarmuka `DubbingEngine` saja |

Layar OCR dan Dubbing menampilkan status "belum diimplementasikan" secara jujur — tidak ada fitur simulasi.

## Arsitektur

```
app/src/main/java/com/lgblack/translate/
├── LGBlackApp.kt / AppContainer.kt   # Application + DI manual
├── MainActivity.kt                    # Compose host, keep-screen-on, lepas mic saat onStop
├── core/AppLog.kt                     # Logging (tag "LGB/<modul>")
├── audio/                             # A. Audio Engine
│   ├── AudioCaptureEngine.kt          #   AudioRecord → StateFlow level + SharedFlow frame
│   ├── AudioCaptureConfig.kt          #   16 kHz, mono, PCM16, frame 20 ms
│   ├── AudioLevel.kt                  #   RMS/peak dBFS (pure, diuji)
│   ├── VoiceActivityDetector.kt       #   VAD minimum-statistics (pure, diuji)
│   ├── AudioDeviceRepository.kt       #   daftar input + hotplug (USB Audio)
│   └── AudioInputDevice.kt
├── speech/                                   # B. Speech Recognition Engine
│   ├── StreamingTranscriber.kt               #   frame → partial/final (pure, diuji)
│   └── sherpa/SherpaRecognizer.kt            #   sherpa-onnx on-device
├── translation/                              # C. Translation Engine
│   ├── MlKitTranslationEngine.kt             #   ML Kit EN→ID offline
│   └── SentenceSegmenter.kt                  #   potong kalimat panjang (pure, diuji)
├── models/                                   # unduh + verifikasi model (resume, SHA-256)
├── ocr/         OcrEngine.kt                 # D. kontrak (Milestone 3)
├── subtitle/                                 # E. Subtitle Engine: model, gaya, riwayat + dedup
├── dubbing/     DubbingEngine.kt             # F. kontrak (Milestone 5)
├── output/      SubtitleOutput.kt            # G. kontrak (Milestone 4)
├── hardware/                                 # deteksi & klasifikasi USB (UVC/UAC)
├── session/                                  # controller sesi + SubtitlePipeline (pure, diuji)
├── settings/SettingsRepository.kt            # DataStore (tanpa API key)
└── ui/                                       # tema, komponen, navigasi, 7 layar
worker/                                        # Cloudflare Worker (gateway API aman)
.github/workflows/android.yml                  # CI: test, lint, APK debug & release
```

Alur data:
```
AudioRecord 16 kHz → AudioFrame (20 ms) ─┬→ level meter + VAD (UI)
                                         └→ StreamingTranscriber (sherpa-onnx, 1 thread)
                                              ├ Partial → teks Inggris live
                                              └ Final (akhir kalimat ±1 s) → SentenceSegmenter
                                                   → ML Kit EN→ID (berurutan) → Riwayat + subtitle bilingual
```
`com/k2fsa/sherpa/onnx/` berisi binding Kotlin resmi sherpa-onnx **v1.12.21** (Apache-2.0), lihat `third_party/sherpa-onnx/`.

**Keamanan:** aplikasi tidak pernah menyimpan API key AI. Key provider disimpan sebagai *secret* di Cloudflare Worker; aplikasi hanya tahu URL gateway.

## Build

### Opsi A — GitHub Actions (tanpa Android Studio)

1. Push repo ke GitHub.
2. Tab **Actions** → workflow **Android build** berjalan otomatis (atau klik *Run workflow*).
3. Setelah selesai, buka run tersebut → bagian **Artifacts** → unduh `LGBlackTranslate-debug-apk` (zip berisi `app-debug.apk`).

### Opsi B — Lokal

Butuh JDK 17+ dan Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest   # unit test
./gradlew lintDebug           # lint
./gradlew assembleDebug       # → app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # → app/build/outputs/apk/release/
```

### Release bertanda tangan (opsional)

Variabel lingkungan (atau properti di `~/.gradle/gradle.properties`). Tanpa ini, APK release dibuat *unsigned*.

| Variabel | Keterangan |
|---|---|
| `LGBLACK_KEYSTORE_FILE` | Path ke file `.jks` (di CI diisi otomatis dari secret base64) |
| `LGBLACK_KEYSTORE_PASSWORD` | Password keystore |
| `LGBLACK_KEY_ALIAS` | Alias key |
| `LGBLACK_KEY_PASSWORD` | Password key |

Secret GitHub: `LGBLACK_KEYSTORE_BASE64` (`base64 -w0 release.jks`), `LGBLACK_KEYSTORE_PASSWORD`, `LGBLACK_KEY_ALIAS`, `LGBLACK_KEY_PASSWORD`.

Membuat keystore: `keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias lgblack`

## Instalasi di Samsung Galaxy Tab S9 Ultra

1. Unduh dan ekstrak `app-debug.apk` (dari artifact GitHub Actions) langsung di tablet, atau salin lewat USB.
2. Buka file APK dengan aplikasi **My Files**.
3. Saat diminta, izinkan **Install unknown apps** untuk My Files (Settings → Apps → My Files → Install unknown apps).
4. Jika muncul peringatan **Auto Blocker** (One UI 6+), nonaktifkan sementara: Settings → Security and privacy → Auto Blocker.
5. Pasang, lalu buka **LGBlack Translate** dan izinkan **Mikrofon** saat diminta.

Alternatif via komputer: aktifkan *Developer options → USB debugging*, lalu `adb install -r app-debug.apk`.

Log diagnosa: `adb logcat | grep LGB/`

## Penggunaan

### Pertama kali: unduh model offline (sekali saja, ±100 MB, sebaiknya Wi-Fi)
Buka **Live** atau **Pengaturan → Model offline**, tekan **Unduh** pada:
1. *Pengenalan suara Inggris* (Kroko, ±71 MB, dari HuggingFace; setiap file diverifikasi SHA-256, bisa dilanjutkan jika terputus).
2. *Terjemahan Inggris → Indonesia* (Google ML Kit, ±30 MB, butuh Google Play services — sudah ada di Galaxy Tab).

Setelah itu semuanya berjalan **tanpa internet dan tanpa biaya**.

### Menerjemahkan
Tekan **Start**. Teks Inggris muncul (hijau, miring) saat orang bicara; ±1 detik setelah kalimat selesai, baris final Inggris + terjemahan Indonesia tampil besar dan masuk **Riwayat**. Kartu *Latensi subtitle* menampilkan waktu nyata dari akhir kalimat sampai terjemahan siap.

Keterbatasan yang perlu diketahui:
- ML Kit menerjemahkan per kalimat tanpa konteks; slang/idiom game bisa terdengar kaku.
- Model suara ini hanya bahasa Inggris; musik/efek keras dan dialog bertumpuk menurunkan akurasi.
- Capture berhenti saat aplikasi keluar dari layar (belum ada foreground service).

### Fitur lain

- **Mode Mikrofon:** letakkan tablet dekat speaker TV → **Beranda → Mulai Cepat** atau **Live → Start**. Meter level dan indikator "Suara terdeteksi" bereaksi terhadap audio nyata.
- **Mode HDMI Capture (audio):** sambungkan capture card HDMI yang mendukung **UVC + USB Audio Class** ke port USB-C. Jika Android mengenali audionya, ia muncul sebagai "USB Audio · …" di **Live → Sumber audio**. Layar **Perangkat** menampilkan klasifikasi USB.
- **Pengaturan:** ukuran font Inggris/Indonesia, opasitas latar, posisi subtitle, tampilkan teks Inggris, URL gateway.

### Catatan perangkat keras

- Kabel **HDMI → USB-C biasa bukan capture card** (itu adaptor *output* layar) dan tidak akan terdeteksi sebagai input.
- PS5 memakai **HDCP**; untuk gameplay, matikan di PS5: *Settings → System → HDMI → Enable HDCP*. Konten berproteksi DRM (Netflix, dsb.) tidak akan dan tidak boleh ditangkap; aplikasi ini tidak melewati DRM.
- Capture hanya berjalan saat aplikasi terlihat di layar (dilepas saat `onStop`). Foreground service untuk capture di latar belakang belum dibuat.

## Pengujian yang sudah dilakukan (Milestone 2)

- 41 unit test JVM: transcriber (partial/final/endpoint/id), pipeline (urutan, latensi, dedup, kegagalan), downloader (resume HTTP Range, server tanpa Range, checksum salah, file sudah valid), pemotong kalimat, plus test Milestone 1.
- Pemilihan model: benchmark streaming 20 ms dengan sherpa-onnx (Python, CPU PC) pada audio bersih dan simulasi "suara TV ke mikrofon" (band-limit, gema, noise 15 dB & 5 dB). Kroko: WER ±3% di semua kondisi, ±0,03× real-time, keluaran bertanda baca. Endpoint 0,6 s → kalimat final ±1 s setelah pembicara berhenti.
- Binding Kotlin diambil dari tag v1.12.21 yang sama dengan library native; simbol JNI dicocokkan dengan `.so`; R8 release dicek tetap menyimpan kelas/field yang dibaca native.
- File model yang diunduh identik (SHA-256) dengan model di APK demo resmi sherpa-onnx 1.12.21 untuk Kroko.
- **Belum** diuji: berjalan di Galaxy Tab S9 Ultra, kecepatan di Snapdragon 8 Gen 2, ML Kit (butuh Play services), kualitas pada audio game/film sungguhan.

## Cloudflare Worker (gateway, opsional — untuk opsi AI cloud nanti)

```bash
cd worker
npm install
npm run typecheck && npm test
npx wrangler login
npx wrangler secret put OPENAI_API_KEY   # key provider, hanya di Cloudflare
npx wrangler secret put APP_TOKEN        # token acak panjang untuk aplikasi
npm run deploy                           # → https://lgblack-gateway.<akun>.workers.dev
```

| Endpoint | Status |
|---|---|
| `GET /health` | ✅ status konfigurasi (tanpa membuka secret) |
| `POST /v1/translate` | ✅ validasi, auth Bearer, prompt kontekstual → OpenAI Chat Completions. Diuji lokal untuk auth/validasi/error; **panggilan ke OpenAI belum diuji dengan key asli** |
| `GET /v1/stream` | ⏳ 501 — WebSocket ASR di Milestone 2 |

Variabel: `TRANSLATION_PROVIDER` (`openai`), `TRANSLATION_MODEL` (default `gpt-4o-mini`), secret `OPENAI_API_KEY`, `APP_TOKEN`. Skema D1 ada di `worker/schema.sql`; binding D1/KV disiapkan (dikomentari) di `wrangler.toml`.

## Versi toolchain

sherpa-onnx 1.12.21 (native diunduh & diverifikasi saat build) · ML Kit Translate 17.0.3 · AGP 8.7.3 · Kotlin 2.0.21 · Gradle 8.11.1 · Compose BOM 2024.12.01 · compileSdk/targetSdk 35 · minSdk 34 · JDK 17.
Lint melaporkan versi dependensi yang lebih baru; peningkatan versi sebaiknya dilakukan sebagai langkah terpisah yang diuji.
