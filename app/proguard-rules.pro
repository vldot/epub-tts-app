# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep sherpa-onnx native methods
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Keep EPUB library classes
-keep class nl.siegmann.epublib.** { *; }

# Keep Gson classes
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
