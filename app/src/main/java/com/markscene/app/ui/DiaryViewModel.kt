package com.markscene.app.ui

import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.markscene.app.MarkSceneApplication
import com.markscene.app.R
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.Photo
import com.markscene.app.widget.DiaryWidget
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 화면 아래에 잠깐 띄울 말. [day] 가 있으면 그날로 넘긴다. */
data class Notice(@StringRes val text: Int, val args: List<Any> = emptyList(), val retry: (() -> Unit)? = null)

class DiaryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MarkSceneApplication
    private val repository = app.repository
    val settings = app.settings

    private val today = MutableStateFlow(LocalDate.now())

    /** 날짜순 지면. 아직 읽는 중이면 null. */
    val pages: StateFlow<List<DayPage>?> =
        repository.pages(today).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _busy = MutableStateFlow(false)
    /** 사진을 넣거나 백업하는 중. */
    val busy: StateFlow<Boolean> = _busy

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked

    private val _notices = Channel<Notice>(Channel.BUFFERED)
    val notices = _notices.receiveAsFlow()

    private val _jumps = Channel<LocalDate>(Channel.CONFLATED)
    /** 이 날의 지면을 펼치라는 부탁. */
    val jumps = _jumps.receiveAsFlow()

    /** 글자를 칠 때마다 저장하므로 순서대로 하나씩 적는다. 화면이 닫혀도 남은 것을 마저 적는다. */
    private val edits = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        app.scope.launch { for (edit in edits) edit() }
        moveOldRecords()
    }

    override fun onCleared() {
        edits.close()
    }

    private fun moveOldRecords() {
        viewModelScope.launch {
            try {
                val moved = repository.moveOldRecords()
                if (moved > 0) tell(R.string.moved_old, moved)
            } catch (e: SQLiteException) {
                oldRecordsFailed()
            } catch (e: IOException) {
                oldRecordsFailed()
            }
        }
    }

    private fun oldRecordsFailed() {
        _notices.trySend(Notice(R.string.moved_old_failed, retry = ::moveOldRecords))
    }

    fun refreshToday() {
        today.value = LocalDate.now()
    }

    fun unlock() { _unlocked.value = true }
    fun relock() { _unlocked.value = false }

    fun open(day: LocalDate) { _jumps.trySend(day) }

    fun tell(@StringRes text: Int, vararg args: Any) { _notices.trySend(Notice(text, args.toList())) }

    /** [temporary] 는 카메라 앱이 찍어 준 임시 파일. 넣은 뒤 지운다. */
    fun add(uris: List<Uri>, temporary: File? = null) {
        if (uris.isEmpty()) return
        app.scope.launch {
            _busy.value = true
            try {
                val added = repository.add(uris)
                val days = added.photos.map { it.day }.distinct()
                when {
                    added.photos.isEmpty() -> tell(R.string.add_failed)
                    added.failed > 0 -> tell(R.string.added_some, added.photos.size, added.failed)
                    days.size > 1 -> tell(R.string.added_days, added.photos.size, days.size)
                }
                days.maxOrNull()?.let(::open)
                temporary?.delete()
                _busy.value = false
                DiaryWidget.refresh(app)
                repository.read(added.photos)
            } finally {
                _busy.value = false
            }
        }
    }

    fun setNote(day: LocalDate, note: String) = edit { repository.setNote(day, note) }

    fun addSharedText(text: String) = edit {
        val day = LocalDate.now()
        repository.appendNote(day, text)
        open(day)
    }

    fun setCaption(photo: Photo, text: String) = edit { repository.setCaption(photo.id, text) }
    fun setPlace(photo: Photo, text: String) = edit { repository.setPlace(photo.id, text) }
    fun removeTag(photo: Photo, tag: String) = edit { repository.removeTag(photo.id, tag) }
    fun addTag(photo: Photo, tag: String) {
        val name = tag.trim().removePrefix("#").take(30)
        if (name.isNotEmpty()) edit { repository.addTag(photo.id, name) }
    }

    fun setCover(photo: Photo) = edit {
        repository.setCover(photo.day, photo.id)
        DiaryWidget.refresh(app)
    }

    fun move(photo: Photo, day: LocalDate) = edit {
        repository.move(photo.id, day)
        open(day)
        DiaryWidget.refresh(app)
    }

    fun delete(photo: Photo) = edit {
        repository.delete(photo)
        DiaryWidget.refresh(app)
    }

    private fun edit(change: suspend () -> Unit) { edits.trySend(change) }

    fun export(target: Uri) = backingUp(R.string.backup_failed) {
        val count = app.backup.export(target)
        settings.setLastBackup(System.currentTimeMillis())
        tell(R.string.backup_done, count)
    }

    fun restore(source: Uri) = backingUp(R.string.restore_failed) {
        tell(R.string.restore_done, app.backup.restore(source))
        DiaryWidget.refresh(app)
    }

    private fun backingUp(@StringRes failure: Int, work: suspend () -> Unit) {
        app.scope.launch {
            _busy.value = true
            try {
                work()
            } catch (e: IOException) {
                tell(failure)
            } catch (e: SecurityException) {
                tell(failure)
            } finally {
                _busy.value = false
            }
        }
    }

    fun setLock(on: Boolean) {
        settings.setLock(on)
        app.scope.launch { DiaryWidget.refresh(app) }
    }

    fun photoFile(photo: Photo): File? = repository.store.photoFile(photo.file)
    fun voiceFile(photo: Photo): File? = photo.voice?.let(repository.store::voiceFile)

    /** 지면을 그림 한 장으로 만든다. 다른 앱에 건넬 파일을 돌려준다. */
    fun sharePage(page: DayPage, dark: Boolean, send: (File) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            try {
                send(PagePrinter(app, repository.store).print(page, dark))
            } catch (e: IOException) {
                tell(R.string.share_failed)
            } finally {
                _busy.value = false
            }
        }
    }
}
