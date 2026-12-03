# Keep the Android entry point and reflection-driven runtime metadata stable.
-keep class vn.penguos.runtime.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-dontwarn org.apache.commons.compress.**
