package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.McqQuestion
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

@Entity(
  tableName = "questions",
  indices = [Index(value = ["uniqueKey"], unique = true), Index(value = ["pathKey"])],
)
data class QuestionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val uniqueKey: String,
  val pathKey: String,
  val pathJson: String,
  val subject: String,
  val topic: String,
  val question: String,
  val optionsJson: String,
  val answerIndex: Int,
  val explanation: String,
  val seen: Boolean,
  val attempts: Int,
  val correctCount: Int,
  val isWrong: Boolean,
  val memorized: Int?,
)

@Entity(tableName = "active_session")
data class ActiveSessionEntity(
  @PrimaryKey val slotId: Int = 1,
  val snapshotJson: String,
  val updatedAtMillis: Long,
)

object RoomJsonMapper {
  private val moshi: Moshi = Moshi.Builder().build()
  private val stringListAdapter =
    moshi.adapter<List<String>>(
      Types.newParameterizedType(List::class.java, String::class.java)
    )

  fun toDomain(entity: QuestionEntity): McqQuestion {
    val pathList = stringListAdapter.fromJson(entity.pathJson).orEmpty()
    val optList = stringListAdapter.fromJson(entity.optionsJson).orEmpty()
    return McqQuestion(
      id = entity.id,
      path = pathList,
      subject = entity.subject,
      topic = entity.topic,
      question = entity.question,
      options = optList,
      answerIndex = entity.answerIndex,
      explanation = entity.explanation,
      seen = entity.seen,
      attempts = entity.attempts,
      correctCount = entity.correctCount,
      isWrong = entity.isWrong,
      memorized = entity.memorized,
    )
  }

  fun toEntity(model: McqQuestion): QuestionEntity {
    return QuestionEntity(
      id = model.id,
      uniqueKey = model.uniqueKey,
      pathKey = model.pathKey,
      pathJson = stringListAdapter.toJson(model.path),
      subject = model.subject,
      topic = model.topic,
      question = model.question,
      optionsJson = stringListAdapter.toJson(model.options),
      answerIndex = model.answerIndex,
      explanation = model.explanation,
      seen = model.seen,
      attempts = model.attempts,
      correctCount = model.correctCount,
      isWrong = model.isWrong,
      memorized = model.memorized,
    )
  }
}
