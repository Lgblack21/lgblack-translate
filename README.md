# LGBlack Translate

Platform terjemahan **audio & layar real-time** (Inggris → Indonesia) untuk gaming, film, TV, dan streaming.
Dioptimalkan untuk **Samsung Galaxy Tab S9 Ultra** (Android 14+), mode lanskap.

```
PS5 / TV → tangkap audio/video → kenali bahasa Inggris → terjemahkan ke Indonesia → subtitle bilingual di tablet & TV
```

## Status implementasi

| Milestone | Isi | Status |
|---|---|---|
| **1 — Fondasi Android** | Proyek Gradle, UI Compose (7 layar), izin mikrofon, `AudioRecord` 16 kHz mono PCM16, level meter, VAD, noise suppression (jika ada), pemilihan input audio (termasuk USB Audio), gaya subtitle, deteksi USB (UVC/UAC), GitHub Actions | ✅ |
| **2 — Terjemahan live (offline, gratis)** | ASR streaming on-device (sherpa-onnx + Kroko EN), terjemahan on-device (Google ML Kit EN→ID), subtitle parsial + bilingual final, riwayat, latensi nyata, unduh model terverifikasi SHA-256 | ✅ |
| **3 — OCR** | ML Kit Text Recognition (offline): OCR gambar/screenshot (Photo Picker) dengan kotak teks di atas gambar; OCR live dari kamera atau capture card UVC (CameraX) dengan area subtitle yang bisa diatur, deduplikasi baris stabil, terjemahan EN→ID, masuk riwayat | ✅ |
| **4 — Output TV / layar eksternal** | Subtitle di layar eksternal (Android Presentation, mis. Samsung DeX/HDMI out); server web lokal → buka `http://<ip-tablet>:8765` di browser Smart TV (SSE + fallback polling); daftar kamera/capture card | ✅ |
| **Opsional — AI cloud** | Claude Haiku 5.5 lewat Cloudflare Worker milik Anda: terjemahan ML Kit tampil seketika lalu diganti hasil Claude yang lebih natural (berkonteks, per batch); gagal/saldo habis → otomatis tetap ML Kit | ✅ kode + test (Worker diuji dengan SDK resmi & jaringan tiruan). **Belum diuji dengan API key asli.** |
| **5 — Dubbing AI** | TTS Indonesia bawaan perangkat (offline jika suara terpasang), pilihan suara, kecepatan & nada, *audio ducking* aplikasi lain, antrean anti-telat, mikrofon dibisukan saat TTS bicara agar tidak menerjemahkan suaranya sendiri | ✅ |

✅ = diimplementasikan, dikompilasi, unit test & lint lulus, APK dibangun di CI. **Belum ada satu pun yang diuji di Galaxy Tab S9 Ultra fisik** (lingkungan build tidak punya perangkat/emulator). Lihat *Pengujian* dan *Keterbatasan*.

Tidak dibuat (sengaja / di luar jangkauan): overlay di atas aplikasi lain / MediaProjection; foreground service untuk capture di latar belakang; bypass HDCP/DRM (tidak akan pernah).

## Bagaimana "AI"-nya bekerja

Secara bawaan semua model AI berjalan **di tablet, gratis, tanpa API key**:

| Tugas | Model | Ukuran | Butuh internet? |
|---|---|---|---|
| Suara Inggris → teks | Kroko streaming (sherpa-onnx, ONNX Runtime CPU) | ±71 MB | Hanya untuk unduh pertama |
| Teks Inggris → Indonesia | Google ML Kit Translate | ±30 MB | Hanya untuk unduh pertama |
| Teks di layar (OCR) | Google ML Kit Text Recognition (dibundel di APK) | — | Tidak |
| Suara Indonesia (dubbing) | Mesin TTS perangkat (Samsung/Google) | paket suara `id-ID` | Tidak, jika paket suara offline terpasang |
| *(opsional)* Terjemahan lebih natural | Claude Haiku 5.5 (Anthropic) via Cloudflare Worker Anda | — | Ya; bayar per pemakaian (sangat kecil) |

Alur AI cloud: baris subtitle → ML Kit (instan, tampil) → dikumpulkan per batch (maks. 6 baris, 1 permintaan berjalan) + 6 pasang kalimat sebelumnya sebagai konteks → `POST /v1/translate` ke Worker (token aplikasi) → Worker memanggil Claude Haiku 5.5 dengan *structured output* `{"translations": [...]}` → teks Claude menggantikan ML Kit (label "Claude" di Riwayat). Error, saldo habis, atau baris yang menunggu >10 detik → teks ML Kit dipertahankan dan permintaan cloud dijeda 30 detik. Dubbing menunggu teks final agar tidak membaca dua kali. API key Claude hanya ada di Cloudflare.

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
│   └── cloud/                                #   klien gateway + CloudTranslationRefiner (ML Kit → Claude, diuji)
├── models/                                   # unduh + verifikasi model (resume, SHA-256)
├── ocr/                                      # D. OCR: ML Kit, area subtitle, tracker dedup (pure, diuji)
├── subtitle/                                 # E. Subtitle Engine: model, gaya, riwayat + dedup
├── dubbing/                                  # F. TTS Android, kebijakan antrean (pure, diuji), controller
├── output/                                   # G. snapshot subtitle, Presentation, server web TV (diuji)
├── hardware/                                 # USB (UVC/UAC) + daftar kamera (termasuk eksternal)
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
Kamera / UVC / gambar → ML Kit OCR → area subtitle → tracker (stabil 2 frame, dedup) → ML Kit EN→ID → Riwayat
Riwayat + parsial → SubtitleSnapshot ─┬→ Presentation (layar eksternal)
                                      ├→ server HTTP lokal :8765 (SSE /events, /snapshot) → browser TV
                                      └→ DubbingController → TextToSpeech id-ID (mic dibisukan saat bicara)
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

**Update ke versi baru:** cukup pasang APK debug yang baru di atas yang lama (*Update/Perbarui*) — tidak perlu hapus aplikasi, pengaturan & model tetap ada. Mulai v0.7.0 semua APK debug ditandatangani kunci tetap (`app/signing/`). Versi sebelum itu memakai kunci acak per build, jadi **satu kali** saat pindah dari versi ≤0.6.0 aplikasi lama harus dihapus dulu.

Log diagnosa: `adb logcat | grep LGB/`

## Penggunaan

### 1. Pertama kali: unduh model (sekali, ±100 MB, pakai Wi-Fi)
Buka **Live** (atau **Pengaturan → Model offline**) → tekan **Unduh** pada *Pengenalan suara Inggris* dan *Terjemahan Inggris → Indonesia*. Setelah selesai, semuanya jalan tanpa internet.

### 2. Live Translate (audio)
- **Mode mikrofon:** taruh tablet dekat speaker TV/PS5 → **Live → Start** (atau **Beranda → Mulai Cepat**).
- **Mode capture card:** capture card HDMI yang mendukung **USB Audio Class** muncul sebagai "USB Audio · …" di **Live → Sumber audio**.
- Teks Inggris muncul miring saat orang bicara; ±1 detik setelah kalimat selesai muncul baris final + terjemahan Indonesia, lalu masuk **Riwayat**.
- **Dialog cepat antar karakter (mis. cutscene game):** tiap kalimat jadi baris subtitle sendiri. Kalimat yang sudah selesai langsung dikunci walaupun karakter berikutnya langsung menyahut tanpa jeda (jeda 0,1–0,4 dtk terlalu pendek untuk deteksi akhir ucapan). Baris sebelumnya tetap tampil kecil & redup di atas baris terbaru supaya sempat dibaca.
- **Subtitle hilang otomatis** seperti subtitle film: default 4 detik setelah terjemahannya muncul (kalimat panjang dapat tambahan waktu baca, maks. +3 dtk), di tablet, layar penuh, layar eksternal, dan halaman TV. Atur di **Pengaturan → Subtitle hilang setelah** (0 = tampil terus sampai ada yang bicara lagi). Riwayat tetap menyimpan semua baris.

### 3. OCR Translate (teks di layar)
- **Gambar:** OCR → *Gambar* → **Pilih gambar** (screenshot/foto). Teks terdeteksi diberi kotak, lalu diterjemahkan per blok.
- **Live:** OCR → *Live* → izinkan **Kamera** → pilih kamera (belakang, atau capture card UVC jika terdeteksi sebagai kamera eksternal) → atur slider **area subtitle** (garis hijau) agar hanya bagian bawah layar game/film yang dibaca → **Mulai**. Baris yang sama tidak diterjemahkan berulang.

### 4. Output ke TV
Di **Perangkat → Output subtitle**:
- **Layar eksternal:** saat tablet tersambung ke monitor/TV (HDMI out / DeX / layar nirkabel), subtitle tampil layar penuh di sana otomatis.
- **Browser TV:** aktifkan *Server web lokal* → aplikasi menampilkan alamat seperti `http://192.168.1.20:8765` → buka alamat itu di browser Smart TV / HP / laptop di **Wi-Fi yang sama**. Subtitle ikut bergerak live. Tidak ada password: hanya aktifkan di jaringan rumah yang Anda percaya.

### 5. Dubbing Indonesia
**Dubbing** → aktifkan → pilih suara, kecepatan, nada → **Tes suara**. Saat Live/OCR berjalan, setiap terjemahan baru dibacakan. Jika antrean tertinggal, kalimat lama dilewati supaya tetap sinkron. Disarankan memakai earphone/Bluetooth; mikrofon otomatis "dibisukan" selama TTS bicara. Jika suara Indonesia belum ada: Settings Android → *General management → Text-to-speech* → unduh bahasa Indonesia.

### 5b. Layar penuh
**Live → Layar penuh (subtitle saja)**: subtitle besar di layar hitam tanpa sidebar, tombol, dan status bar. Ketuk layar untuk memunculkan Start/Stop dan **Keluar** (atau tekan Back). Cocok saat tablet ditaruh di bawah TV sambil main PS5.

### 6. Pengaturan
Ukuran font, opasitas, posisi subtitle, tampilkan teks Inggris, layar tetap menyala, AI cloud.

### 7. (Opsional) Terjemahan lebih natural dengan Claude Haiku
Biaya kira-kira **±US$0,06 (±Rp1.000) per 2 jam** dialog (perkiraan kasar dengan harga Claude Haiku 5.5 US$0,10 / US$0,50 per 1 juta token masuk/keluar; cek harga terbaru di situs Anthropic). Semua langkah bisa dari browser HP/tablet:

1. **API key Claude** — buka console.anthropic.com → daftar → *Billing*: isi saldo (prabayar; matikan *auto-reload* agar tagihan tidak bisa melebihi saldo; bisa juga pasang *spend limit*) → *API Keys* → *Create Key* → salin (`sk-ant-…`).
2. **Token aplikasi** — buat teks acak panjang (mis. 40 karakter dari password generator). Ini `APP_TOKEN`; nanti diisi juga di aplikasi.
3. **Cloudflare** (gratis) — daftar di dash.cloudflare.com → buka *Workers & Pages* sekali (untuk membuat subdomain `<nama>.workers.dev`) → salin **Account ID** → *My Profile → API Tokens → Create Token* → template **Edit Cloudflare Workers** → salin token.
4. **Secret GitHub** — repo ini → *Settings → Secrets and variables → Actions → New repository secret*: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `ANTHROPIC_API_KEY`, `APP_TOKEN`.
5. **Deploy** — tab *Actions* → **Deploy gateway** → *Run workflow*. Setelah hijau, buka `https://lgblack-gateway.<nama>.workers.dev/health` → harus `"providerConfigured":true,"authConfigured":true`.
6. **Di aplikasi** — *Pengaturan → AI cloud*: isi URL Worker + token → **Simpan** → **Tes koneksi** (menerjemahkan satu kalimat contoh) → aktifkan **Gunakan Claude Haiku**.

**Saldo AI:** di *Pengaturan → AI cloud → Saldo AI*, tekan **Atur saldo** dan masukkan saldo yang tertera di Claude Console. Aplikasi lalu menampilkan **perkiraan sisa saldo** secara real-time (Worker menghitung biaya tiap permintaan dari jumlah token × harga di `wrangler.toml`), peringatan saat sisa < $0,50, total pemakaian, dan tombol **Cek saldo asli** (membuka Claude Console). Claude API tidak menyediakan endpoint sisa saldo untuk API key biasa, jadi angka ini perkiraan — cocokkan sesekali dengan Console. Jika saldo benar-benar habis, aplikasi menampilkan "Saldo Claude API habis" dan otomatis memakai ML Kit.

Selama Live/OCR Live berjalan, kartu *Mesin AI* menampilkan jumlah baris yang diterjemahkan Claude dan rata-rata waktunya; *Riwayat* menandai tiap baris "Claude" atau "ML Kit". Catatan: teks subtitle dikirim ke Anthropic lewat Cloudflare — jangan aktifkan untuk percakapan pribadi.

### Keterbatasan (jujur)
- Belum diuji di tablet fisik; kecepatan nyata di Snapdragon 8 Gen 2 belum diukur.
- ML Kit menerjemahkan per kalimat tanpa konteks; slang/idiom game bisa terdengar kaku (aktifkan Claude Haiku untuk hasil lebih natural).
- Model suara hanya bahasa Inggris; musik/efek keras dan dialog bertumpuk menurunkan akurasi.
- Tidak ada pengenalan pembicara (siapa yang bicara). Pemisahan baris antar karakter bergantung pada tanda baca dari model suara: kalau dua karakter bicara tanpa jeda **dan** model tidak memberi titik/tanda tanya di antaranya, kalimatnya tetap bisa tergabung.
- Capture/OCR berhenti saat aplikasi keluar dari layar (belum ada foreground service). Aplikasi tidak bisa membaca layar aplikasi lain.
- Video capture card hanya bisa dipakai jika Android mengenalinya sebagai kamera eksternal (bergantung firmware tablet); jika tidak, gunakan audionya saja atau kamera belakang yang diarahkan ke TV.
- Ducking hanya mengecilkan audio aplikasi lain di tablet, bukan volume TV.

### Catatan perangkat keras
- Kabel **HDMI → USB-C biasa bukan capture card** (itu adaptor *output* layar) dan tidak akan terdeteksi sebagai input.
- PS5 memakai **HDCP**; untuk gameplay, matikan di PS5: *Settings → System → HDMI → Enable HDCP*. Konten berproteksi DRM (Netflix, dsb.) tidak akan dan tidak boleh ditangkap; aplikasi ini tidak melewati DRM.

## Pengujian yang sudah dilakukan

- Gateway Claude: 11 test Node — validasi permintaan, prompt batch, validasi jawaban, auth, dan uji ujung-ke-ujung handler Worker memakai **SDK resmi Anthropic** dengan jaringan tiruan (bentuk request ke `/v1/messages`, model, structured output, tanpa parameter sampling; refusal, jumlah baris salah, 402 saldo habis, 429 rate limit). Bundling Worker dicek dengan `wrangler deploy --dry-run`.
- Aplikasi: 14 test klien gateway, perkiraan saldo & refiner (penggantian ML Kit→Claude, batch berurutan, konteks, fallback saat error + jeda, penyelamatan saat ML Kit gagal, baris basi, nonaktif). **Belum diuji dengan API key / Cloudflare asli.**
- 70 unit test JVM lainnya: audio/VAD, USB, riwayat, transcriber, pipeline, downloader (resume Range, checksum), pemotong kalimat & penguncian kalimat dini, timer subtitle hilang otomatis, OCR (area subtitle, tracker stabil/dedup), kebijakan antrean dubbing & nama suara, server web (HTTP `/snapshot`, `/health`, SSE).
- Lint 0 error; `assembleDebug` + `assembleRelease` (R8) sukses; CI GitHub Actions.
- Halaman TV dites di Chromium headless dengan server tiruan: mode SSE dan polling, update live, 0 error JS.
- Dialog cepat: percakapan 2 suara sintetis (10 baris, jeda 0,15 dan 0,3 dtk) diputar ke model Kroko asli di PC. Sebelumnya hampir seluruh percakapan jadi 1–2 subtitle panjang; dengan penguncian kalimat dini, tiap baris karakter keluar terpisah (1 baris di uji 0,3 dtk masih terpotong batas 12 dtk → batas dinaikkan ke 20 dtk). Belum diuji dengan audio game asli.
- Model ASR dipilih lewat benchmark (Kroko: WER ±3% pada audio bersih & simulasi suara TV 15/5 dB, ±0,03× real-time); binding Kotlin sherpa-onnx cocok dengan native v1.12.21; file model identik dengan demo resmi.
- **Belum** diuji: semua hal yang butuh perangkat nyata — tablet, kamera/UVC, ML Kit di Play services, TTS, layar eksternal, TV di LAN.

## Cloudflare Worker (gateway AI cloud)

Cara termudah: workflow **Deploy gateway** (lihat *Penggunaan → 7*). Cara manual dari PC:

```bash
cd worker
npm install
npm run typecheck && npm test
npx wrangler login
npx wrangler deploy                         # → https://lgblack-gateway.<akun>.workers.dev
npx wrangler secret put ANTHROPIC_API_KEY   # key Claude, hanya di Cloudflare
npx wrangler secret put APP_TOKEN           # token acak panjang, juga diisi di aplikasi
```

| Endpoint | Keterangan |
|---|---|
| `GET /health` | status konfigurasi (provider, model, key/token terpasang atau tidak — tanpa membuka secret) |
| `POST /v1/translate` | auth `Authorization: Bearer <APP_TOKEN>`; body `{"lines": ["…", …] (1–8), "context": {"history": [{"source","target"}], "domain", "glossary"}}` → `{"translations": [...]}`. Error: `401 unauthorized`, `402 credits_exhausted`, `429 rate_limited`, `422 refused`, `503 provider_not_configured` |

Variabel (`wrangler.toml`): `TRANSLATION_PROVIDER` = `anthropic` (default) atau `openai`; `TRANSLATION_MODEL` = `claude-haiku-5-5`. `PRICE_INPUT_USD_PER_MTOK` / `PRICE_OUTPUT_USD_PER_MTOK` (0,10 / 0,50) dipakai untuk mengirim `usage.costUsd` ke aplikasi — perbarui jika harga Anthropic berubah. Secret: `ANTHROPIC_API_KEY` (atau `OPENAI_API_KEY`), `APP_TOKEN`. Panggilan Claude: effort `low`, structured output JSON schema, timeout 15 s, 1 retry. Jika token aplikasi bocor, ganti `APP_TOKEN` (jalankan ulang workflow) lalu perbarui di aplikasi.

## Versi toolchain

sherpa-onnx 1.12.21 (native diunduh & diverifikasi saat build) · Anthropic TypeScript SDK 1.20 (Worker) · ML Kit Translate 17.0.3 · ML Kit Text Recognition 16.0.1 · CameraX 1.4.1 · AGP 8.7.3 · Kotlin 2.0.21 · Gradle 8.11.1 · Compose BOM 2024.12.01 · compileSdk/targetSdk 35 · minSdk 34 · JDK 17.
Lint melaporkan versi dependensi yang lebih baru; peningkatan versi sebaiknya dilakukan sebagai langkah terpisah yang diuji.
