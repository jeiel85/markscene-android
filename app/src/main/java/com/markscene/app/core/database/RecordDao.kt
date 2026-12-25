package com.markscene.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordDao {
    @Transaction
    @Query("SELECT * FROM photo_records ORDER BY createdAt DESC")
    fun observeAllRecords(): Flow<List<PhotoRecordWithTags>>

    @Query("SELECT COUNT(*) FROM photo_records")
    fun observeRecordCount(): Flow<Int>

    @Transaction
    @Query(
        """
        SELECT DISTINCT r.* FROM photo_records r
        LEFT JOIN photo_tags t ON t.recordId = r.id
        WHERE :query = ''
           OR LOWER(COALESCE(r.title, '')) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(COALESCE(r.memo, '')) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(COALESCE(r.ocrText, '')) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(COALESCE(t.name, '')) LIKE '%' || LOWER(:query) || '%'
        ORDER BY r.createdAt DESC
        """
    )
    fun searchRecords(query: String): Flow<List<PhotoRecordWithTags>>

    /**
     * 기록을 넣거나, 같은 id 가 있으면 그 행을 갱신합니다.
     *
     * `REPLACE` 로 넣으면 기존 행을 지우고 다시 넣기 때문에 `ON DELETE CASCADE` 로 묶인
     * memory_contexts(다시 볼 기록 표시)가 함께 지워집니다. 그래서 upsert 를 씁니다.
     */
    @Upsert
    suspend fun insertRecord(record: PhotoRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(tags: List<PhotoTagEntity>)

    @Query("DELETE FROM photo_records WHERE id = :recordId")
    suspend fun deleteRecord(recordId: String)

    @Query("DELETE FROM photo_tags WHERE recordId = :recordId")
    suspend fun deleteTagsForRecord(recordId: String)

    @Query("DELETE FROM photo_records WHERE id IN (:recordIds)")
    suspend fun deleteRecords(recordIds: List<String>)

    @Query("DELETE FROM photo_tags WHERE recordId IN (:recordIds)")
    suspend fun deleteTagsForRecords(recordIds: List<String>)

    @Query("UPDATE photo_records SET space = :newSpace, updatedAt = :now WHERE id IN (:recordIds)")
    suspend fun updateRecordsSpace(recordIds: List<String>, newSpace: String?, now: Long = System.currentTimeMillis())

    @Transaction
    @Query(
        """
        SELECT DISTINCT r.* FROM photo_records r
        INNER JOIN photo_tags t ON t.recordId = r.id
        WHERE LOWER(t.name) = LOWER(:tagName)
        ORDER BY r.createdAt DESC
        """
    )
    fun observeRecordsByTag(tagName: String): Flow<List<PhotoRecordWithTags>>

    /**
     * FTS 기반 빠른 검색 - recordIds 목록을 받아 레코드를 조회합니다.
     * 빈 리스트가 전달되면 모든 레코드를 반환합니다.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM photo_records
        WHERE id IN (:recordIds)
        ORDER BY createdAt DESC
        """
    )
    fun observeRecordsByIds(recordIds: List<String>): Flow<List<PhotoRecordWithTags>>
}
