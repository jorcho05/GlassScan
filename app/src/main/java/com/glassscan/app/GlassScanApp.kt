package com.glassscan.app

import android.app.Application
import android.util.Log
import org.opencv.android.OpenCVLoader

class GlassScanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val ok = runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
        if (!ok) {
            runCatching { System.loadLibrary("opencv_java4") }
                .onFailure { Log.e("GlassScan", "No se pudo cargar OpenCV", it) }
        }
    }
}
