package io.github.bmpapad81.akordio

import android.app.Application
import io.github.bmpapad81.akordio.data.YouTubeRepo

class AkordioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        YouTubeRepo.init()
    }
}
