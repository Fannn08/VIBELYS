# Engine models are serialized with kotlinx.serialization (its own rules ship in the library).
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ONNX Runtime (poster cut-out) is called from native code by class and method name.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Kuromoji (Japanese romanization of lyrics) loads its dictionary classes reflectively.
-keep class com.atilika.kuromoji.** { *; }
-dontwarn com.atilika.kuromoji.**

# ZXing (PC sync QR) is plain Java with nothing reflective: R8 keeps only the QR reader the scanner calls (the other
# barcode formats were kept whole before, about ... of dex for nothing).

# Voice chat Live Room (LiveKit + WebRTC)
-keep class livekit.** { *; }
-keep class io.livekit.** { *; }
-keep class org.webrtc.** { *; }
-dontwarn javax.sip.**
-dontwarn gov.nist.**
-dontwarn javax.naming.**

# R8 (build rilis): LiveKit/WebRTC menyebut kelas JNI (jni_zero) yang tidak ada di classpath.
-dontwarn livekit.**
-dontwarn io.livekit.**
-dontwarn org.webrtc.**
-dontwarn org.jni_zero.**
