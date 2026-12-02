package com.example

import android.app.Application
import com.example.data.MediaRepository
import com.example.data.local.AppDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.download.DownloadEngine
import com.example.editor.VideoTrimEngine
import com.example.network.VideoStreamExtractor
import com.example.update.AppUpdateChecker

class FacebookDownloaderApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: MediaRepository by lazy { MediaRepository(database.downloadDao()) }
    val preferencesRepository: AppPreferencesRepository by lazy { AppPreferencesRepository(this) }
    val streamExtractor: VideoStreamExtractor by lazy { VideoStreamExtractor(this) }
    val downloadEngine: DownloadEngine by lazy {
        DownloadEngine(
            context = this,
            repository = repository,
            preferencesRepository = preferencesRepository
        )
    }
    val trimEngine: VideoTrimEngine by lazy { VideoTrimEngine(this) }
    val updateChecker: AppUpdateChecker by lazy { AppUpdateChecker() }
}
