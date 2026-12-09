# MuseHolder ProGuard rules (release build).
# Keep the data classes used for local JSON storage.
-keep class com.museholder.app.data.** { *; }
# OkHttp / Okio.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
