// Copied verbatim from k2-fsa/sherpa-onnx v1.12.21 (sherpa-onnx/kotlin-api), Apache License 2.0.
// Must match the native library version pinned in app/build.gradle.kts. See third_party/sherpa-onnx/.
package com.k2fsa.sherpa.onnx

data class HomophoneReplacerConfig(
    var dictDir: String = "", // unused
    var lexicon: String = "",
    var ruleFsts: String = "",
)
