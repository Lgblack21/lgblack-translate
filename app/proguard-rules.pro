# LGBlack Translate — R8 rules.
# Compose, AndroidX and DataStore ship their own consumer rules; nothing extra is needed yet.
# Keep line numbers for readable crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# sherpa-onnx: the native library reads config fields and calls methods by name via JNI.
-keep class com.k2fsa.sherpa.onnx.** { *; }
