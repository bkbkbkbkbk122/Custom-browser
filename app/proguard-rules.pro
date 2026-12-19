# GeckoView ships its own consumer rules inside the AAR.
# Keep Room entities' field names stable for schema export readability.
-keep class com.loxry.browser.data.db.** { *; }
-dontwarn org.mozilla.geckoview.**
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**
