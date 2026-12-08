# WorkManager creates its Room database by reflection; without this the release build crashes on start.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
