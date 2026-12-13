package com.screenrhythm.app

import android.app.Application
import com.screenrhythm.app.work.Notifier
import com.screenrhythm.app.work.ReportScheduler

class ScreenRhythmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        ReportScheduler.schedule(this)
    }
}
