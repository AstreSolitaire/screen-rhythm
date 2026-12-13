package com.screenrhythm.app.data

import android.content.pm.ApplicationInfo

/** 用包名 + 系统自带分类推断应用类别，允许用户覆盖。 */
object AppClassifier {

    private val exact: Map<String, AppCategory> = mapOf(
        // 社交
        "com.tencent.mm" to AppCategory.SOCIAL,
        "com.tencent.mobileqq" to AppCategory.SOCIAL,
        "com.xingin.xhs" to AppCategory.SOCIAL,
        "com.sina.weibo" to AppCategory.SOCIAL,
        "com.instagram.android" to AppCategory.SOCIAL,
        "com.facebook.katana" to AppCategory.SOCIAL,
        "com.twitter.android" to AppCategory.SOCIAL,
        "com.zhiliaoapp.musically" to AppCategory.SOCIAL,
        "com.snapchat.android" to AppCategory.SOCIAL,
        "com.discord" to AppCategory.SOCIAL,
        "com.reddit.frontpage" to AppCategory.SOCIAL,
        "com.telegram.messenger" to AppCategory.SOCIAL,
        "org.telegram.messenger" to AppCategory.SOCIAL,
        "com.whatsapp" to AppCategory.SOCIAL,
        // 视频
        "com.ss.android.ugc.aweme" to AppCategory.VIDEO,
        "com.ss.android.ugc.aweme.lite" to AppCategory.VIDEO,
        "com.ss.android.ugc.live" to AppCategory.VIDEO,
        "tv.danmaku.bili" to AppCategory.VIDEO,
        "com.tencent.qqlive" to AppCategory.VIDEO,
        "com.qiyi.video" to AppCategory.VIDEO,
        "com.youku.phone" to AppCategory.VIDEO,
        "com.google.android.youtube" to AppCategory.VIDEO,
        "com.netflix.mediaclient" to AppCategory.VIDEO,
        "com.tencent.weishi" to AppCategory.VIDEO,
        "com.hunantv.imgo.activity" to AppCategory.VIDEO,
        // 音频
        "com.netease.cloudmusic" to AppCategory.AUDIO,
        "com.tencent.qqmusic" to AppCategory.AUDIO,
        "com.kugou.android" to AppCategory.AUDIO,
        "com.ximalaya.ting.android" to AppCategory.AUDIO,
        "com.spotify.music" to AppCategory.AUDIO,
        "com.google.android.apps.youtube.music" to AppCategory.AUDIO,
        // 阅读资讯
        "com.zhihu.android" to AppCategory.READING,
        "com.ss.android.article.news" to AppCategory.READING,
        "com.tencent.news" to AppCategory.READING,
        "com.netease.newsreader.activity" to AppCategory.READING,
        "com.qidian.QDReader" to AppCategory.READING,
        "com.duokan.reader" to AppCategory.READING,
        "com.tencent.weread" to AppCategory.READING,
        "com.douban.frodo" to AppCategory.READING,
        // 效率学习
        "com.alibaba.android.rimet" to AppCategory.PRODUCTIVITY,
        "com.tencent.wework" to AppCategory.PRODUCTIVITY,
        "com.microsoft.teams" to AppCategory.PRODUCTIVITY,
        "com.microsoft.office.officehubrow" to AppCategory.PRODUCTIVITY,
        "com.google.android.apps.docs" to AppCategory.PRODUCTIVITY,
        "com.google.android.calendar" to AppCategory.PRODUCTIVITY,
        "com.youdao.note" to AppCategory.PRODUCTIVITY,
        "com.evernote" to AppCategory.PRODUCTIVITY,
        "com.openai.chatgpt" to AppCategory.PRODUCTIVITY,
        "com.deepseek.chat" to AppCategory.PRODUCTIVITY,
        "com.anthropic.claude" to AppCategory.PRODUCTIVITY,
        "com.tencent.docs" to AppCategory.PRODUCTIVITY,
        "com.youdao.dict" to AppCategory.PRODUCTIVITY,
        "cn.wps.moffice_eng" to AppCategory.PRODUCTIVITY,
        // 购物
        "com.taobao.taobao" to AppCategory.SHOPPING,
        "com.tmall.wireless" to AppCategory.SHOPPING,
        "com.jingdong.app.mall" to AppCategory.SHOPPING,
        "com.xunmeng.pinduoduo" to AppCategory.SHOPPING,
        "com.achievo.vipshop" to AppCategory.SHOPPING,
        "com.amazon.mShop.android.shopping" to AppCategory.SHOPPING,
        // 工具
        "com.eg.android.AlipayGphone" to AppCategory.TOOL,
        "com.tencent.mtt" to AppCategory.TOOL,
        "com.android.chrome" to AppCategory.TOOL,
        "com.microsoft.emmx" to AppCategory.TOOL,
        "com.baidu.searchbox" to AppCategory.TOOL,
        "com.google.android.gm" to AppCategory.TOOL,
        "com.google.android.apps.maps" to AppCategory.TOOL,
        "com.autonavi.minimap" to AppCategory.TOOL,
        "com.baidu.BaiduMap" to AppCategory.TOOL,
        "com.android.settings" to AppCategory.TOOL,
        "com.android.camera" to AppCategory.TOOL,
        "com.google.android.dialer" to AppCategory.TOOL
    )

    private val prefix: List<Pair<String, AppCategory>> = listOf(
        "com.tencent.tmgp." to AppCategory.GAME,
        "com.miHoYo." to AppCategory.GAME,
        "com.netease.g" to AppCategory.GAME,
        "com.riotgames." to AppCategory.GAME,
        "com.supercell." to AppCategory.GAME,
        "com.tencent.mobileqq" to AppCategory.SOCIAL,
        "com.tencent.androidqqmail" to AppCategory.PRODUCTIVITY
    )

    fun classify(
        packageName: String,
        appInfo: ApplicationInfo?,
        overrides: Map<String, AppCategory> = emptyMap()
    ): AppCategory {
        overrides[packageName]?.let { return it }
        exact[packageName]?.let { return it }
        prefix.firstOrNull { packageName.startsWith(it.first) }?.let { return it.second }
        return when (appInfo?.category) {
            ApplicationInfo.CATEGORY_GAME -> AppCategory.GAME
            ApplicationInfo.CATEGORY_AUDIO -> AppCategory.AUDIO
            ApplicationInfo.CATEGORY_VIDEO -> AppCategory.VIDEO
            ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
            ApplicationInfo.CATEGORY_NEWS -> AppCategory.READING
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
            ApplicationInfo.CATEGORY_MAPS -> AppCategory.TOOL
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> AppCategory.TOOL
            else -> AppCategory.OTHER
        }
    }

    /** 桌面、系统 UI、包安装器等不应计入屏幕时间。 */
    fun isNoise(packageName: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName == "android" ||
            packageName == "com.android.systemui" ||
            packageName == "com.android.permissioncontroller" ||
            packageName == "com.android.packageinstaller" ||
            packageName == "com.google.android.packageinstaller"
        ) return true
        val lower = packageName.lowercase()
        return lower.contains("launcher") ||
            lower.contains("systemui") ||
            lower.endsWith(".home") ||
            lower.contains(".homepage")
    }
}
