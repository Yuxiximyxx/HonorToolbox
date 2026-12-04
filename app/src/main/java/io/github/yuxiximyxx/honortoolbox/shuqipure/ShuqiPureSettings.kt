package io.github.yuxiximyxx.honortoolbox.shuqipure

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.yuxiximyxx.honortoolbox.RestartScopeAction
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.LocalLpBottomInset
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.MiuixPage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「书旗净化」设置子页（v1.11.20 随 ShuqiPure 合入）：独立版
 * ShuqiPure v1.0.2 设置页的分组与开关逐项移植——去广告 /
 * 跟随系统 / 界面精简 / 底栏页签隐藏，键名、默认值、文案
 * 与独立版一致，功能只出现这一次。
 *
 * 数据改存工具箱侧：开关存工具箱镜像偏好
 * [ShuqiConfig.PREFS_NAME]，hook 侧（书旗进程）经
 * [ShuqiConfigProvider] 直供现读 + 3 秒缓存，改完最迟
 * 3 秒在书旗下个决策点生效，不用强停书旗。独立版
 * ShuqiPure 的配置不迁移（包与偏好都是它自己的），需在
 * 这里重新设置（包括此前在独立版手动开过的「隐藏福利
 * 页签」）。适配书旗版本 12.7.3.271；会员解锁不在本功能
 * 范围内（HookVip 在管），两边互不冲突。
 *
 * v1.11.21：按用途拆成两个子页——「书旗去广告」（应用页
 * 「去广告与净化」组：去广告 6 项＋状态/使用说明）与
 * 「书旗界面精简」（应用页「界面与沉浸」组：跟随系统日夜
 * ＋界面精简＋底栏页签隐藏 11 项）；同一份清单按分区过滤
 * 渲染，键名、默认值、文案逐项不变。
 *
 * v1.11.23：随书旗净化升到独立版 v1.0.7 水平补三处设置——
 * 「书旗去广告」页去广告组加「屏蔽章末推广」；「书旗界面
 * 精简」页界面精简组加「夜间模式可自定义颜色」，并新增
 * 「启动」组（启动页单选，默认书架，放在界面精简组与
 * 底栏页签隐藏组之间，同独立版分组次序）；键与文案与
 * 独立版一致。
 */
private const val SHUQI_PACKAGE = "com.shuqi.controller"
private const val ADAPTED_VERSION = "12.7.3.271"

private data class SwitchItem(
    val key: String,
    val title: String,
    val summary: String,
)

private val AD_ITEMS = listOf(
    SwitchItem(
        ShuqiConfig.KEY_AD_SPLASH_COLD, "冷启开屏广告",
        "冷启动书旗时不再展示开屏广告，直接进首页",
    ),
    SwitchItem(
        ShuqiConfig.KEY_AD_SPLASH_HOT, "热启/解锁开屏广告",
        "从后台切回、解锁后不再弹热启开屏广告",
    ),
    SwitchItem(
        ShuqiConfig.KEY_AD_READER_INSERT, "阅读插页广告",
        "阅读时段间/章内动态插入的广告页替换成正文",
    ),
    SwitchItem(
        ShuqiConfig.KEY_AD_READER_BANNER, "阅读横幅广告",
        "阅读页内的横幅广告不再绑定渲染",
    ),
    SwitchItem(
        ShuqiConfig.KEY_AD_BOOKSHELF_BANNER, "书架横幅广告",
        "书架顶部 header 的广告横幅不再展示",
    ),
    SwitchItem(
        ShuqiConfig.KEY_AD_BOOKSHELF_PROMO, "书架推广横幅",
        "书架顶部的运营推广横幅不再展示",
    ),
    SwitchItem(
        ShuqiConfig.KEY_AD_CHAPTER_END_PROMO, "屏蔽章末推广",
        "每章读完插入的「看这本书的人都在追」短剧推广页不再出现（作者说/评论入口不受影响）",
    ),
)

private val FOLLOW_ITEMS = listOf(
    SwitchItem(
        ShuqiConfig.KEY_FOLLOW_SYSTEM_NIGHT, "跟随系统日夜模式",
        "系统切夜间书旗跟着切夜间、切回日间跟着回（走书旗自带的跟随引擎）",
    ),
)

private val CLEAN_ITEMS = listOf(
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_HIDE_DRAMA_TAB, "隐藏追剧页签",
        "书架页顶部只剩「书架 / 历史」两个页签",
    ),
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_HIDE_GUESS_LIKE, "隐藏猜你喜欢",
        "书架书单下方整块推荐区不再显示，也不留空白",
    ),
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_HIDE_HISTORY_CARD, "隐藏历史入口卡",
        "书架里「去【历史】看更多书籍」入口卡不再显示（数据层摘除，不留占位）",
    ),
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_HIDE_READER_VIP_BAR, "隐藏阅读页会员横条",
        "阅读页底部中间的会员推广文案不再显示，左右时间/进度不受影响",
    ),
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_READER_NAV_BAR, "导航条沉浸（全局）",
        "书旗全部页面与弹层（含段落评论）的导航条保持显示、透明沉浸，正文铺到导航条下方，不留实色带；阅读页另有强化处理",
    ),
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_NIGHT_CUSTOM_COLOR, "夜间模式可自定义颜色",
        "夜间时在阅读设置里换背景/字体颜色，不再被切回日间模式，选的颜色直接在夜间生效",
    ),
    SwitchItem(
        ShuqiConfig.KEY_CLEAN_TAB_BADGES, "隐藏底栏角标/红点",
        "底部 tab 上的「new」标记、数字角标与未读计数不再显示",
    ),
)

private val TAB_HIDE_ITEMS = listOf(
    SwitchItem(
        ShuqiConfig.KEY_HIDE_TAB_BOOKSTORE, "隐藏书城页签",
        "主界面底栏不显示「书城」（书架是主页，不提供隐藏）",
    ),
    SwitchItem(
        ShuqiConfig.KEY_HIDE_TAB_WELFARE, "隐藏福利页签",
        "主界面底栏不显示「福利」",
    ),
    SwitchItem(
        ShuqiConfig.KEY_HIDE_TAB_CATEGORY, "隐藏分类页签",
        "主界面底栏不显示「分类」",
    ),
    SwitchItem(
        ShuqiConfig.KEY_HIDE_TAB_PERSONAL, "隐藏我的页签",
        "主界面底栏不显示「我的」",
    ),
)

private fun installedVersion(context: Context, pkg: String): String? {
    return try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(pkg, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}

/** 书旗子页分区（v1.11.21 按用途拆页）。 */
private enum class ShuqiSection { Ads, Clean }

@Composable
internal fun ShuqiAdsScreen(
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) = ShuqiPureScreen(ShuqiSection.Ads, "书旗去广告", onBack, bottomInset)

@Composable
internal fun ShuqiCleanScreen(
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) = ShuqiPureScreen(ShuqiSection.Clean, "书旗界面精简", onBack, bottomInset)

@Composable
private fun ShuqiPureScreen(
    section: ShuqiSection,
    title: String,
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val bump: () -> Unit = { tick++ }
    val shuqiVersion = remember { installedVersion(context, SHUQI_PACKAGE) }

    CompositionLocalProvider(LocalLpBottomInset provides bottomInset) {
        MiuixPage(
            title = title,
            onBack = onBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf(SHUQI_PACKAGE),
                    label = "书旗小说",
                )
            },
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            if (section == ShuqiSection.Ads) {
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Text(
                        "给书旗小说去广告、精简界面并跟随系统日夜模式。改开关经直供通道同步给书旗进程，最迟 3 秒生效、不用强停书旗。" +
                            "装好本版后请停用独立版 ShuqiPure，避免双重 hook；独立版的开关设置不会迁移过来，需要在本页重设。",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            }

            if (section == ShuqiSection.Ads) {
            item { SmallTitle("去广告") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Column {
                        for (item in AD_ITEMS) PureSwitch(item, bump)
                    }
                }
            }
            }

            if (section == ShuqiSection.Clean) {
            item { SmallTitle("跟随系统") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Column {
                        for (item in FOLLOW_ITEMS) PureSwitch(item, bump)
                    }
                }
            }

            item { SmallTitle("界面精简") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Column {
                        for (item in CLEAN_ITEMS) PureSwitch(item, bump)
                    }
                }
            }

            item { SmallTitle("启动") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    StartupTabRows(bump)
                }
            }

            item { SmallTitle("底栏页签隐藏") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Column {
                        for (item in TAB_HIDE_ITEMS) PureSwitch(item, bump)
                    }
                }
            }
            }

            if (section == ShuqiSection.Ads) {
            item { SmallTitle("状态") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Text(
                        "书旗小说：" + (shuqiVersion?.let {
                            "$it（适配 $ADAPTED_VERSION）"
                        } ?: "未安装") +
                            "\n会员解锁不在本功能范围内（HookVip 在管），两边作用域都勾书旗、互不冲突。",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }

            item { SmallTitle("使用说明") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Text(
                        "1. 在 LSPosed 里给魔方勾选作用域「书旗小说」（本版新增）；\n" +
                            "2. 强停一次书旗，让 hook 进进程（或用本页右上角按钮重启书旗）；\n" +
                            "3. 之后改开关不用再强停，最迟 3 秒在下个决策点生效。\n" +
                            "书旗升级新版后个别 hook 可能漂移失效，看 LSPosed 日志里 [ShuqiPure] 哪条 FAILED 即知，不影响其他功能。",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            }
        }
    }
}

private val STARTUP_TAB_OPTIONS = listOf(
    "tag_bookshelf" to "书架",
    "tag_bookstore" to "书城",
    "tag_welfare" to "福利",
    "tag_category" to "分类",
    "tag_personal" to "我的",
)

/**
 * 「启动页」单选（v1.11.23，随独立版 v1.0.3 落法合入）：
 * 书旗冷启默认落书城（宿主 getDefaultTagName 的缺省值），
 * 这里选进程冷启后主界面首次装配完成时要切到的页签；存
 * 字符串键 [ShuqiConfig.KEY_STARTUP_TAB]，与开关同源经
 * Provider 供出。若所选页签被「底栏页签隐藏」关掉，hook
 * 侧自动回退书架。
 */
@Composable
private fun StartupTabRows(bump: () -> Unit) {
    val context = LocalContext.current
    var selected by remember {
        mutableStateOf(ShuqiConfig.readStartupTab(context))
    }
    Column {
        for ((tag, label) in STARTUP_TAB_OPTIONS) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        selected = tag
                        ShuqiConfig.writeStartupTab(context, tag)
                        bump()
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "启动页：$label",
                    modifier = Modifier.weight(1f),
                )
                if (selected == tag) {
                    Text(
                        "✓ 已选",
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }
        Text(
            "冷启动书旗后落在所选页签（默认书架）；只在进程冷启首次进主界面时生效，热启不抢当前页",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
    }
}

@Composable
private fun PureSwitch(item: SwitchItem, bump: () -> Unit) {
    val context = LocalContext.current
    SuperSwitch(
        title = item.title,
        summary = item.summary,
        checked = ShuqiConfig.readAll(context)[item.key]
            ?: ShuqiConfig.DEFAULTS[item.key] ?: false,
        onCheckedChange = { value ->
            ShuqiConfig.write(context, item.key, value)
            bump()
        },
    )
}
