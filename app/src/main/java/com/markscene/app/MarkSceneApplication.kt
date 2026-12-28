package com.markscene.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.markscene.app.data.Backup
import com.markscene.app.data.DiaryDatabase
import com.markscene.app.data.DiaryRepository
import com.markscene.app.data.PhotoReader
import com.markscene.app.data.PhotoStore
import com.markscene.app.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 앱 전체가 함께 쓰는 것들을 만든다. */
class MarkSceneApplication : Application(), ImageLoaderFactory {
    /** 화면이 닫혀도 끝까지 해야 하는 저장에 쓴다. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings by lazy { Settings(this) }
    val repository by lazy {
        DiaryRepository(this, DiaryDatabase.open(this), PhotoStore(this), PhotoReader(), settings)
    }
    val backup by lazy { Backup(this, repository) }

    override fun newImageLoader() = ImageLoader.Builder(this).crossfade(160).build()
}
