package com.screenrhythm.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.MobilePolicy
import com.screenrhythm.app.data.NetworkConsentStore
import com.screenrhythm.app.data.SettingsStore

enum class NetKind(val label: String) {
    NONE("离线"),
    WIFI("WiFi"),
    CELLULAR("移动数据"),
    OTHER("网络")
}

enum class NetworkDecision { ALLOWED, BLOCKED, NEEDS_CONSENT }

data class NetworkSnapshot(
    val kind: NetKind,
    val metered: Boolean,
    val decision: NetworkDecision,
    val masterEnabled: Boolean,
    val policy: MobilePolicy
) {
    val label: String
        get() = when {
            !masterEnabled -> "已关闭联网"
            kind == NetKind.NONE -> "离线"
            metered -> "移动数据"
            else -> kind.label
        }
}

/**
 * 联网闸门：
 * - 关闭总开关 → 永不联网；
 * - WiFi / 不计费网络 → 自动允许；
 * - 移动数据 → 按策略：每天询问 / 仅 WiFi / 直接允许。
 * 任何网络请求前都必须先经过 snapshot().decision。
 */
class NetworkPolicy(
    context: Context,
    private val settingsStore: SettingsStore,
    private val consentStore: NetworkConsentStore
) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private var allowOnce = false

    fun snapshot(settings: AppSettings = settingsStore.load()): NetworkSnapshot {
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val kind = when {
            caps == null -> NetKind.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetKind.CELLULAR
            else -> NetKind.OTHER
        }
        val metered = if (kind == NetKind.NONE) false else cm.isActiveNetworkMetered

        val decision = when {
            !settings.networkEnabled -> NetworkDecision.BLOCKED
            kind == NetKind.NONE -> NetworkDecision.BLOCKED
            !metered -> NetworkDecision.ALLOWED
            allowOnce -> NetworkDecision.ALLOWED
            settings.mobilePolicy == MobilePolicy.ALWAYS -> NetworkDecision.ALLOWED
            settings.mobilePolicy == MobilePolicy.WIFI_ONLY -> NetworkDecision.BLOCKED
            consentStore.isAllowedToday() -> NetworkDecision.ALLOWED
            consentStore.isDeniedToday() -> NetworkDecision.BLOCKED
            else -> NetworkDecision.NEEDS_CONSENT
        }

        return NetworkSnapshot(kind, metered, decision, settings.networkEnabled, settings.mobilePolicy)
    }

    fun allowToday() {
        consentStore.allowToday()
        allowOnce = false
    }

    fun denyToday() {
        consentStore.denyToday()
        allowOnce = false
    }

    fun allowOnce() {
        allowOnce = true
    }

    fun consumeOnce() {
        allowOnce = false
    }

    fun resetToday() {
        consentStore.reset()
        allowOnce = false
    }

    fun blockedReason(snapshot: NetworkSnapshot): String = when {
        !snapshot.masterEnabled -> "已在「设置 → 联网与流量」中关闭联网。"
        snapshot.kind == NetKind.NONE -> "当前没有可用网络，请连接 WiFi 或移动数据。"
        snapshot.policy == MobilePolicy.WIFI_ONLY ->
            "当前使用移动数据，而联网策略是「仅 WiFi」。可到设置中改为「每天询问」。"
        consentStore.isDeniedToday() -> "今天已拒绝移动数据联网，明天会再询问；也可在设置中重置。"
        else -> "当前无法联网。"
    }
}
