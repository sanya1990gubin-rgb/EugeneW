# Keep Room entities/DAOs and Widget receiver for release shrinking
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.widget.SearchBarWidgetProvider { *; }
-keep class com.example.core.model.** { *; }
-keep class com.example.core.share.NfcLinkHostApduService { *; }
-keep class com.google.zxing.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.annotation.**
