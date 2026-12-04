package io.github.yuxiximyxx.honortoolbox.palmpurify

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.LocalLpBottomInset
import io.github.yuxiximyxx.honortoolbox.RestartScopeAction
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.MiuixPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「掌盟净化」设置子页（原 PalmPurify 独立 App 的 InfoActivity
 * 设置项逐项搬入，改 Miuix 页）：开关与独立版一一对应，
 * 键名/默认值不变，读写走 [PalmPrefs] 落盘现读通道。
 *
 * 与独立版的差异只有宿主层：主题由工具箱宿主提供、返回落到
 * 工具箱「应用」页、配置通道由 RemotePreferences 换成落盘。
 * 打开子页时先跑一次旧配置迁移（见 [PalmMigration]）。
 *
 * v1.10.0：按小乐定案去掉「底栏显示」整组（底栏精简总闸、
 * 逐项显示开关、隐藏中间加号）——掌盟底栏今后由 LiquidTab
 * 模块统一接管，本模块不再触碰掌盟底栏；其余组（界面/开屏/
 * 首页/弹窗/其他）原样保留，「透明沉浸」是系统导航条沉浸、
 * 不属于应用底栏，保留不动。
 *
 * v1.11.21：按用途重排——「透明沉浸」单项拆出为独立子页
 * [PalmImmersiveScreen]（应用页「界面与沉浸」组入口），本页
 * 只剩净化类四组（开屏/首页/弹窗/其他）；键与落盘不动。
 */
@Composable
internal fun PalmPurifyScreen(
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    var tick by remember { mutableIntStateOf(0) }
    val bump: () -> Unit = { tick++ }

    LaunchedEffect(Unit) {
        val imported = withContext(Dispatchers.IO) { PalmMigration.importIfNeeded() }
        if (imported) bump()
    }

    CompositionLocalProvider(LocalLpBottomInset provides bottomInset) {
        MiuixPage(
            title = "掌盟净化",
            onBack = onBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf("com.tencent.qt.qtl"),
                    label = "掌盟",
                )
            },
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Text(
                        "给掌上英雄联盟去广告与界面精简，只改展示层。开关经落盘通道同步给掌盟进程，下次打开掌盟时生效。",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            item { SmallTitle("开屏") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    PalmSwitch(
                        title = "屏蔽开屏广告",
                        summary = "冷启动时短路开屏广告的展示",
                        key = ModulePrefs.KEY_BLOCK_SPLASH_AD,
                        default = ModulePrefs.DEFAULT_BLOCK_SPLASH_AD,
                        bump = bump,
                    )
                }
            }
            item { SmallTitle("首页") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    PalmSwitch(
                        title = "首页运营模块精简",
                        summary = "藏掉首页的广告/运营模块，战绩、资产、活动入口保留",
                        key = ModulePrefs.KEY_SLIM_HOME_MODULES,
                        default = ModulePrefs.DEFAULT_SLIM_HOME_MODULES,
                        bump = bump,
                    )
                }
            }
            item { SmallTitle("弹窗") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    PalmSwitch(
                        title = "拦截推广/会员弹窗",
                        summary = "不显示推广、开通会员一类的弹窗",
                        key = ModulePrefs.KEY_BLOCK_PROMO_DIALOG,
                        default = ModulePrefs.DEFAULT_BLOCK_PROMO_DIALOG,
                        bump = bump,
                    )
                    PalmSwitch(
                        title = "关闭更新提醒",
                        summary = "不显示版本更新提醒弹窗",
                        key = ModulePrefs.KEY_BLOCK_UPDATE_DIALOG,
                        default = ModulePrefs.DEFAULT_BLOCK_UPDATE_DIALOG,
                        bump = bump,
                    )
                }
            }
            item { SmallTitle("其他") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    PalmSwitch(
                        title = "屏蔽摇一摇跳转",
                        summary = "不注册营销向的摇一摇跳转",
                        key = ModulePrefs.KEY_BLOCK_SHAKE,
                        default = ModulePrefs.DEFAULT_BLOCK_SHAKE,
                        bump = bump,
                    )
                    PalmSwitch(
                        title = "调试日志",
                        summary = "把侦察日志写进 LSPosed 日志，排查问题时打开",
                        key = ModulePrefs.KEY_DEBUG_LOG,
                        default = ModulePrefs.DEFAULT_DEBUG_LOG,
                        bump = bump,
                    )
                }
            }
        }
    }
}

/**
 * 「掌盟沉浸」设置子页（v1.11.21 从掌盟净化页拆出）：只有
 * 「透明沉浸」一项——它是系统导航条沉浸、按用途归应用页
 * 「界面与沉浸」组，与净化页分开入口；键、默认值、落盘
 * 通道与拆分前逐字一致。
 */
@Composable
internal fun PalmImmersiveScreen(
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    var tick by remember { mutableIntStateOf(0) }
    val bump: () -> Unit = { tick++ }

    LaunchedEffect(Unit) {
        val imported = withContext(Dispatchers.IO) { PalmMigration.importIfNeeded() }
        if (imported) bump()
    }

    CompositionLocalProvider(LocalLpBottomInset provides bottomInset) {
        MiuixPage(
            title = "掌盟沉浸",
            onBack = onBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf("com.tencent.qt.qtl"),
                    label = "掌盟",
                )
            },
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Text(
                        "掌盟窗口的系统导航条沉浸。开关经落盘通道同步给掌盟进程，下次打开掌盟时生效。",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            item { SmallTitle("界面") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    PalmSwitch(
                        title = "透明沉浸",
                        summary = "掌盟窗口透明沉浸，页面内容透到系统栏下",
                        key = ModulePrefs.KEY_IMMERSIVE,
                        default = ModulePrefs.DEFAULT_IMMERSIVE,
                        bump = bump,
                    )
                }
            }
        }
    }
}

/** 一个 PalmPurify 开关行：读走 [PalmPrefs] 现读，写即落盘并触发重组刷新。 */
@Composable
private fun PalmSwitch(
    title: String,
    summary: String,
    key: String,
    default: Boolean,
    enabled: Boolean = true,
    bump: () -> Unit,
) {
    SuperSwitch(
        title = title,
        summary = summary,
        checked = PalmPrefs.bool(key, default),
        enabled = enabled,
        onCheckedChange = { value ->
            PalmPrefs.putBool(key, value)
            bump()
        },
    )
}
