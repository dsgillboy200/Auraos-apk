# Keep AuraOS JavaScript bridge methods intact if minification is ever enabled
-keepclassmembers class com.auraos.dex.MainActivity$AuraNativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*
