package com.markscene.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.data.Backup
import com.markscene.app.data.DiaryDatabase
import com.markscene.app.data.DiaryRepository
import com.markscene.app.data.OldDatabase
import com.markscene.app.data.PhotoReader
import com.markscene.app.data.PhotoStore
import com.markscene.app.data.Settings
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 일기 데이터가 실제 기기에서 새지도 사라지지도 않는지 확인한다. */
@RunWith(AndroidJUnit4::class)
class DiaryDataTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val work = File(context.cacheDir, "test")
    private lateinit var db: DiaryDatabase
    private lateinit var settings: Settings
    private lateinit var repository: DiaryRepository

    @Before
    fun start() {
        clean()
        work.mkdirs()
        settings = Settings(context)
        db = Room.inMemoryDatabaseBuilder(context, DiaryDatabase::class.java).build()
        repository = DiaryRepository(context, db, PhotoStore(context), PhotoReader(), settings)
    }

    @After
    fun end() {
        db.close()
        clean()
    }

    private fun clean() {
        work.deleteRecursively()
        File(context.filesDir, "records").deleteRecursively()
        File(context.filesDir, "audio").deleteRecursively()
        context.deleteDatabase(OldDatabase.NAME)
        context.getSharedPreferences("markscene_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun jpeg(name: String, taken: String? = null, width: Int = 3000, height: Int = 2000): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 110, 170)) }
        val file = File(work, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply {
            taken?.let { setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, it) }
            setLatLong(37.77, 128.94)
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        return file
    }

    private suspend fun pages() = repository.pages(flowOf(LocalDate.of(2026, 12, 28))).first()

    @Test
    fun photos_go_to_the_day_they_were_taken_without_location() = runBlocking {
        val added = repository.add(listOf(Uri.fromFile(jpeg("a.jpg", "2024:08:15 18:30:00")), Uri.fromFile(File(work, "none.jpg"))))
        assertEquals(1, added.failed)
        val photo = pages().first { it.photos.isNotEmpty() }.photos.single()
        assertEquals(LocalDate.of(2024, 8, 15), photo.day)
        assertEquals(2400f / 3600f, photo.aspect, 0.01f)
        val stored = repository.store.photoFile(photo.file)!!
        assertNull(ExifInterface(stored).latLong)
        repository.delete(photo)
        assertFalse(stored.exists())
    }

    /** 2.6.13(DB 10판)이 쓰던 표를 그대로 만든다. */
    private fun oldApp() {
        File(context.filesDir, "records").mkdirs()
        jpeg("x.jpg").copyTo(File(context.filesDir, "records/r1.webp"))
        val file = context.getDatabasePath(OldDatabase.NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.version = 10
            old.execSQL("CREATE TABLE photo_records (id TEXT NOT NULL PRIMARY KEY, imageUri TEXT NOT NULL, audioMemoUri TEXT, title TEXT, memo TEXT, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, analysisStatus TEXT NOT NULL, ocrText TEXT, space TEXT)")
            old.execSQL("CREATE TABLE photo_tags (id TEXT NOT NULL PRIMARY KEY, recordId TEXT NOT NULL, name TEXT NOT NULL, rawName TEXT, source TEXT NOT NULL, confidence REAL, userConfirmed INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
            old.execSQL("CREATE TABLE memory_contexts (id TEXT NOT NULL PRIMARY KEY, recordId TEXT NOT NULL, primaryMemoryType TEXT, mood TEXT, energy INTEGER, contextType TEXT, isWorthRecalling INTEGER NOT NULL, recallReason TEXT, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            old.execSQL("CREATE TABLE chat_messages (id TEXT NOT NULL PRIMARY KEY, recordId TEXT NOT NULL, role TEXT NOT NULL, content TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            val uri = Uri.fromFile(File(context.filesDir, "records/r1.webp"))
            old.execSQL("INSERT INTO photo_records VALUES ('r1', '$uri', NULL, '제목', '메모', 1700000000000, 1, 'LocalComplete', '글자', '거실')")
            old.execSQL("INSERT INTO photo_records VALUES ('r2', 'file:///gone/r2.webp', NULL, '사진 잃은 기록', NULL, 1700000000001, 1, 'None', NULL, NULL)")
            old.execSQL("INSERT INTO photo_tags VALUES ('t1', 'r1', 'cat', NULL, 'LocalImageLabel', 0.9, 0, 1)")
            old.execSQL("INSERT INTO memory_contexts VALUES ('c1', 'r1', 'Idea', NULL, NULL, NULL, 1, NULL, 1, 1)")
            old.execSQL("INSERT INTO chat_messages VALUES ('m1', 'r1', 'user', '뭐지?', 1)")
            old.execSQL("CREATE VIRTUAL TABLE records_fts USING FTS4(recordId TEXT NOT NULL, title TEXT NOT NULL, memo TEXT NOT NULL, ocrText TEXT NOT NULL, tagsText TEXT NOT NULL, tokenize=unicode61)")
            old.execSQL("INSERT INTO records_fts VALUES ('r1', '제목', 'secretword', '글자', 'cat')")
        }
    }

    @Test
    fun old_records_move_once_and_the_old_file_stays() = runBlocking {
        oldApp()
        val before = context.getDatabasePath(OldDatabase.NAME).readBytes()
        assertEquals(2, repository.moveOldRecords())
        assertEquals(0, repository.moveOldRecords())
        assertTrue(before.contentEquals(context.getDatabasePath(OldDatabase.NAME).readBytes()))

        val photos = pages().flatMap { it.photos }.associateBy { it.id }
        assertEquals("제목\n메모\nQ. 뭐지?", photos.getValue("r1").caption)
        assertEquals(setOf("고양이", "아이디어", "다시 보기"), photos.getValue("r1").tags.toSet())
        assertTrue(repository.store.photoFile(photos.getValue("r1").file)!!.isFile)
        // 사진 파일을 잃은 기록도 글은 옮긴다.
        assertEquals("사진 잃은 기록", photos.getValue("r2").caption)
        assertEquals("", photos.getValue("r2").file)
    }

    @Test
    fun a_deleted_record_leaves_the_old_file_too() = runBlocking {
        oldApp()
        repository.moveOldRecords()
        repository.delete(pages().flatMap { it.photos }.first { it.id == "r1" })
        val old = context.getDatabasePath(OldDatabase.NAME)
        assertEquals(listOf("r2"), OldDatabase.read(old).map { it.id })
        val left = old.readBytes().toString(Charsets.UTF_8)
        assertFalse("묻고 답한 글이 남았다", left.contains("뭐지?"))
        assertFalse("찾기 색인에 글이 남았다", left.contains("secretword"))
    }

    @Test
    fun a_new_phone_has_nothing_to_move() = runBlocking { assertEquals(0, repository.moveOldRecords()) }

    @Test
    fun backup_comes_back_whole() = runBlocking {
        val photo = repository.add(listOf(Uri.fromFile(jpeg("a.jpg", "2024:08:15 18:30:00")))).photos.single()
        repository.setCaption(photo.id, "여름")
        repository.addTag(photo.id, "바다")
        repository.setNote(photo.day, "더웠다")
        repository.setCover(photo.day, photo.id)
        val zip = File(work, "backup.zip")
        val backup = Backup(context, repository)
        assertEquals(1, backup.export(Uri.fromFile(zip)))
        ZipFile(zip).use { assertTrue(it.getInputStream(it.getEntry("diary.md")).reader().readText().contains("더웠다")) }
        val before = pages()

        assertEquals("이미 있는 사진은 다시 넣지 않는다", 0, backup.restore(Uri.fromFile(zip)))
        db.clearAllTables()
        File(context.filesDir, "records").deleteRecursively()
        assertEquals(1, backup.restore(Uri.fromFile(zip)))
        assertEquals(before, pages())
        assertTrue(repository.store.photoFile(photo.file)!!.isFile)
    }

    @Test
    fun a_backup_brings_back_a_lost_photo_but_keeps_my_words() = runBlocking {
        val photo = repository.add(listOf(Uri.fromFile(jpeg("a.jpg", "2024:08:15 18:30:00")))).photos.single()
        val zip = File(work, "backup.zip")
        val backup = Backup(context, repository)
        backup.export(Uri.fromFile(zip))

        // 옛 버전의 결함으로 사진 파일을 잃고 글만 남은 상태.
        repository.store.photoFile(photo.file)!!.delete()
        db.dao().setFile(photo.id, "", 1f, 0)
        repository.setCaption(photo.id, "나중에 쓴 글")

        assertEquals(1, backup.restore(Uri.fromFile(zip)))
        val back = pages().flatMap { it.photos }.single()
        assertEquals("나중에 쓴 글", back.caption)
        assertEquals(photo.aspect, back.aspect, 0.001f)
        assertTrue(repository.store.photoFile(back.file)!!.isFile)
        assertEquals("다시 되돌려도 늘지 않는다", 0, backup.restore(Uri.fromFile(zip)))
    }

    @Test
    fun a_wrong_file_is_refused() {
        val file = jpeg("not-a-backup.jpg")
        assertThrows(IOException::class.java) { runBlocking { Backup(context, repository).restore(Uri.fromFile(file)) } }
    }

    @Test
    fun recognition_works_without_the_internet_permission() = runBlocking {
        val granted = context.checkSelfPermission(Manifest.permission.INTERNET)
        assertEquals(PackageManager.PERMISSION_DENIED, granted)
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(90, 160, 230)) }
        // 무엇을 알아보는지가 아니라, 통계 전송 통로를 없앤 채로도 죽지 않는지를 본다.
        repeat(3) { PhotoReader().read(bitmap) }
        Thread.sleep(3_000)
    }
}
