package com.lgblack.translate.models

/** A file of an on-device model, pinned to an exact upstream revision and checksum. */
data class ModelFile(val name: String, val sizeBytes: Long, val sha256: String)

data class AsrModelSpec(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val encoder: ModelFile,
    val decoder: ModelFile,
    val joiner: ModelFile,
    val tokens: ModelFile,
    val attribution: String,
) {
    val files: List<ModelFile> get() = listOf(encoder, decoder, joiner, tokens)
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }
    fun urlOf(f: ModelFile) = "$baseUrl/${f.name}"
}

/**
 * Speech models the app can download. Chosen after an offline benchmark (streaming, 20 ms chunks):
 * Kroko EN was the smallest (≈68 MB) and fastest candidate, stayed accurate with simulated TV-room
 * noise, and outputs punctuation + casing, which improves sentence splitting and translation.
 */
object AsrModelCatalog {
    private const val KROKO_REPO = "csukuangfj/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06"
    private const val KROKO_COMMIT = "572aaf4e2e0c603c3fc2a574d096e755a178faa1"

    val KROKO_EN = AsrModelSpec(
        id = "kroko-en-2025-08-06",
        displayName = "Kroko English (streaming)",
        baseUrl = "https://huggingface.co/$KROKO_REPO/resolve/$KROKO_COMMIT",
        encoder = ModelFile("encoder.onnx", 70_092_599, "d4881c57449d581e0770fd53fa66c2fdc6cd167d92ece7c715e603defc96d9d4"),
        decoder = ModelFile("decoder.onnx", 617_488, "455ba38466fce8d5a57e7db68a323b684079ca4d9e1dd93a740d9b2429aae3b1"),
        joiner = ModelFile("joiner.onnx", 336_817, "d406f616736350e2a7df3e39398b78eb2fc1a2ca6973a19d3853fa3227e25b52"),
        tokens = ModelFile("tokens.txt", 6_310, "396dbeb5f4858875690716084f54e90d339679d0ba3e6b5b584f3d7589254d2d"),
        attribution = "Kroko ASR community model oleh Banafo · lisensi CC-BY-SA",
    )

    val DEFAULT = KROKO_EN
}
