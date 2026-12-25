package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MeetingCategoryEntity::class,
        SpeakerProfileEntity::class,
        GlossaryTermEntity::class,
        StyleSampleEntity::class,
        CalendarRuleEntity::class,
        MeetingEntity::class,
        TranscriptSegmentEntity::class,
        ActionItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SorokDatabase : RoomDatabase() {
    abstract fun sorokDao(): SorokDao

    companion object {
        @Volatile
        private var INSTANCE: SorokDatabase? = null

        fun getInstance(context: Context): SorokDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SorokDatabase::class.java,
                    "sorok_encrypted_notes.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
