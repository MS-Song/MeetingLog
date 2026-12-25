package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SorokDao {

    // Categories
    @Query("SELECT * FROM meeting_categories ORDER BY id ASC")
    fun observeCategories(): Flow<List<MeetingCategoryEntity>>

    @Query("SELECT COUNT(*) FROM meeting_categories")
    suspend fun getCategoryCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(entity: MeetingCategoryEntity): Long

    @Query("DELETE FROM meeting_categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    // Speakers
    @Query("SELECT * FROM speaker_profiles ORDER BY updatedAt DESC")
    fun observeSpeakers(): Flow<List<SpeakerProfileEntity>>

    @Query("SELECT * FROM speaker_profiles")
    suspend fun getSpeakersOnce(): List<SpeakerProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpeaker(entity: SpeakerProfileEntity): Long

    @Update
    suspend fun updateSpeaker(entity: SpeakerProfileEntity)

    @Query("DELETE FROM speaker_profiles WHERE id = :id")
    suspend fun deleteSpeaker(id: Long)

    // Glossary
    @Query("SELECT * FROM glossary_terms ORDER BY term ASC")
    fun observeGlossary(): Flow<List<GlossaryTermEntity>>

    @Query("SELECT * FROM glossary_terms")
    suspend fun getGlossaryOnce(): List<GlossaryTermEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGlossaryTerm(entity: GlossaryTermEntity): Long

    @Query("DELETE FROM glossary_terms WHERE id = :id")
    suspend fun deleteGlossaryTerm(id: Long)

    // Style Samples
    @Query("SELECT * FROM style_samples ORDER BY createdAt DESC")
    fun observeStyleSamples(): Flow<List<StyleSampleEntity>>

    @Query("SELECT * FROM style_samples ORDER BY createdAt DESC")
    suspend fun getStyleSamplesOnce(): List<StyleSampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStyleSample(entity: StyleSampleEntity): Long

    @Query("DELETE FROM style_samples WHERE id = :id")
    suspend fun deleteStyleSample(id: Long)

    // Calendar Rules
    @Query("SELECT * FROM calendar_rules ORDER BY id ASC")
    fun observeCalendarRules(): Flow<List<CalendarRuleEntity>>

    @Query("SELECT COUNT(*) FROM calendar_rules")
    suspend fun getCalendarRuleCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalendarRule(entity: CalendarRuleEntity): Long

    @Update
    suspend fun updateCalendarRule(entity: CalendarRuleEntity)

    @Query("DELETE FROM calendar_rules WHERE id = :id")
    suspend fun deleteCalendarRule(id: Long)

    // Meetings
    @Query("SELECT * FROM meetings ORDER BY startedAt DESC")
    fun observeMeetings(): Flow<List<MeetingEntity>>

    @Query("SELECT * FROM meetings WHERE id = :meetingId LIMIT 1")
    fun observeMeetingById(meetingId: Long): Flow<MeetingEntity?>

    @Query("SELECT * FROM meetings WHERE id = :meetingId LIMIT 1")
    suspend fun getMeetingByIdOnce(meetingId: Long): MeetingEntity?

    @Query("SELECT * FROM meetings WHERE summaryStatus = 'QUEUED_FOR_AI' ORDER BY startedAt DESC")
    suspend fun getQueuedAiMeetingsOnce(): List<MeetingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeeting(entity: MeetingEntity): Long

    @Update
    suspend fun updateMeeting(entity: MeetingEntity)

    @Query("DELETE FROM meetings WHERE id = :meetingId")
    suspend fun deleteMeeting(meetingId: Long)

    // Segments
    @Query("SELECT * FROM transcript_segments WHERE meetingId = :meetingId ORDER BY offsetMillis ASC, id ASC")
    fun observeSegmentsForMeeting(meetingId: Long): Flow<List<TranscriptSegmentEntity>>

    @Query("SELECT * FROM transcript_segments WHERE meetingId = :meetingId ORDER BY offsetMillis ASC, id ASC")
    suspend fun getSegmentsForMeetingOnce(meetingId: Long): List<TranscriptSegmentEntity>

    @Query("SELECT * FROM transcript_segments ORDER BY id DESC")
    fun observeAllSegments(): Flow<List<TranscriptSegmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(entity: TranscriptSegmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(entities: List<TranscriptSegmentEntity>)

    @Update
    suspend fun updateSegment(entity: TranscriptSegmentEntity)

    // Action Items
    @Query("SELECT * FROM action_items WHERE meetingId = :meetingId ORDER BY isCompleted ASC, id ASC")
    fun observeActionItemsForMeeting(meetingId: Long): Flow<List<ActionItemEntity>>

    @Query("SELECT * FROM action_items ORDER BY isCompleted ASC, id DESC")
    fun observeAllActionItems(): Flow<List<ActionItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActionItems(entities: List<ActionItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActionItem(entity: ActionItemEntity): Long

    @Update
    suspend fun updateActionItem(entity: ActionItemEntity)

    @Query("DELETE FROM action_items WHERE meetingId = :meetingId")
    suspend fun deleteActionItemsForMeeting(meetingId: Long)

    @Query("DELETE FROM action_items WHERE id = :id")
    suspend fun deleteActionItem(id: Long)
}
