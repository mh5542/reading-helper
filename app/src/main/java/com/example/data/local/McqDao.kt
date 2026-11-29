package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface McqDao {
  @Query("SELECT * FROM questions ORDER BY id ASC")
  fun observeAllQuestions(): Flow<List<QuestionEntity>>

  @Query("SELECT * FROM questions ORDER BY id ASC")
  suspend fun getAllQuestionsOnce(): List<QuestionEntity>

  @Query("SELECT * FROM questions WHERE id IN (:ids)")
  suspend fun getQuestionsByIds(ids: List<Long>): List<QuestionEntity>

  @Query("SELECT * FROM questions WHERE pathKey = :pathKey")
  suspend fun getQuestionsByExactPath(pathKey: String): List<QuestionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<QuestionEntity>)

  @Query("DELETE FROM questions WHERE pathKey = :pathKey")
  suspend fun deleteByExactPath(pathKey: String)

  @Query("DELETE FROM questions WHERE pathKey = :pathKey OR pathKey LIKE :pathPrefix")
  suspend fun deleteByPathPrefix(pathKey: String, pathPrefix: String)

  @Query(
    """
    UPDATE questions
    SET seen = 1,
        attempts = attempts + 1,
        correctCount = correctCount + :correctIncrement,
        isWrong = :isWrong
    WHERE id = :questionId
    """
  )
  suspend fun recordMcqAnswer(questionId: Long, correctIncrement: Int, isWrong: Boolean)

  @Query("UPDATE questions SET memorized = :memorized WHERE id = :questionId")
  suspend fun updateMemorized(questionId: Long, memorized: Int)

  @Transaction
  suspend fun replacePathQuestions(pathKey: String, newItems: List<QuestionEntity>) {
    deleteByExactPath(pathKey)
    if (newItems.isNotEmpty()) {
      upsertAll(newItems)
    }
  }

  @Query("SELECT * FROM active_session WHERE slotId = 1")
  fun observeActiveSession(): Flow<ActiveSessionEntity?>

  @Query("SELECT * FROM active_session WHERE slotId = 1")
  suspend fun getActiveSessionOnce(): ActiveSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun saveActiveSession(session: ActiveSessionEntity)

  @Query("DELETE FROM active_session WHERE slotId = 1")
  suspend fun clearActiveSession()
}
