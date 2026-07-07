package com.attendance.app

import android.app.Application
import com.google.firebase.FirebaseApp

/**
 * Custom Application class.
 * Firebase diinisialisasi otomatis oleh Google Services plugin,
 * tapi kita pastikan lewat FirebaseApp.initializeApp() kalau perlu.
 */
class AttendanceApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // Firebase auto-init via google-services.json
        // Kalau perlu manual:
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
    }
}
