# OpenCV usa JNI: hay que conservar sus clases Java.
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**
