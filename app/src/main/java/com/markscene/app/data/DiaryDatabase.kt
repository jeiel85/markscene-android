package com.markscene.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.markscene.app.domain.Photo
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** 날짜는 모두 `LocalDate.toEpochDay()` 로 둔다. 여행을 가도 일기의 날짜는 바뀌지 않는다. */
@Entity(tableName = "photos", indices = [Index("day")])
data class PhotoRow(
    @PrimaryKey val id: String,
    val file: String,
    val day: Long,
    val takenAt: Long,
    val caption: String,
    val place: String,
    val words: String,
    val aspect: Float,
    val colour: Int,
    val voice: String?
)

@Entity(
    tableName = "tags",
    primaryKeys = ["photoId", "name"],
    foreignKeys = [
        ForeignKey(
            entity = PhotoRow::class,
            parentColumns = ["id"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class TagRow(val photoId: String, val name: String)

@Entity(tableName = "days")
data class DayRow(@PrimaryKey val day: Long, val note: String = "", val coverId: String? = null)

data class PhotoWithTags(
    @Embedded val photo: PhotoRow,
    @Relation(parentColumn = "id", entityColumn = "photoId") val tags: List<TagRow>
) {
    fun toPhoto() = Photo(
        id = photo.id,
        file = photo.file,
        day = LocalDate.ofEpochDay(photo.day),
        takenAt = photo.takenAt,
        caption = photo.caption,
        place = photo.place,
        words = photo.words,
        aspect = photo.aspect,
        colour = photo.colour,
        voice = photo.voice,
        tags = tags.map { it.name }
    )
}

fun Photo.toRow() = PhotoRow(id, file, day.toEpochDay(), takenAt, caption, place, words, aspect, colour, voice)

@Dao
interface DiaryDao {
    @Transaction
    @Query("SELECT * FROM photos ORDER BY takenAt, id")
    fun photos(): Flow<List<PhotoWithTags>>

    @Transaction
    @Query("SELECT * FROM photos ORDER BY takenAt, id")
    suspend fun allPhotos(): List<PhotoWithTags>

    @Query("SELECT * FROM days")
    fun days(): Flow<List<DayRow>>

    @Query("SELECT * FROM days")
    suspend fun allDays(): List<DayRow>

    @Query("SELECT * FROM days WHERE day = :day")
    suspend fun day(day: Long): DayRow?

    @Upsert
    suspend fun putDay(day: DayRow)

    /** 이미 있는 사진이면 그대로 둔다. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPhoto(photo: PhotoRow): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<TagRow>)

    @Query("DELETE FROM tags WHERE photoId = :photoId AND name = :name")
    suspend fun removeTag(photoId: String, name: String)

    @Query("UPDATE photos SET caption = :caption WHERE id = :id")
    suspend fun setCaption(id: String, caption: String)

    @Query("UPDATE photos SET place = :place WHERE id = :id")
    suspend fun setPlace(id: String, place: String)

    @Query("UPDATE photos SET words = :words WHERE id = :id")
    suspend fun setWords(id: String, words: String)

    @Query("UPDATE photos SET day = :day WHERE id = :id")
    suspend fun setDay(id: String, day: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM photos WHERE id = :id)")
    suspend fun has(id: String): Boolean

    @Query("SELECT file FROM photos WHERE id = :id")
    suspend fun file(id: String): String?

    @Query("UPDATE photos SET file = :file, aspect = :aspect, colour = :colour WHERE id = :id")
    suspend fun setFile(id: String, file: String, aspect: Float, colour: Int)

    @Query("DELETE FROM photos WHERE id = :id")
    suspend fun deletePhoto(id: String)
}

@Database(entities = [PhotoRow::class, TagRow::class, DayRow::class], version = 1, exportSchema = true)
abstract class DiaryDatabase : RoomDatabase() {
    abstract fun dao(): DiaryDao

    companion object {
        /** 옛 앱의 `markscene.db` 와 다른 파일이다. 옛 파일은 고치지 않고 남겨 둔다. */
        const val NAME = "diary.db"

        fun open(context: Context): DiaryDatabase =
            Room.databaseBuilder(context, DiaryDatabase::class.java, NAME).build()
    }
}
