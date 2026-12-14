# sherpa-onnx (third-party)

- Project: https://github.com/k2-fsa/sherpa-onnx — Apache License 2.0 (see LICENSE).
- Version: **1.12.21**
- Kotlin bindings: `app/src/main/java/com/k2fsa/sherpa/onnx/` copied from tag `v1.12.21`
  (`sherpa-onnx/kotlin-api`). Demo helper functions were removed; classes are unchanged.
- Native library: `libsherpa-onnx-jni.so` (arm64-v8a, onnxruntime statically linked), downloaded at
  build time from `huggingface.co/csukuangfj/sherpa-onnx-libs` and verified by SHA-256
  (`app/build.gradle.kts`).

The bindings and the native library **must be the same version**: the native code reads Kotlin
fields by name over JNI, and `getResult` returns `Array<Any>` in this version.

## Speech model (downloaded by the app at runtime, not bundled)

`sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06` — Kroko ASR community model by Banafo,
licensed **CC-BY-SA** (https://huggingface.co/Banafo/Kroko-ASR). Pinned to commit
`572aaf4e2e0c603c3fc2a574d096e755a178faa1`; every file is verified by SHA-256 on the device.
