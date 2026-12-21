-keep class com.arthenica.** { *; }
-dontwarn com.arthenica.**

# --- Vosk speech recognition + its JNA bridge are used reflectively and through JNI.
# Without these R8 strips com.sun.jna.Library and friends, and loading the model dies
# at runtime with NoClassDefFoundError.
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-dontwarn org.vosk.**
-dontwarn com.sun.jna.**
