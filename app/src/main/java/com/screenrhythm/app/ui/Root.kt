package com.screenrhythm.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
fun Root(vm: AppViewModel) {
    val state = vm.state
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var detailDate by rememberSaveable { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    var firstResume by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (firstResume) vm.refresh() else firstResume = true
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val alreadyAsked = prefs.getBoolean("notificationAsked", false)
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!alreadyAsked && !granted) {
                prefs.edit().putBoolean("notificationAsked", true).apply()
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    BackHandler(enabled = showSettings || detailDate != null) {
        if (showSettings) {
            showSettings = false
        } else {
            detailDate = null
        }
    }

    when {
        showSettings -> key("settings") {
            SettingsScreen(
                state = state,
                onBack = { showSettings = false },
                onUpdate = vm::updateSettings,
                onGrantAccess = { openUsageAccess(context) },
                onClearData = vm::clearData,
                onGenerateNow = vm::generateYesterdayNow
            )
        }

        detailDate != null -> key("detail", detailDate) {
            val report = state.dailyReports.firstOrNull { it.stats.date == detailDate }
            if (report != null) {
                ReportDetailScreen(
                    report = report,
                    settings = state.settings,
                    onBack = { detailDate = null },
                    onShare = { shareReport(context, report) }
                )
            } else {
                Box(Modifier.fillMaxSize().padding(24.dp)) {
                    Text("正在读取报告…")
                }
            }
        }

        else -> key("main") {
            Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    val items = listOf(
                        Triple("今日", Icons.Default.Home, 0),
                        Triple("应用", Icons.Default.List, 1),
                        Triple("日报", Icons.Default.DateRange, 2),
                        Triple("周报", Icons.Default.Star, 3)
                    )
                    items.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> key("today") {
                        TodayScreen(
                            state = state,
                            onOpenSettings = { showSettings = true },
                            onOpenReport = { detailDate = it },
                            onOpenApps = { tab = 1 },
                            onGrantAccess = { openUsageAccess(context) },
                            onRefresh = vm::refresh
                        )
                    }

                    1 -> key("apps") {
                        AppsScreen(
                            state = state,
                            onOpenSettings = { showSettings = true },
                            onGrantAccess = { openUsageAccess(context) },
                            onSetCategory = vm::setCategory
                        )
                    }

                    2 -> key("reports") {
                        ReportsScreen(
                            state = state,
                            onOpen = { detailDate = it }
                        )
                    }

                    else -> key("weekly") {
                        WeeklyScreen(state = state)
                    }
                }
            }
        }
        }
    }
}
