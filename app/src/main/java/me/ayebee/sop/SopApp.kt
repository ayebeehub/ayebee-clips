package me.ayebee.sop

import android.app.Application
import android.util.Log
import me.ayebee.sop.state.BatchManager
import me.ayebee.sop.storage.SettingsStore
import org.opencv.android.OpenCVLoader

class SopApp : Application() {
    lateinit var settingsStore: SettingsStore
        private set

    lateinit var batchManager: BatchManager
        private set

    override fun onCreate() {
        super.onCreate()
        val ok = OpenCVLoader.initLocal()
        if (!ok) {
            Log.e(TAG, "Failed to initialize bundled OpenCV native library")
        }
        settingsStore = SettingsStore(applicationContext.filesDir)
        batchManager = BatchManager(applicationContext, settingsStore)
    }

    companion object {
        private const val TAG = "SopApp"
    }
}
