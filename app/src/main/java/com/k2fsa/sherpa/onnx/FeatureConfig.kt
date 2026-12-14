// Copied verbatim from k2-fsa/sherpa-onnx v1.12.21 (sherpa-onnx/kotlin-api), Apache License 2.0.
// Must match the native library version pinned in app/build.gradle.kts. See third_party/sherpa-onnx/.
package com.k2fsa.sherpa.onnx

data class FeatureConfig(
    var sampleRate: Int = 16000,
    var featureDim: Int = 80,
    var dither: Float = 0.0f
)

fun getFeatureConfig(sampleRate: Int, featureDim: Int): FeatureConfig {
    return FeatureConfig(sampleRate = sampleRate, featureDim = featureDim)
}
