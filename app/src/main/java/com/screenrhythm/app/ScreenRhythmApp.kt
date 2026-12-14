package com.screenrhythm.app

import android.app.Application
import com.focuslock.app.data.Prefs as FocusPrefs
import com.focuslock.app.data.StatsStore as FocusStatsStore
import com.focuslock.app.logic.LockController as FocusLockController
import com.focuslock.app.util.Notifications as FocusNotifications
import com.screenrhythm.app.data.AiUsageStore
import com.screenrhythm.app.work.Notifier
import com.screenrhythm.app.work.ReportScheduler

class ScreenRhythmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        ReportScheduler.schedule(this)
        AiUsageStore.init(this)

        // 专注锁机模块：闹钟/开机广播/无障碍服务都可能冷启动进程，
        // 所以每次进程启动都要先恢复它的存储与锁机状态。
        FocusPrefs.init(this)
        FocusStatsStore.init(this)
        FocusNotifications.ensureChannels(this)
        FocusLockController.restoreIfNeeded(this)
        FocusLockController.evaluate(this, "screen-rhythm-start")
    }
}
