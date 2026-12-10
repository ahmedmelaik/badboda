# Media3 and Compose ship their own consumer rules.
-keep class com.melaik.badboda.core.ui.cast.BadbodaCastOptionsProvider { *; }
-keep class com.melaik.badboda.core.ui.cast.BadbodaCast*Fragment { <init>(); }
# jaudiotagger reads tag classes by reflection
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# ONNX Runtime calls into these from native code
-keep class ai.onnxruntime.** { *; }
