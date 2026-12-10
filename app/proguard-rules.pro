# Keep crash reports readable: shrink and optimise, but don't rename.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# The app's own code is kept whole: names are used in settings, routes, error classes and reflection-free
# JSON, and a missing class would only show up on a device. The libraries (Compose, Media3, Coil, OkHttp)
# still get shrunk and optimised, which is where most of the size and startup cost is.
-keep class com.lordoftheepgs.** { *; }

# XML pull parsing comes from the Android framework at run time.
-dontwarn org.xmlpull.v1.**
-dontwarn org.kxml2.**

# Optional dependencies that libraries reference but this app doesn't ship.
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
