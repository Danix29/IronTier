# Library rules ship inside each AAR; only gaps they leave go here.

# Compile-time-only annotation referenced by Guava (transitive from CameraX).
-dontwarn com.google.j2objc.annotations.RetainedWith
