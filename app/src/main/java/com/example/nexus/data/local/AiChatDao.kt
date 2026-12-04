package com.example.nexus.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AiChatDao {
    @Query(
        """
        SELECT * FROM ai_chat_sessions
        WHERE (:userId IS NULL OR userId = :userId OR userId = 'guest')
        ORDER BY updatedAt DESC
        """
    )
    fun observeSessionsForUser(userId: String?): Flow<List<ChatSessionEntity>>

    @Query(
        """
        SELECT * FROM ai_chat_sessions
        WHERE (:userId IS NULL OR userId = :userId OR userId = 'guest')
          AND title LIKE '%' || :query || '%'
        ORDER BY updatedAt DESC
        """
    )
    fun searchSessionsForUser(userId: String?, query: String): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM ai_chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?

    @Query("SELECT * FROM ai_chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM ai_chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun getMessagesForSession(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessageEntity>)

    @Update
    suspend fun updateMessage(message: ChatMessageEntity)

    @Query("UPDATE ai_chat_sessions SET title = :title, updatedAt = :updatedAt, synced = 0 WHERE id = :sessionId")
    suspend fun renameSession(sessionId: String, title: String, updatedAt: Long)

    @Query("UPDATE ai_chat_sessions SET updatedAt = :updatedAt, synced = 0 WHERE id = :sessionId")
    suspend fun touchSession(sessionId: String, updatedAt: Long)

    @Query("UPDATE ai_chat_sessions SET synced = 1 WHERE id = :sessionId")
    suspend fun markSessionSynced(sessionId: String)

    @Query("UPDATE ai_chat_sessions SET userId = :userId, synced = 0 WHERE userId = 'guest'")
    suspend fun assignGuestChatsToUser(userId: String)

    @Query("DELETE FROM ai_chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("SELECT * FROM ai_chat_sessions ORDER BY updatedAt DESC")
    suspend fun getAllSessionsOnce(): List<ChatSessionEntity>
}
