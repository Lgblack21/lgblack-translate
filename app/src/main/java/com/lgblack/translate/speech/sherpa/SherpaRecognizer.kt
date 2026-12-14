package com.lgblack.translate.speech.sherpa

import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.lgblack.translate.core.AppLog
import com.lgblack.translate.models.AsrModelManager
import com.lgblack.translate.speech.StreamingAsrBackend

/**
 * Offline streaming recogniser backed by sherpa-onnx (k2-fsa) running an on-device transducer.
 * Loading the model takes a moment and ~100+ MB RAM, so one instance is kept and reused;
 * each translation session opens a cheap [OnlineStream].
 */
class SherpaRecognizer private constructor(private val recognizer: OnlineRecognizer) {

    fun openSession(): StreamingAsrBackend = Session(recognizer, recognizer.createStream())

    fun release() = recognizer.release()

    private class Session(private val r: OnlineRecognizer, private val s: OnlineStream) : StreamingAsrBackend {
        override fun acceptWaveform(samples: FloatArray, sampleRate: Int) = s.acceptWaveform(samples, sampleRate)
        override fun decode() { while (r.isReady(s)) r.decode(s) }
        override fun isEndpoint(): Boolean = r.isEndpoint(s)
        override fun currentText(): String = r.getResult(s).text
        override fun reset() = r.reset(s)
        override fun close() = s.release()
    }

    companion object {
        private const val TAG = "Sherpa"

        /**
         * Endpointing tuned for subtitles (measured with the Kroko model):
         *  rule2 = 0.6 s trailing silence after speech → final ≈1 s after the speaker stops;
         *  rule3 = 20 s cap for unpunctuated run-on speech. Finished sentences no longer wait for
         *  the endpoint (SubtitlePipeline commits them early), and a 12 s cap measurably cut
         *  lines mid-sentence in fast dialogue ("Not this | time."). Lowering rule2 does not
         *  separate quick exchanges (0.2–0.3 s gaps stayed merged at rule2 0.3 s) and splits
         *  more sentences mid-way, so it stays at 0.6 s.
         */
        fun endpointConfig() = EndpointConfig(
            rule1 = EndpointRule(false, 2.4f, 0.0f),
            rule2 = EndpointRule(true, 0.6f, 0.0f),
            rule3 = EndpointRule(false, 0.0f, 20.0f),
        )

        /** Must be called off the main thread. Throws if the native library or model fails. */
        fun load(models: AsrModelManager, numThreads: Int = 2): SherpaRecognizer {
            val spec = models.spec
            val config = OnlineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = models.fileOf(spec.encoder).absolutePath,
                        decoder = models.fileOf(spec.decoder).absolutePath,
                        joiner = models.fileOf(spec.joiner).absolutePath,
                    ),
                    tokens = models.fileOf(spec.tokens).absolutePath,
                    numThreads = numThreads,
                    provider = "cpu",
                ),
                endpointConfig = endpointConfig(),
                enableEndpoint = true,
                decodingMethod = "greedy_search",
            )
            val t0 = System.nanoTime()
            val recognizer = OnlineRecognizer(assetManager = null, config = config)
            AppLog.i(TAG, "Loaded ${spec.id} in ${(System.nanoTime() - t0) / 1_000_000} ms")
            return SherpaRecognizer(recognizer)
        }
    }
}
