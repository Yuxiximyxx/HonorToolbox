package io.github.yuxiximyxx.honortoolbox

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.better.heybox.App
import com.superboyyy.mosinputglass.Config
import io.github.yuxiximyxx.honortoolbox.libraryplus.ConfigStore as LpConfigStore
import io.github.yuxiximyxx.honortoolbox.libraryplus.HonorSearchScreen
import io.github.yuxiximyxx.honortoolbox.libraryplus.LibraryPlusScreen
import io.github.yuxiximyxx.honortoolbox.betterheybox.HeyboxSettingsStore
import io.github.yuxiximyxx.honortoolbox.betterheybox.HeyboxAdsScreen
import io.github.yuxiximyxx.honortoolbox.betterheybox.HeyboxBrowseScreen
import io.github.yuxiximyxx.honortoolbox.betterheybox.HeyboxCleanScreen
import io.github.yuxiximyxx.honortoolbox.betterheybox.HeyboxMediaScreen
import io.github.yuxiximyxx.honortoolbox.shuqipure.ShuqiAdsScreen
import io.github.yuxiximyxx.honortoolbox.shuqipure.ShuqiCleanScreen
import io.github.yuxiximyxx.honortoolbox.shuqipure.ShuqiConfig
import io.github.yuxiximyxx.honortoolbox.inlinefill.InlineFillScreen
import io.github.yuxiximyxx.honortoolbox.inlinefill.InlineFillStore
import io.github.yuxiximyxx.honortoolbox.wetypeglass.WetypeGlassScreen
import io.github.yuxiximyxx.honortoolbox.wetypeglass.WgSettingsStore
import io.github.yuxiximyxx.honortoolbox.lockpanel.Cfg
import io.github.yuxiximyxx.honortoolbox.palmpurify.ModulePrefs
import io.github.yuxiximyxx.honortoolbox.palmpurify.PalmImmersiveScreen
import io.github.yuxiximyxx.honortoolbox.palmpurify.PalmPrefs
import io.github.yuxiximyxx.honortoolbox.palmpurify.PalmPurifyScreen
import io.github.yuxiximyxx.honortoolbox.magicpods.EarphoneDetailActivity
import io.github.yuxiximyxx.honortoolbox.magicxm4.EarphoneDetailActivity as Xm4EarphoneDetailActivity
import io.github.yuxiximyxx.honortoolbox.navwake.NavWakeScreen
import io.github.yuxiximyxx.honortoolbox.navwake.NavWakeStore
import io.github.yuxiximyxx.honortoolbox.navwake.config.NavConfig
import io.github.yuxiximyxx.honortoolbox.nighticon.Keys
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconConfig
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconController
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconScreen
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconStore
import io.github.yuxiximyxx.honortoolbox.quickgesture.ConfigWriter
import io.github.yuxiximyxx.honortoolbox.quickgesture.ConfigStore
import io.github.yuxiximyxx.honortoolbox.quickgesture.GestureConfig
import io.github.yuxiximyxx.honortoolbox.quickgesture.GestureTarget
import io.github.yuxiximyxx.honortoolbox.lockpanel.LockPanelScreen
import io.github.yuxiximyxx.honortoolbox.quickgesture.QuickGestureScreen
import io.github.yuxiximyxx.honortoolbox.shadeclock.ShadeSettingsScreen
import io.github.yuxiximyxx.honortoolbox.shadeclock.ThemeStore
import io.github.yuxiximyxx.honortoolbox.shadeclock.makePrefsReadable
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperDialog
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.All
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * 魔方单一宿主。v1.2.0 按小乐拍板的信息架构重排：
 * 底栏四栏「首页 / 系统 / 应用 / 设置」。
 *
 * - 首页：纯状态总览（已启用功能数、机型、系统、版本，全部
 *   是真能读到的数据）+「重启作用域」三行直接列在页内点行
 *   （v1.7.3 按目标去重：原「重启长按导航条唤醒」与「重启
 *   系统界面」是同一个动作、独立行已删并入其副文案）
 *   执行——v1.0.1 起放在右上角按钮/底部弹窗里的重启集合
 *   本版起只剩首页这一处入口，全应用再无第二个。
 * - 系统：现有全部荣耀功能只在这里出现一次，按组排（手势
 *   与唤醒 / 通知中心 / 桌面含资源库占位 / 耳机占位），每
 *   个功能带总开关、点行进各自完整设置子页（子页内容与
 *   v1.1.0 逐项一致）；首页不再重复列功能。
 * - 应用：占位页，留给以后合入的非荣耀系统应用模块。
 * - 设置：软件主题（跟随系统/浅色/深色）、悬浮底栏开关、
 *   玻璃质感开关（只影响设置应用自身呈现，落盘在应用私有
 *   偏好 [AppSettings]，不碰任何功能配置通道）+ 关于入口。
 *
 * 底栏：悬浮开时是压在滚动内容之上的胶囊，内容可从栏下
 * 滚过；玻璃开时栏体是 Kyant backdrop 真采样液态玻璃。
 * v1.2.3 按泥坛现行实现逐参数对齐（详见 FloatingGlassBar
 * 注释）：LIQUID 档整表（叠纱 α0.32、饱和 1.5、模糊
 * 8dp、透镜 24/24 带色散、高光 0.85）+ aligned surround
 * 对齐边缘；几何改泥坛公式（72dp 槽宽 + 6dp 内边距、
 * 封顶 380dp、栏底间隙 10dp）。v1.2.2 的磨砂档在真机
 * 上被批「折射、通透、模糊、色散一个都没有」：磨砂档本
 * 就是三档里最弱的（叠纱 α0.55、透镜仅 20/6、无色散），
 * 且当时窗口未沉浸、栏正下方恰是各页留白的纯色区，均匀
 * 场采样后仍是均匀色——本版连窗口沉浸一起改（见
 * onCreate），内容真铺到栏下，录制节点内再按泥坛
 * recordedPageBackground 定式先铺一层页面背景，保证采
 * 样纹理处处不透明（泥坛 v1.7.8 踩过：纹理缺背景层、
 * 透明像素被采样压黑，栏会变成熏黑胶囊）。玻璃关时同
 * 一胶囊变实色，悬浮关时改用库的贴底 NavigationBar。
 *
 * 激活判定（v1.2.3）：首页大卡改双信号取或——自检标记
 * （需 LSPosed 勾自身作用域）或激活状态文件（任一宿主
 * 进程的 hook 加载时写，见 ActivationStatus）；文件版
 * 本落后于本版时是「旧版 hook 还在跑」的中间态，不再
 * 误报未激活。
 *
 * 页面底色口径（v1.2.1）：各页 Scaffold 底色统一用
 * colorScheme.surface（浅色 #F7F7F7、夜间纯黑），卡片用
 * surfaceContainer（浅色白、夜间 #242424）——miuix 浅色
 * 方案的 background 与 surfaceContainer 同为纯白，早先各
 * 页显式写 background 时白卡压白底、卡片完全看不见，这
 * 是 v1.2.0 首页「没有卡片」的根因。
 *
 * 配置绑定（原各设置页 onCreate 的事，v1.1.0 起统一在宿主
 * onCreate 做，与逐页打开等价，本版保持）：长按唤醒
 * NavConfig.bind + onChanged 落盘回调；通知中心主题
 * makePrefsReadable；图标日夜切换 NightIconController
 * 初始化（选文件结果由 onActivityResult 转交）；快服务无
 * onCreate 绑定、维持原样。LSPosed 入口不变：MODULE_
 * SETTINGS 与桌面 LAUNCHER 仍都指向本 Activity。
 */
class MainActivity : ComponentActivity() {

    private val nightIconController by lazy { NightIconController(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全应用沉浸（v1.2.3，泥坛 MainActivity 同款断言）：
        // 状态栏与系统导航条全透明、内容铺到屏幕物理底边，
        // 悬浮底栏浮在内容之上采样真内容，不再有实色黑带。
        // 顶部避让由各页 TopAppBar 自身承担（miuix 的
        // TopAppBar 内部自带 systemBars 顶部 windowInsets
        // Padding，不会顶进状态栏）；各页 Scaffold 的
        // contentWindowInsets 一律清零（v1.7.3）——其默认
        // 含 systemBars 时 innerPadding 会把整个内容视口
        // 抬到导航条上方，屏幕底部留一条只有 containerColor
        // 的死带、内容永远滚不到物理底边，正是此前连着三轮
        // 「一级页没沉浸」的那条（窗口层透明与根部铺色都
        // 治不到它）。列表内部的 bottomInset 滚动留白与此
        // 无关、保留不动。
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = 0x00000000
            window.navigationBarColor = 0x00000000
        }
        // 对比度强制必须关（v1.6.3 补）：导航条颜色设了透明
        // 还不够——强制开着时系统会按「对比度不足」在手势条
        // 区域压一条不透明黑带，首页与全部子页底部中招的
        // 就是它（掌盟沉浸控制器对宿主窗口同款关法）。
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
        // 配置绑定（见类注释）：长按唤醒绑定 + 通知中心偏好可读
        NavConfig.bind(getSharedPreferences(NavConfig.PREFS_NAME, MODE_PRIVATE))
        NavConfig.onChanged = { NavWakeStore.syncFromPrefs(this) }
        makePrefsReadable(this)
        // 图标日夜切换控制器初始化（lazy 首次访问即完成原 onCreate 的状态推算）
        nightIconController
        setContent {
            // 设置应用自身的三项通用偏好（软件主题/悬浮底栏/
            // 玻璃质感）：状态在宿主持有，改动即落盘、即生效。
            var themeMode by remember { mutableStateOf(AppSettings.themeMode(this@MainActivity)) }
            var floatingBar by remember { mutableStateOf(AppSettings.floatingBar(this@MainActivity)) }
            var glassBar by remember { mutableStateOf(AppSettings.glassBar(this@MainActivity)) }

            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                AppThemeMode.Light -> false
                AppThemeMode.Dark -> true
                AppThemeMode.System -> systemDark
            }
            val view = LocalView.current
            SideEffect {
                runCatching {
                    val act = view.context as? Activity
                    val w = act?.window ?: return@runCatching
                    val ctl = WindowCompat.getInsetsController(w, view)
                    ctl.isAppearanceLightStatusBars = !dark
                    ctl.isAppearanceLightNavigationBars = !dark
                    // 沉浸收敛（v1.6.6）：窗口背景按当前生效深浅
                    // 对齐页面 surface——上方 controller 用的就是
                    // miuix 0.8.8 默认方案（ThemeController 未传
                    // 自定义色板），其 surface 经库源码核实为浅色
                    // #F7F7F7、深色纯黑，与主题 XML 的静态底色
                    // （values / values-night 的 windowBackground）
                    // 同值；这里再按运行时 dark 设一遍，覆盖
                    // 「软件内强制深浅与系统不一致」时 XML 底色
                    // 对不上的情况，内容没画到的手势条区域不再
                    // 露出异色窗口底。
                    val surfaceArgb = (if (dark) Color.Black else Color(0xFFF7F7F7)).toArgb()
                    w.setBackgroundDrawable(ColorDrawable(surfaceArgb))
                }
            }
            val controller = remember(dark) {
                ThemeController(if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light)
            }
            MiuixTheme(controller = controller) {
                // miuix 弹层组件（通知中心页内部仍在用）内部的
                // NavigationBackHandler 需要宿主提供
                // NavigationEventDispatcherOwner：activity 1.12.4
                // 起 ComponentActivity 本身即实现该接口，这里再
                // 在组合根部显式提供一份作双保险（v1.1.0 起）。
                CompositionLocalProvider(
                    LocalNavigationEventDispatcherOwner provides this@MainActivity,
                ) {
                    ToolboxHost(
                        nightIconController = nightIconController,
                        themeMode = themeMode,
                        onThemeModeChange = {
                            themeMode = it
                            AppSettings.saveThemeMode(this@MainActivity, it)
                        },
                        floatingBar = floatingBar,
                        onFloatingBarChange = {
                            floatingBar = it
                            AppSettings.saveFloatingBar(this@MainActivity, it)
                        },
                        glassBar = glassBar,
                        onGlassBarChange = {
                            glassBar = it
                            AppSettings.saveGlassBar(this@MainActivity, it)
                        },
                    )
                }
            }
        }
    }

    @Deprecated("图标日夜切换选主题文件沿用 startActivityForResult，转交控制器处理")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        nightIconController.onActivityResult(requestCode, resultCode, data)
    }
}

/** 底栏四栏（v1.2.0）。 */
private enum class ToolboxTab { Home, System, Apps, Settings }

/** 「系统」页内部页：分组总览 / 各功能的完整设置子页。 */
private enum class SystemPage { Root, QuickGesture, NavWake, Shade, LockPanel, NightIcon, LibraryPlus, HonorSearch }

/**
 * 「应用」页内部页（v1.11.21 按用途重排后）：总览 / 掌盟净化 /
 * 掌盟沉浸 / 小黑盒四子页（去广告与过滤、界面精简、浏览增强、
 * 媒体与自动化）/ 书旗两子页（去广告、界面精简）/ 输入法玻璃 /
 * 内联填充。
 */
private enum class AppsPage {
    Root, PalmPurify, PalmImmersive,
    HeyboxAds, HeyboxClean, HeyboxBrowse, HeyboxMedia,
    ShuqiAds, ShuqiClean,
    WetypeGlass, InlineFill,
}

/** 首页内部页：总览 / 按功能分组的重启作用域页（v1.6.2）。 */
private enum class HomePage { Root, ScopeRestart }

/** 首页大卡的激活三态（v1.2.3）：已激活 / 旧版 hook 还在跑 / 未激活。 */
private enum class ActivationUiState { Active, ActiveOld, Inactive }

@Composable
private fun ToolboxHost(
    nightIconController: NightIconController,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    floatingBar: Boolean,
    onFloatingBarChange: (Boolean) -> Unit,
    glassBar: Boolean,
    onGlassBarChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 首页状态大卡的真值：激活状态走双信号（自检标记或
    // 激活状态文件，见下方 activationFile），作用域个数
    // 读模块声明的作用域数组。
    // 标记在 ON_RESUME 时随 refresh 一并重读：用户刚在
    // LSPosed 里启用完切回来（进程已被注入）能立刻翻状态。
    var moduleActive by remember { mutableStateOf(ModuleActivation.isActive()) }
    // 激活状态文件（任一宿主进程的 hook 加载时写，见
    // ActivationStatus）：与自检标记双信号取或。标记要
    // LSPosed 勾魔方自身作用域才命中，用户只勾「推荐
    // 应用」时命不中——文件信号兜底；文件 versionCode
    // 落后于本版说明宿主里跑的还是旧版 hook（中间态）。
    var activationFile by remember { mutableStateOf<ActivationStatus.FileInfo?>(null) }
    val activationState = when {
        moduleActive -> ActivationUiState.Active
        activationFile == null -> ActivationUiState.Inactive
        activationFile!!.versionCode >= BuildConfig.VERSION_CODE -> ActivationUiState.Active
        else -> ActivationUiState.ActiveOld
    }
    // 作用域宿主数（v1.11.25 口径修正）：声明数组去重后
    // 去掉魔方自身——自身包名只是激活自检标记、不是任何
    // 功能的 hook 宿主，不算「宿主」。数组 24 项 = 23 个
    // 不同宿主包 + 自身 1 项，故此处显示 23。
    val scopeCount = remember {
        context.resources.getStringArray(R.array.xposedscope)
            .distinct()
            .count { it != context.packageName }
    }
    var tab by remember { mutableStateOf(ToolboxTab.Home) }
    var systemPage by remember { mutableStateOf(SystemPage.Root) }
    var appsPage by remember { mutableStateOf(AppsPage.Root) }
    var homePage by remember { mutableStateOf(HomePage.Root) }
    var showAbout by remember { mutableStateOf(false) }

    // ── 各功能总开关快照（首页计数与系统页开关共用一份）──
    var state by remember { mutableStateOf(HomeState()) }
    var syncHint by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        moduleActive = ModuleActivation.isActive()
        scope.launch {
            state = withContext(Dispatchers.IO) { loadHomeState(context) }
            activationFile = withContext(Dispatchers.IO) {
                // 先占位建文件（已有则不动），保证宿主进程之后
                // 覆盖写的是设置应用自有文件、读得回来
                ActivationStatus.ensurePlaceholder(context)
                ActivationStatus.read(context)
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun setShadeclock(enabled: Boolean) {
        state = state.copy(shadeclockEnabled = enabled)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                ToolboxStore.writeFeatureEnabled(context, FeatureGate.SHADE_CLOCK, enabled)
            }
            syncHint = if (ok) null else "配置同步失败，请再操作一次"
            if (!ok) refresh()
        }
    }

    fun setNavwake(enabled: Boolean) {
        state = state.copy(navwakeEnabled = enabled)
        scope.launch {
            val ok = withContext(Dispatchers.IO) { NavWakeStore.setEnabled(context, enabled) }
            syncHint = if (ok) null else "配置同步失败，请再操作一次"
            if (!ok) refresh()
        }
    }

    fun setQuickgesture(enabled: Boolean) {
        state = state.copy(quickgestureEnabled = enabled)
        scope.launch {
            val ok = withContext(Dispatchers.IO) { writeQuickgestureEnabled(context, enabled) }
            syncHint = if (ok) null else "配置同步失败，请再操作一次"
            if (!ok) refresh()
        }
    }

    fun setNighticon(enabled: Boolean) {
        state = state.copy(nighticonEnabled = enabled)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val mirror = context.getSharedPreferences("nighticon_settings", Context.MODE_PRIVATE)
                mirror.edit().putBoolean("enabled", enabled).apply()
                val cur = NightIconStore.readState(context) ?: NightIconConfig.State()
                NightIconStore.writeConfig(context, cur.copy(enabled = enabled))
            }
            syncHint = if (ok) null else "配置同步失败，请再操作一次"
            if (!ok) refresh()
        }
    }

    fun setDeviceCenterBack(enabled: Boolean) {
        state = state.copy(deviceCenterBackEnabled = enabled)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                // 与通知中心主题设置页同源：键 device_center_back
                // 落 shadeclock 的 settings 偏好，再重写 stamp
                //（第 13 行）下发，落盘语义与子页里改完全一致。
                val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                prefs.edit().putBoolean(ThemeStore.KEY_DEVICE_CENTER_BACK, enabled).apply()
                ThemeStore.writeStamp(context, prefs)
            }
            syncHint = if (ok) null else "配置同步失败，请再操作一次"
            if (!ok) refresh()
        }
    }

    fun selectTab(next: ToolboxTab) {
        // 已在系统页子页时再点「系统」栏：回系统页总览
        if (next == ToolboxTab.System && tab == ToolboxTab.System) {
            systemPage = SystemPage.Root
        }
        // 已在应用页子页时再点「应用」栏：回应用页总览
        if (next == ToolboxTab.Apps && tab == ToolboxTab.Apps) {
            appsPage = AppsPage.Root
        }
        tab = next
    }

    // 关于：从「设置」页进入的栏外页（自带顶栏与返回），内容不变。
    if (showAbout) {
        BackHandler { showAbout = false }
        AboutScreen(onBack = { showAbout = false })
        return
    }

    // 系统页子页的返回：各子页自己的返回处理优先（快服务页内
    // 二级页、通知中心页内二级页都有自己的 BackHandler，注册
    // 更晚者先响应）；落到这里时回系统页总览。
    BackHandler(enabled = tab == ToolboxTab.Home && homePage != HomePage.Root) {
        homePage = HomePage.Root
    }
    BackHandler(enabled = tab == ToolboxTab.System && systemPage != SystemPage.Root) {
        systemPage = SystemPage.Root
    }
    BackHandler(enabled = tab == ToolboxTab.Apps && appsPage != AppsPage.Root) {
        appsPage = AppsPage.Root
    }

    // 悬浮栏下的滚动留白（泥坛 tabDockContentBottomPadding
    // 定版）：栏高 + 栏底间隙 + 呼吸 16dp + 本机导航条
    // inset。窗口已沉浸、页面背景本身铺到物理底边，这段
    // 留白只是滚动余量——保证最后一项能滚出栏的遮挡，
    // 不是实色底带。
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = if (floatingBar) {
        DOCK_HEIGHT + DOCK_BOTTOM_GAP + 16.dp + navBottomPadding
    } else {
        0.dp
    }

    @Composable
    fun TabContent() {
        when (tab) {
            ToolboxTab.Home -> when (homePage) {
                HomePage.Root -> HomeScreen(
                    state = state,
                    syncHint = syncHint,
                    activationState = activationState,
                    activationFileVersion = activationFile?.versionCode,
                    scopeCount = scopeCount,
                    bottomInset = bottomInset,
                    onOpenLsposed = { openLsposedManager(context) },
                    onRestartSystemUi = { restartSystemUi(context, scope) },
                    onRestartLauncher = { restartLauncher(context, scope) },
                    onForceStopServiceCenter = { forceStopServiceCenter(context, scope) },
                    onOpenScopeRestart = { homePage = HomePage.ScopeRestart },
                )
                HomePage.ScopeRestart -> ScopeRestartScreen(
                    onBack = { homePage = HomePage.Root },
                    bottomInset = bottomInset,
                )
            }
            ToolboxTab.System -> when (systemPage) {
                SystemPage.Root -> SystemScreen(
                    state = state,
                    syncHint = syncHint,
                    bottomInset = bottomInset,
                    onToggleQuickGesture = { setQuickgesture(it) },
                    onToggleNavWake = { setNavwake(it) },
                    onToggleShade = { setShadeclock(it) },
                    onToggleNightIcon = { setNighticon(it) },
                    onToggleDeviceCenterBack = { setDeviceCenterBack(it) },
                    onOpenQuickGesture = { systemPage = SystemPage.QuickGesture },
                    onOpenNavWake = { systemPage = SystemPage.NavWake },
                    onOpenShade = { systemPage = SystemPage.Shade },
                    onOpenLockPanel = { systemPage = SystemPage.LockPanel },
                    onOpenNightIcon = { systemPage = SystemPage.NightIcon },
                    onOpenLibraryPlus = { systemPage = SystemPage.LibraryPlus },
                    onOpenHonorSearch = { systemPage = SystemPage.HonorSearch },
                    onOpenEarphone = {
                        context.startActivity(
                            Intent(context, EarphoneDetailActivity::class.java),
                        )
                    },
                    onOpenXm4 = {
                        context.startActivity(
                            Intent(context, Xm4EarphoneDetailActivity::class.java),
                        )
                    },
                )
                SystemPage.QuickGesture -> QuickGestureScreen(
                    onExit = { systemPage = SystemPage.Root },
                    bottomInset = bottomInset,
                )
                SystemPage.NavWake -> NavWakeScreen(
                    onBack = { systemPage = SystemPage.Root },
                    bottomInset = bottomInset,
                )
                SystemPage.Shade -> ShadeSettingsScreen(
                    onExit = { systemPage = SystemPage.Root },
                    bottomInset = bottomInset,
                )
                SystemPage.LockPanel -> LockPanelScreen(
                    onBack = { systemPage = SystemPage.Root },
                    bottomInset = bottomInset,
                )
                SystemPage.LibraryPlus -> LibraryPlusScreen(
                    onBack = { systemPage = SystemPage.Root },
                    bottomInset = bottomInset,
                )
                SystemPage.HonorSearch -> HonorSearchScreen(
                    onBack = { systemPage = SystemPage.Root },
                    bottomInset = bottomInset,
                )
                SystemPage.NightIcon -> NightIconScreen(
                    state = nightIconController.uiState,
                    onBack = { systemPage = SystemPage.Root },
                    onEnabledChange = { nightIconController.onEnabledChange(it) },
                    onPickLight = { nightIconController.pick(Keys.Slot.LIGHT) },
                    onPickDark = { nightIconController.pick(Keys.Slot.DARK) },
                    onApply = { nightIconController.applyNow() },
                    bottomInset = bottomInset,
                )
            }
            ToolboxTab.Apps -> when (appsPage) {
                AppsPage.Root -> AppsScreen(
                    bottomInset = bottomInset,
                    onOpenPalmPurify = { appsPage = AppsPage.PalmPurify },
                    onOpenPalmImmersive = { appsPage = AppsPage.PalmImmersive },
                    onOpenHeyboxAds = { appsPage = AppsPage.HeyboxAds },
                    onOpenHeyboxClean = { appsPage = AppsPage.HeyboxClean },
                    onOpenHeyboxBrowse = { appsPage = AppsPage.HeyboxBrowse },
                    onOpenHeyboxMedia = { appsPage = AppsPage.HeyboxMedia },
                    onOpenShuqiAds = { appsPage = AppsPage.ShuqiAds },
                    onOpenShuqiClean = { appsPage = AppsPage.ShuqiClean },
                    onOpenWetypeGlass = { appsPage = AppsPage.WetypeGlass },
                    onOpenInlineFill = { appsPage = AppsPage.InlineFill },
                )
                AppsPage.PalmPurify -> PalmPurifyScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.PalmImmersive -> PalmImmersiveScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.HeyboxAds -> HeyboxAdsScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.HeyboxClean -> HeyboxCleanScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.HeyboxBrowse -> HeyboxBrowseScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.HeyboxMedia -> HeyboxMediaScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.ShuqiAds -> ShuqiAdsScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.ShuqiClean -> ShuqiCleanScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.WetypeGlass -> WetypeGlassScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
                AppsPage.InlineFill -> InlineFillScreen(
                    onBack = { appsPage = AppsPage.Root },
                    bottomInset = bottomInset,
                )
            }
            ToolboxTab.Settings -> SettingsScreen(
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                floatingBar = floatingBar,
                onFloatingBarChange = onFloatingBarChange,
                glassBar = glassBar,
                onGlassBarChange = onGlassBarChange,
                onOpenAbout = { showAbout = true },
                bottomInset = bottomInset,
            )
        }
    }

    // v1.6.5：一级页面导航条沉浸补根——四栏页此前没有
    // 一层画到屏幕物理底边：采样层与各页内容都止于内容
    // 区，手势条区域露出的是与页面异色的窗口底（夜间
    // #121212 对页面纯黑 surface，见 v1.6.6 的主题与窗口
    // 背景对齐；二级详情页没这问题，是其根部把 surface
    // 画满了整个窗口）。这里与详情页
    // 同款：宿主最外层先铺一层 fillMaxSize 的主题 surface
    // 画满整个窗口（含导航条区域），再叠内容与悬浮 Dock；
    // 铺色层在采样层之下，采样层与 Dock 的位置/尺寸/手势
    // 逻辑一律不动。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
    if (floatingBar) {
        // 玻璃采样：内容整层经 Kyant 的 layerBackdrop 录制成
        // 采样源，悬浮栏（内容 Box 的兄弟节点、不在录制子树
        // 内，不会自采样）在自己的绘制里消费它做液态玻璃。
        // 玻璃关时不录制、栏体走实色。
        val backdrop = rememberLayerBackdrop()
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassBar) Modifier.layerBackdrop(backdrop) else Modifier)
                    // 录制节点内先铺一层页面背景（泥坛
                    // recordedPageBackground 定式）：Kyant 只
                    // 录本节点画出的东西，纹理没画到的区域是
                    // 透明的、采样时会被压成近黑——背景先进
                    // 纹理，采样到的处处是完整页面。屏幕上无
                    // 变化，各页 Scaffold 本来就画这个颜色。
                    .background(MiuixTheme.colorScheme.surface),
            ) {
                TabContent()
            }
            FloatingGlassBar(
                backdrop = backdrop,
                glass = glassBar,
                tab = tab,
                onSelect = { selectTab(it) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                TabContent()
            }
            NavigationBar(mode = NavigationBarDisplayMode.IconAndText) {
                NavigationBarItem(
                    selected = tab == ToolboxTab.Home,
                    onClick = { selectTab(ToolboxTab.Home) },
                    icon = MiuixIcons.All,
                    label = "首页",
                )
                NavigationBarItem(
                    selected = tab == ToolboxTab.System,
                    onClick = { selectTab(ToolboxTab.System) },
                    icon = MiuixIcons.Tune,
                    label = "系统",
                )
                NavigationBarItem(
                    selected = tab == ToolboxTab.Apps,
                    onClick = { selectTab(ToolboxTab.Apps) },
                    icon = MiuixIcons.GridView,
                    label = "应用",
                )
                NavigationBarItem(
                    selected = tab == ToolboxTab.Settings,
                    onClick = { selectTab(ToolboxTab.Settings) },
                    icon = MiuixIcons.Settings,
                    label = "设置",
                )
            }
        }
    }
    }
}

/** 悬浮 Dock 每栏的槽宽（泥坛 MainTabDock 定版：72dp）。 */
private val DOCK_SLOT_WIDTH = 72.dp

/** 悬浮 Dock 内边距：槽行与胶囊边缘之间（泥坛定版 6dp）。 */
private val DOCK_INNER_PADDING = 6.dp

/** 悬浮 Dock 高度（泥坛定版 68dp）。 */
private val DOCK_HEIGHT = 68.dp

/** 悬浮 Dock 宽度的绝对上限（泥坛定版 380dp）。 */
private val DOCK_MAX_WIDTH = 380.dp

/** Dock 底边与系统导航区之间的间隙（泥坛定版 10dp）。 */
private val DOCK_BOTTOM_GAP = 10.dp

/**
 * 泥坛 LIQUID（液态）档外壳的对齐边缘模型（aligned
 * surround）：双峰边缘——上弧最亮、下弧次之——以两道
 * border 呈现（宽而弱的内发光带 + 窄的边缘线），外加
 * 向外的多层光晕与定色投影。数值逐项照泥坛 MainTabDock
 * 的 dockAlignedSurround / DockHaloLayers（源自贴吧
 * FloatingDock 的定版表）。
 */
private data class DockSurround(
    val rimTop: Color,
    val rimBottom: Color,
    val haloBase: Color,
    val shadowColor: Color,
)

private fun dockSurround(dark: Boolean): DockSurround = if (dark) {
    DockSurround(
        rimTop = Color.White.copy(alpha = 0.22f),
        rimBottom = Color.White.copy(alpha = 0.10f),
        haloBase = Color.White.copy(alpha = 0.05f),
        shadowColor = Color.Black.copy(alpha = 0.22f),
    )
} else {
    DockSurround(
        rimTop = Color.White.copy(alpha = 0.90f),
        rimBottom = Color.Black.copy(alpha = 0.10f),
        haloBase = Color.Black.copy(alpha = 0.045f),
        shadowColor = Color.Black.copy(alpha = 0.10f),
    )
}

/** 对齐边缘的光晕层表：描边宽 dp → alpha 系数（泥坛定版）。 */
private val DOCK_HALO_LAYERS: List<Pair<Float, Float>> = listOf(
    0.75f to 0.30f, 1.5f to 0.22f, 2.25f to 0.16f, 3f to 0.117f,
    3.75f to 0.085f, 4.5f to 0.062f, 5.25f to 0.045f, 6f to 0.033f,
)

/** 双峰边缘的四段垂直渐变刷（泥坛 dockRimBrush；魔方无高光微调，系数恒 1）。 */
private fun dockRimBrush(surround: DockSurround, factor: Float): Brush {
    val top = surround.rimTop.copy(
        alpha = (surround.rimTop.alpha * factor).coerceAtMost(1f),
    )
    val bottom = surround.rimBottom.copy(
        alpha = (surround.rimBottom.alpha * factor).coerceAtMost(1f),
    )
    return Brush.verticalGradient(
        0f to top,
        0.35f to top.copy(alpha = 0f),
        0.65f to bottom.copy(alpha = 0f),
        1f to bottom,
    )
}

/** 光晕：多层同心描边逐层向外扩、alpha 递减（泥坛 drawDockHalo）。 */
private fun DrawScope.drawDockHalo(haloBase: Color) {
    DOCK_HALO_LAYERS.forEach { (widthDp, factor) ->
        val wPx = widthDp.dp.toPx()
        val half = wPx / 2f
        drawRoundRect(
            color = haloBase.copy(alpha = haloBase.alpha * factor),
            topLeft = Offset(-half, -half),
            size = Size(size.width + wPx, size.height + wPx),
            cornerRadius = CornerRadius(size.height / 2f + half, size.height / 2f + half),
            style = Stroke(width = wPx),
        )
    }
}

/**
 * 悬浮胶囊底栏（v1.2.3 按泥坛现行实现逐参数对齐，v1.3.0 补齐
 * 药丸拖动移植）：
 *
 * - 几何：高 68dp；宽 = 栏数 × 72dp 槽宽 + 两侧 6dp 内
 *   边距，封顶屏宽 −32dp 与 380dp；放置是居中 + 先吃
 *   导航条 inset 再留 10dp 间隙（泥坛 MainTabBar 的摆
 *   法），窗口已沉浸、栏下就是真内容。
 * - 玻璃开：泥坛 LIQUID 档整表——叠纱深 #121212 α0.32
 *   / 浅 #FAFAFA α0.32，效果链饱和 1.5 → 模糊 8dp →
 *   透镜 24/24 带色散，高光 1.0 × 0.85（泥坛外壳系数
 *   DockLiquidHighlightScale）；外壳边缘走 aligned
 *   surround（双峰边缘 + 八层光晕 + 定色 10dp 投影）。
 *   LIQUID 全表与 v1.2.3 一字未动。
 * - 选中药丸：LIQUID 档的近黑薄膜（深 α0.12 / 浅
 *   α0.08）。v1.3.0 起药丸是真透镜且可拖动（泥坛
 *   MainTabDock 的拖动系统补齐移植）：[DampedDragAnimation]
 *   目录弹簧组原样（value ζ1.0/k1000、press ζ1.0/k1000、
 *   scaleX ζ0.6/k250、scaleY ζ0.7/k250、velocity
 *   ζ0.5/k300、pressedScale 78/56），手势决策走纯手势机
 *   [DockGestureMachine]（点按 = 零位移拖动、松手吸附最近
 *   栏并导航）；按压时药丸透镜放大（折射 10/14 ×
 *   pressProgress，色散开），胶囊整体橡皮筋平移（4dp
 *   EaseOut 上限）并绽放（上限 +5%）。
 * - 与泥坛的取舍（魔方标签常显口径优先）：泥坛的可见行
 *   标签随药丸接近才长出/淡入，且药丸采样的是页面 +
 *   tabsBackdrop 强调色副本的组合纹理——被药丸盖住的选中
 *   字形只能经药丸纹理到达屏幕。魔方四栏标签必须常显，
 *   若照搬组合采样，可见行字形与副本字形会在药丸滑动时
 *   错位重影。故本版舍弃 tabsBackdrop 副本：药丸只采样
 *   页面 backdrop 做透镜，可见行（图标 + 文字常显、字形色
 *   随药丸位置在未选色与强调色之间 lerp）画在药丸之上，
 *   字形永远清晰不重影；代价是按压时被药丸盖住的字形不
 *   随透镜变形（页面内容仍被透镜放大）。
 * - 玻璃关：同一胶囊变实色，药丸退化为同色薄膜块（拖动、
 *   吸附、按压缩放照常）；悬浮关走库的贴底 NavigationBar
 *   （宿主侧处理，不在这里）。
 */
@Composable
private fun FloatingGlassBar(
    backdrop: LayerBackdrop,
    glass: Boolean,
    tab: ToolboxTab,
    onSelect: (ToolboxTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        Triple(ToolboxTab.Home, MiuixIcons.All, "首页"),
        Triple(ToolboxTab.System, MiuixIcons.Tune, "系统"),
        Triple(ToolboxTab.Apps, MiuixIcons.GridView, "应用"),
        Triple(ToolboxTab.Settings, MiuixIcons.Settings, "设置"),
    )
    val shape = RoundedCornerShape(percent = 50)
    val scheme = MiuixTheme.colorScheme
    val darkBar = scheme.surfaceContainer.luminance() < 0.5f
    val surround = dockSurround(darkBar)
    // LIQUID 档叠纱（深 #121212 α0.32 / 浅 #FAFAFA α0.32）
    val glassTint = if (darkBar) {
        Color(0xFF121212).copy(alpha = 0.32f)
    } else {
        Color(0xFFFAFAFA).copy(alpha = 0.32f)
    }
    // LIQUID 档选中药丸：近黑薄膜（深 α0.12 / 浅 α0.08）
    val pillColor = Color.Black.copy(alpha = if (darkBar) 0.12f else 0.08f)
    val idleContent = if (darkBar) Color(0xFFF2F2F7) else Color(0xFF3A3A3C)
    val accent = scheme.primary
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val dockWidth = minOf(
        DOCK_SLOT_WIDTH * tabs.size + DOCK_INNER_PADDING * 2,
        (screenWidth - 32.dp).coerceAtLeast(0.dp),
        DOCK_MAX_WIDTH,
    )
    val slotWidth = (dockWidth - DOCK_INNER_PADDING * 2) / tabs.size
    val density = LocalDensity.current
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val dockWidthPx = with(density) { dockWidth.toPx() }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val selectedIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0)

    // ── 拖动系统（泥坛 MainTabDock 同构，弹簧参数见类注释）──
    val animationScope = rememberCoroutineScope()
    var currentIndex by remember { mutableIntStateOf(selectedIndex) }
    val offsetAnimation = remember { Animatable(0f) }
    val panelOffset by remember(density, dockWidthPx) {
        derivedStateOf {
            val fraction = (offsetAnimation.value / dockWidthPx).coerceIn(-1f, 1f)
            with(density) {
                4.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }
    val onSelectState = rememberUpdatedState(onSelect)
    val tabsState = rememberUpdatedState(tabs)
    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedIndex.toFloat(),
            valueRange = 0f..(tabs.size - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
        )
    }
    // 手势决策只在纯手势机里做（泥坛 v1.7.5 的教训：释放时的
    // 导航目标必须来自手势本身的位置，不能读动画的异步状态，
    // 否则快速点按会导航不到）。这里只把指针流翻译成机器
    // 事件、把机器意图执行到动画引擎上。
    val gestureMachine = remember(slotWidthPx, tabs.size, isLtr) {
        DockGestureMachine(
            slotWidthPx = slotWidthPx,
            tabCount = tabs.size,
            isLtr = isLtr,
        )
    }
    fun executeDockIntent(intent: DockGestureIntent) {
        when (intent) {
            is DockGestureIntent.PressStarted -> {
                if (intent.index != dampedDragAnimation.targetValue.roundToInt()) {
                    dampedDragAnimation.updateValue(intent.index.toFloat())
                }
                dampedDragAnimation.press()
            }
            is DockGestureIntent.DragTo -> {
                dampedDragAnimation.updateValue(intent.value)
                animationScope.launch {
                    offsetAnimation.snapTo(offsetAnimation.value + intent.deltaPx)
                }
            }
            is DockGestureIntent.ReleaseSelect -> {
                val wasCurrent = intent.index == currentIndex
                currentIndex = intent.index
                dampedDragAnimation.animateToValue(intent.index.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
                dampedDragAnimation.release()
                if (wasCurrent) {
                    // 点按已选中栏：currentIndex 不变、下方收集器
                    // 不会触发，直接走宿主选择——「系统页子页时
                    // 再点系统栏回总览」的既有行为靠这条保留。
                    tabsState.value.getOrNull(intent.index)?.let {
                        onSelectState.value(it.first)
                    }
                }
            }
            DockGestureIntent.ReleaseCancel -> {
                dampedDragAnimation.animateToValue(currentIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
                dampedDragAnimation.release()
            }
        }
    }
    val dockGestureModifier = Modifier.pointerInput(gestureMachine) {
        awaitEachGesture {
            awaitFirstDown(false, PointerEventPass.Initial)
            val down = awaitFirstDown(false)
            gestureMachine.onEvent(
                DockGestureEvent.Down(down.position.x, currentIndex),
            ).forEach(::executeDockIntent)
            val pointerId = down.id
            var finished = false
            while (!finished) {
                val event = awaitPointerEvent()
                val change = event.changes.fastFirstOrNull { it.id == pointerId }
                when {
                    change == null -> {
                        gestureMachine.onEvent(DockGestureEvent.Cancel)
                            .forEach(::executeDockIntent)
                        finished = true
                    }
                    change.changedToUpIgnoreConsumed() -> {
                        gestureMachine.onEvent(DockGestureEvent.Up)
                            .forEach(::executeDockIntent)
                        finished = true
                    }
                    change.position != change.previousPosition -> {
                        gestureMachine.onEvent(
                            DockGestureEvent.Move(change.position.x),
                        ).forEach(::executeDockIntent)
                    }
                }
            }
        }
    }
    // 外部选中变化（宿主切页）只同步药丸位置；导航由下面的
    // 收集器在 currentIndex 变化时统一发出（宿主回调有守卫，
    // 落到当前栏时是空操作）。
    LaunchedEffect(selectedIndex) {
        currentIndex = selectedIndex
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { currentIndex }
            .drop(1)
            .collectLatest { index ->
                dampedDragAnimation.animateToValue(index.toFloat())
                tabsState.value.getOrNull(index)?.let {
                    onSelectState.value(it.first)
                }
            }
    }

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = DOCK_BOTTOM_GAP),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(dockWidth)
                .height(DOCK_HEIGHT)
                .graphicsLayer {
                    // 胶囊橡皮筋平移 + 按压绽放（泥坛同款上限）
                    translationX = panelOffset
                    val bloom = 1f + 0.05f * dampedDragAnimation.pressProgress
                    scaleX = bloom
                    scaleY = bloom
                },
        ) {
            // ── 外壳：玻璃开走 LIQUID 链 + 对齐边缘；关走实色 ──
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 10.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = surround.shadowColor,
                        spotColor = surround.shadowColor,
                    )
                    .then(
                        if (glass) {
                            Modifier
                                .drawBackdrop(
                                    backdrop = backdrop,
                                    shape = { shape },
                                    effects = {
                                        colorControls(saturation = 1.5f)
                                        blur(8.dp.toPx())
                                        lens(
                                            refractionHeight = min(
                                                24.dp.toPx(),
                                                size.minDimension / 2f,
                                            ),
                                            refractionAmount = min(
                                                24.dp.toPx(),
                                                size.minDimension,
                                            ),
                                            chromaticAberration = true,
                                        )
                                    },
                                    highlight = { Highlight(alpha = 0.85f) },
                                    shadow = { null },
                                    onDrawSurface = { drawRect(glassTint) },
                                )
                                // 光晕贴在轮廓外侧：必须在 clip 之前画，
                                // 否则被裁掉（泥坛同款顺序）
                                .drawBehind { drawDockHalo(surround.haloBase) }
                        } else {
                            Modifier.background(scheme.surfaceContainer, shape)
                        },
                    )
                    .clip(shape)
                    .then(
                        if (glass) {
                            Modifier
                                .border(3.dp, dockRimBrush(surround, 0.25f), shape)
                                .border(1.5.dp, dockRimBrush(surround, 1f), shape)
                        } else {
                            Modifier.border(
                                1.dp,
                                if (darkBar) {
                                    Color.White.copy(alpha = 0.10f)
                                } else {
                                    Color.Black.copy(alpha = 0.07f)
                                },
                                shape,
                            )
                        },
                    ),
            )
            // ── 内层条：药丸（透镜）+ 可见行（常显）+ 手势层 ──
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(DOCK_INNER_PADDING),
            ) {
                // 药丸：只采样页面 backdrop（取舍见函数头注释）。
                // 静止时透镜为零、表面就是 v1.2.3 的近黑薄膜，
                // 观感与静态版一致；按压时透镜 10/14 ×
                // pressProgress 放大身后的页面内容。
                val pillModifier = if (glass) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            val p = dampedDragAnimation.pressProgress
                            lens(
                                refractionHeight = 10.dp.toPx() * p,
                                refractionAmount = 14.dp.toPx() * p,
                                chromaticAberration = true,
                            )
                        },
                        highlight = {
                            Highlight(
                                alpha = 0.85f * dampedDragAnimation.pressProgress,
                            )
                        },
                        shadow = {
                            Shadow(alpha = dampedDragAnimation.pressProgress)
                        },
                        innerShadow = {
                            val p = dampedDragAnimation.pressProgress
                            InnerShadow(radius = 8.dp * p, alpha = p)
                        },
                        layerBlock = {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            val velocity = dampedDragAnimation.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).coerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).coerceIn(-0.2f, 0.2f)
                        },
                        onDrawSurface = {
                            val p = dampedDragAnimation.pressProgress
                            drawRect(pillColor, alpha = 1f - p)
                            drawRect(Color.Black.copy(alpha = 0.03f * p))
                        },
                    )
                } else {
                    Modifier.background(pillColor, shape)
                }
                Box(
                    Modifier
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX =
                                if (isLtr) {
                                    dampedDragAnimation.value * slotWidthPx
                                } else {
                                    -dampedDragAnimation.value * slotWidthPx
                                }
                            if (!glass) {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                            }
                        }
                        .then(pillModifier),
                )
                // 可见行：图标 + 文字常显（魔方既有口径），画在
                // 药丸之上保证字形不被透镜/薄膜压沉；条目只带
                // 语义（无指针输入），点按与拖动都由手势层经
                // 手势机统一处理（泥坛 DockItem 同款分工）。
                Row(Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { index, (value, icon, label) ->
                        val progress = (1f - abs(index.toFloat() - dampedDragAnimation.value))
                            .coerceIn(0f, 1f)
                        val contentColor = lerp(idleContent, accent, progress)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(shape)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = tab == value
                                    onClick { currentIndex = index; true }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            val s = 1f +
                                                0.2f * progress * dampedDragAnimation.pressProgress
                                            scaleX = s
                                            scaleY = s
                                        },
                                )
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    color = contentColor,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
                // 手势层：盖满内层条，按下即入机（无 touch slop，
                // 点按是零位移拖动），与泥坛的姿势一致。
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(dockGestureModifier),
                )
            }
        }
    }
}

/**
 * 首页：状态总览 + 本机信息 + 重启区（v1.11.24 按小乐给的
 * SukiSU 管理器首页参考图改版，版式逐项对位）：
 * - 顶行右上角电源图标按钮 = 软重启快捷入口：点击弹确认，
 *   确认后走与页内「重启系统界面」完全同一实现（写重启令
 *   牌），不另造一套；页内重启三行仍是完整入口、两者并存。
 * - 大标题「魔方」粗黑大字（参考图 SukiSU 的排法）。
 * - 状态大卡改浅色柔和色调（参考图浅绿「工作中」卡）：
 *   激活三态真值不变（自检标记或激活状态文件双信号，见
 *   [ActivationStatus]），配色按三态分——运行中绿、旧版
 *   hook 在跑琥珀、未激活红；日夜两主题都取柔和色（夜间
 *   用深色调同系底）。卡内顶部 chips 行（版本号 / LSPosed /
 *   作用域数）、大号状态字、右侧出血的大号状态图形（对
 *   勾 / 感叹 / 叉，按三态换形）；整卡仍可点开 LSPosed
 *   管理器（v1.2.1 点名口径不变）。
 * - 双列数据瓦片（参考图「12 超级用户 / 5 模块」排法：
 *   大数字在上、小标签在下）：左 = 已启用功能数（v1.11.25
 *   新口径：全部功能开关的已启用/总数，见
 *   [countFeatureSwitches]），右 = 作用域宿主数（与大卡副
 *   文案同一 scopeCount 口径：声明作用域去重并去掉魔方
 *   自身后的不同宿主包数）。
 * - 「本机信息」整卡沿用行式列表（机型/系统版本/Android
 *   版本/内核版本，全是真读的系统值）；「重启作用域」卡
 *   三行 + 全部作用域入口、底部停用旧模块提示卡均不动。
 */
@Composable
private fun HomeScreen(
    state: HomeState,
    syncHint: String?,
    activationState: ActivationUiState,
    activationFileVersion: Int?,
    scopeCount: Int,
    bottomInset: Dp,
    onOpenLsposed: () -> Unit,
    onRestartSystemUi: () -> Unit,
    onRestartLauncher: () -> Unit,
    onForceStopServiceCenter: () -> Unit,
    onOpenScopeRestart: () -> Unit,
) {
    var showSoftRebootDialog by remember { mutableStateOf(false) }
    // 生效主题的深浅：跟 Dock 同口径按 surface 亮度判
    //（应用内可强制深浅，不能只看系统）。
    val darkTheme = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0.dp),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp + bottomInset),
            ) {
                // ── 标题行：大标题 + 右端电源钮（软重启快捷
                // 入口，v1.11.25 起与标题同行居中对齐：48dp
                // 触控区、图标 24dp、线条加粗到与参考图
                // SukiSU 电源键一致的 2.8dp）──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "魔方",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { showSoftRebootDialog = true },
                        modifier = Modifier.size(48.dp),
                    ) {
                        PowerIcon(
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // ── 状态大卡（浅色柔和底 + chips + 大状态字 +
                // 右侧出血大图形；三态换色：绿/琥珀/红）──
                val heroBg = when (activationState) {
                    ActivationUiState.Active ->
                        if (darkTheme) Color(0xFF17351D) else Color(0xFFE2F4E1)
                    ActivationUiState.ActiveOld ->
                        if (darkTheme) Color(0xFF3A2A10) else Color(0xFFFBEED3)
                    ActivationUiState.Inactive ->
                        if (darkTheme) Color(0xFF3A1D1D) else Color(0xFFF9E3E3)
                }
                val heroAccent = when (activationState) {
                    ActivationUiState.Active ->
                        if (darkTheme) Color(0xFF6CC46F) else Color(0xFF43A047)
                    ActivationUiState.ActiveOld ->
                        if (darkTheme) Color(0xFFF0A13C) else Color(0xFFDD7E06)
                    ActivationUiState.Inactive ->
                        if (darkTheme) Color(0xFFE57373) else Color(0xFFD64545)
                }
                val heroChipBg = when (activationState) {
                    ActivationUiState.Active ->
                        if (darkTheme) Color(0xFF27512D) else Color(0xFFC6E8C1)
                    ActivationUiState.ActiveOld ->
                        if (darkTheme) Color(0xFF54401C) else Color(0xFFF6DFB2)
                    ActivationUiState.Inactive ->
                        if (darkTheme) Color(0xFF542A2A) else Color(0xFFF3C8C8)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(heroBg)
                        .clickable { onOpenLsposed() },
                ) {
                    // 右侧出血的大号状态图形（参考图大对勾的
                    // 位置与出血量：圆心压出卡片右下角外）。
                    // v1.11.25 缩小并降不透明度：可见侵入宽度
                    // 160-46=114dp，小于文字区 128dp 的右界，
                    // 图形绝不压到副文案（真机截图实证旧版
                    // 196dp 图形侵入 138dp、文字只留 104dp，
                    // 副文案一截钻到图形下面）。
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .graphicsLayer {
                                translationX = 46.dp.toPx()
                                translationY = 42.dp.toPx()
                                alpha = 0.9f
                            }
                            .size(160.dp),
                    ) {
                        val sw = 25.dp.toPx()
                        val r = size.minDimension / 2f - sw / 2f
                        drawCircle(
                            color = heroAccent,
                            radius = r,
                            center = center,
                            style = Stroke(width = sw),
                        )
                        val cap = StrokeCap.Round
                        when (activationState) {
                            ActivationUiState.Active -> {
                                // 对勾：两段折线，圆帽收尾
                                drawLine(
                                    color = heroAccent,
                                    start = Offset(center.x - r * 0.42f, center.y + r * 0.02f),
                                    end = Offset(center.x - r * 0.13f, center.y + r * 0.32f),
                                    strokeWidth = sw,
                                    cap = cap,
                                )
                                drawLine(
                                    color = heroAccent,
                                    start = Offset(center.x - r * 0.13f, center.y + r * 0.32f),
                                    end = Offset(center.x + r * 0.46f, center.y - r * 0.34f),
                                    strokeWidth = sw,
                                    cap = cap,
                                )
                            }
                            ActivationUiState.ActiveOld -> {
                                // 感叹号：竖线 + 圆点
                                drawLine(
                                    color = heroAccent,
                                    start = Offset(center.x, center.y - r * 0.44f),
                                    end = Offset(center.x, center.y + r * 0.14f),
                                    strokeWidth = sw,
                                    cap = cap,
                                )
                                drawCircle(
                                    color = heroAccent,
                                    radius = sw * 0.52f,
                                    center = Offset(center.x, center.y + r * 0.46f),
                                )
                            }
                            ActivationUiState.Inactive -> {
                                // 叉：两段斜线
                                drawLine(
                                    color = heroAccent,
                                    start = Offset(center.x - r * 0.34f, center.y - r * 0.34f),
                                    end = Offset(center.x + r * 0.34f, center.y + r * 0.34f),
                                    strokeWidth = sw,
                                    cap = cap,
                                )
                                drawLine(
                                    color = heroAccent,
                                    start = Offset(center.x + r * 0.34f, center.y - r * 0.34f),
                                    end = Offset(center.x - r * 0.34f, center.y + r * 0.34f),
                                    strokeWidth = sw,
                                    cap = cap,
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        // chips 行：版本号（实心强调色）+ 框架 + 作用域数
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeroChip(
                                text = "v${BuildConfig.VERSION_NAME}",
                                bg = heroAccent,
                                fg = Color.White,
                            )
                            HeroChip(
                                text = "LSPosed",
                                bg = heroChipBg,
                                fg = MiuixTheme.colorScheme.onSurface,
                            )
                            HeroChip(
                                text = "作用域 $scopeCount",
                                bg = heroChipBg,
                                fg = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                        Column(modifier = Modifier.padding(top = 20.dp, end = 128.dp)) {
                            Text(
                                text = when (activationState) {
                                    ActivationUiState.Active -> "运行中"
                                    ActivationUiState.ActiveOld -> "旧版运行中"
                                    ActivationUiState.Inactive -> "未激活"
                                },
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = when (activationState) {
                                    ActivationUiState.Active ->
                                        "LSPosed 已激活 · 作用域 $scopeCount 个进程"
                                    ActivationUiState.ActiveOld ->
                                        "作用域里跑的还是 versionCode ${activationFileVersion ?: "?"}" +
                                            " 的 hook · 重启作用域后更新至本版"
                                    ActivationUiState.Inactive ->
                                        "请在 LSPosed 里启用本模块 · 作用域 $scopeCount 个进程"
                                },
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                modifier = Modifier.padding(top = 5.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // ── 双列数据瓦片（大数字在上、小标签在下）──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "${state.featureEnabled}",
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = " / ${state.featureTotal}",
                                    fontSize = 14.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                            Text(
                                text = "已启用功能",
                                fontSize = 13.5.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = "$scopeCount",
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "作用域宿主",
                                fontSize = 13.5.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }

                // ── 本机信息卡（机型/系统版本/Android/内核，全真值）──
                SmallTitle(
                    text = "本机信息",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    DeviceInfoRow("机型", deviceModelLabel())
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    DeviceInfoRow("系统版本", fullSystemVersion())
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    DeviceInfoRow(
                        "Android 版本",
                        "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    DeviceInfoRow("内核版本", kernelVersion())
                }

                if (syncHint != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        syncHint,
                        fontSize = 13.sp,
                        color = Color(0xFFE5484D),
                    )
                }

                SmallTitle(
                    text = "重启作用域",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    RestartRow(
                        title = "重启系统界面",
                        summary = "通知中心主题、长按唤醒的改动靠它生效",
                        onClick = onRestartSystemUi,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    RestartRow(
                        title = "重启桌面",
                        summary = "图标日夜切换、资源库桌面部分的改动靠它生效",
                        onClick = onRestartLauncher,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    RestartRow(
                        title = "强停快服务",
                        summary = "快服务改向的改动靠它生效",
                        onClick = onForceStopServiceCenter,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SuperArrow(
                        title = "全部作用域",
                        summary = "按功能分组勾选宿主、批量重启（v1.6.2）",
                        onClick = onOpenScopeRestart,
                    )
                }

                Spacer(Modifier.height(20.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "从旧模块换过来？装上魔方后，请在 LSPosed 里停用或卸载原来的同名模块，避免同一功能被挂两遍。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
        // 软重启确认弹窗（SuperDialog 须落在 Scaffold 内容槽内）
        SuperDialog(
            show = showSoftRebootDialog,
            title = "软重启",
            summary = "重启系统界面，与下方「重启系统界面」是同一个动作；各功能改完的设置靠它生效。",
            onDismissRequest = { showSoftRebootDialog = false },
            outsideMargin = DpSize(12.dp, bottomInset + 12.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                TextButton(
                    text = "取消",
                    onClick = { showSoftRebootDialog = false },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                TextButton(
                    text = "重启",
                    onClick = {
                        showSoftRebootDialog = false
                        onRestartSystemUi()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 状态大卡 chips 行的一枚小标签（参考图 LKM / 自定义 / 超级模式的排法）。 */
@Composable
private fun HeroChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
    }
}

/**
 * 电源符号（参考图右上角同款字形：顶部开口圆弧 + 竖线）。
 * miuix 0.8.8 图标库没有电源图标，用 Canvas 按字形原样描：
 * 圆弧自顶端缺口两侧起止（-50° 起顺时针 280°），竖线从
 * 缺口上方压进圆心方向。
 */
@Composable
private fun PowerIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        // 线条粗细与参考图 SukiSU 电源键一致（24dp 字形
        // 配 2.8dp 描边；旧版 2.3dp 在 26dp 上偏细偏飘，
        // 小乐点名，v1.11.25 改）。
        val stroke = 2.8.dp.toPx()
        val r = size.minDimension / 2f - stroke
        drawArc(
            color = tint,
            startAngle = -50f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = tint,
            start = Offset(center.x, center.y - r - stroke * 0.7f),
            end = Offset(center.x, center.y - r * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** 读系统属性（反射 SystemProperties.get），读不到返回 null。 */
private fun systemProp(key: String): String? = runCatching {
    val cls = Class.forName("android.os.SystemProperties")
    cls.getMethod("get", String::class.java).invoke(null, key) as? String
}.getOrNull()?.takeIf { it.isNotBlank() }

/**
 * 机型文案：营销名优先（ro.product.marketname 等，荣耀机
 * 上能读到如 Magic7 Pro），读不到回退 Build.MODEL；两者
 * 不同时并排给出，避免只剩一串型号代码。
 */
private fun deviceModelLabel(): String {
    val market = systemProp("ro.product.marketname")
        ?: systemProp("ro.product.odm.marketname")
        ?: systemProp("ro.config.marketing_name")
    val model = Build.MODEL
    return when {
        market == null || market == model -> model
        else -> "$market（$model）"
    }
}

/**
 * 系统版本完整串：ro.build.display.id 优先（真机形如
 * 11.0.0.117(SP2C00E117R102P1H1)，与系统「关于手机」的
 * 版本号一行同源），读不到回退 Build.DISPLAY 原值。
 */
private fun fullSystemVersion(): String =
    systemProp("ro.build.display.id") ?: Build.DISPLAY

/**
 * 内核版本完整串：/proc/version 首行优先（整串，与系统
 * 「关于手机」的内核版本一行同源），读不到回退
 * os.version 系统属性（短串）。内容只截取不改写。
 */
private fun kernelVersion(): String {
    runCatching { File("/proc/version").readText().trim() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?.let { return it }
    return System.getProperty("os.version")?.takeIf { it.isNotBlank() } ?: "未知"
}

/** 本机信息卡的一行：项名在上、真值在下（值串普遍较长，不挤一行）。 */
@Composable
private fun DeviceInfoRow(label: String, value: String) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = value,
            fontSize = 13.5.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * 打开 LSPosed 管理器：优先走它的桌面启动 Intent，取不
 * 到就直指其主界面组件，再取不到退到它的应用详情页，
 * 全失败给 Toast。三段都失败的典型原因是管理器被隐藏
 * 或寄生在别的宿主里，此时提示去 LSPosed 寄主里找。
 */
private fun openLsposedManager(context: Context) {
    val pkg = "org.lsposed.manager"
    val launched = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: Intent().apply {
                component = ComponentName(pkg, "org.lsposed.manager.ui.activity.MainActivity")
            }
        context.startActivity(intent)
    }.isSuccess
    if (launched) return
    val detailOpened = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$pkg")
            },
        )
    }.isSuccess
    if (!detailOpened) {
        Toast.makeText(context, "没找到 LSPosed 管理器", Toast.LENGTH_SHORT).show()
    }
}

/** 首页重启区的一行：点行直接执行，行尾一个重启图标示意可点。 */
@Composable
private fun RestartRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        onClick = onClick,
        endActions = {
            Icon(
                imageVector = MiuixIcons.Refresh,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
            )
        },
    )
}

// ── 重启作用域页（v1.6.2，小乐按药师·荣耀高级设置的同名页点名） ──

/** 一个宿主条目：包名 + 它在本组里被哪个功能引用（行内小字）。 */
private data class ScopeHost(
    val pkg: String,
    val refNote: String,
    /** 仅探针模式才装 hook 的宿主：页面直接不显示（v1.6.3）。 */
    val probeOnly: Boolean = false,
)

/** 一个功能分组（与 ToolboxHook 的宿主分发逐项核对，见下）。 */
private data class ScopeGroup(val title: String, val hosts: List<ScopeHost>)

/**
 * 分组与宿主全清单。数据源 = 清单里的 xposedscope 全量
 * 23 项去掉魔方自身（自身包名只是激活自检标记、不是任何
 * 功能的 hook 宿主，不列），其余 22 个宿主按功能分组；同一
 * 宿主被多个功能用时在各组里都列（药师同款做法）：
 * - 通知中心主题：systemui 本体 + launcher 只读探针
 *   （ShadeClockHook 的两个分发分支）+ 控制中心进程的
 *   设备中心退出信号发送侧（v1.11.19 合入；该宿主本身
 *   早在 v1.4.0 随耳机功能进作用域清单，计数不变）；
 * - 锁屏：锁屏快捷面板（LockPanel，v1.9.0 合入）的
 *   systemui 本体；
 * - 手势与唤醒：快服务改向的 servicecenter + AI 侧边栏
 *   调出的 hndockbar（v1.11.10）+ 长按唤醒的 systemui
 *   两个包名候选与 magicvoice/brain（后两者只在探针模式
 *   下装 hook、probeOnly 标记，页面不显示）；
 * - 桌面：launcher（日夜图标 + 资源库增强 + 通知中心主题
 *   探针共用）+ 资源库的 hiboard/search；
 * - 耳机：Free4/XM4 的五个宿主（systemui 内的状态栏图标/
 *   控制中心卡 + 蓝牙/耳机服务/SWS/控制中心四进程，与
 *   ToolboxHook 分发一致）；
 * - 应用增强：掌盟净化的 com.tencent.qt.qtl + 小黑盒增强的
 *   com.max.xiaoheihe（v1.7.0 起同组并列）+ 书旗净化的
 *   com.shuqi.controller（v1.11.20 起同组并列）+ 输入法玻璃的
 *   两个输入法（v1.8.0 起同组）+ 内联填充的系统框架与
 *   六个输入法（v1.11.0 起同组，微信/豆包与输入法玻璃共用
 *   一行、注记合并）。
 */
private val SCOPE_GROUPS: List<ScopeGroup> = listOf(
    ScopeGroup(
        "通知中心主题",
        listOf(
            ScopeHost("com.android.systemui", "通知中心主题"),
            ScopeHost("com.hihonor.android.launcher", "通知中心主题 · 桌面只读探针"),
            ScopeHost("com.hihonor.controlcenter", "通知中心主题 · 设备中心退出信号"),
        ),
    ),
    ScopeGroup(
        "锁屏",
        listOf(
            ScopeHost("com.android.systemui", "锁屏快捷面板"),
        ),
    ),
    ScopeGroup(
        "手势与唤醒",
        listOf(
            ScopeHost("com.hihonor.servicecenter", "快服务手势改向"),
            ScopeHost("com.hihonor.hndockbar", "快服务手势改向 · AI 侧边栏"),
            ScopeHost("com.android.systemui", "长按导航条唤醒"),
            ScopeHost("com.hihonor.systemui", "长按导航条唤醒"),
            ScopeHost("com.hihonor.magicvoice", "长按导航条唤醒 · 仅探针模式", probeOnly = true),
            ScopeHost("com.hihonor.brain", "长按导航条唤醒 · 仅探针模式", probeOnly = true),
        ),
    ),
    ScopeGroup(
        "桌面",
        listOf(
            ScopeHost("com.hihonor.android.launcher", "日夜图标 / 资源库增强"),
            ScopeHost("com.hihonor.hiboard", "资源库增强"),
            ScopeHost("com.hihonor.search", "资源库增强 / 应用别名"),
        ),
    ),
    ScopeGroup(
        "耳机",
        listOf(
            ScopeHost("com.android.systemui", "耳机状态栏图标 / 控制中心卡"),
            ScopeHost("com.android.bluetooth", "Free4 / XM4 蓝牙协议"),
            ScopeHost("com.hihonor.audioaccessorymanager", "Free4 / XM4 设备面板"),
            ScopeHost("com.hihonor.imedia.sws", "Free4 / XM4 媒体输出"),
            ScopeHost("com.hihonor.controlcenter", "Free4 / XM4 设备中心卡"),
        ),
    ),
    ScopeGroup(
        "应用增强",
        listOf(
            ScopeHost("com.tencent.qt.qtl", "掌盟净化"),
            ScopeHost("com.max.xiaoheihe", "小黑盒增强"),
            ScopeHost("com.shuqi.controller", "书旗净化"),
            ScopeHost("com.tencent.wetype", "输入法玻璃 / 内联填充"),
            ScopeHost("com.bytedance.android.doubaoime", "输入法玻璃 / 内联填充"),
            ScopeHost("android", "内联填充 · 系统框架"),
            ScopeHost("com.xiaomi.type", "内联填充"),
            ScopeHost("com.sohu.inputmethod.sogou", "内联填充"),
            ScopeHost("com.baidu.input", "内联填充"),
            ScopeHost("com.iflytek.inputmethod", "内联填充"),
        ),
    ),
)

/** 宿主在本机的应用名；没装返回 null（页面据此直接不显示该行，v1.6.3）。 */
private fun scopeHostLabel(context: Context, pkg: String): String? = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrNull()

/**
 * 「全部作用域」页：按功能分组列全部 hook 宿主（应用名 +
 * 包名 + 引用注记），逐行勾选、每组可整组勾/清，页尾
 * 全选/取消全选 + 「重启选中」统一执行，执行后逐行回显
 * 结果并给汇总。未安装的宿主行与仅探针模式的宿主行直接
 * 不显示、分组计数也不含它们，整组无行则整组不显示
 * （v1.6.3）。入口只在首页重启卡（全应用唯一重启入口
 * 的定版不变）；页尾操作区随列表同滚、不做固定底栏——
 * 固定底区刚在选应用页被点名难看，这里不重蹈。
 */
@Composable
private fun ScopeRestartScreen(onBack: () -> Unit, bottomInset: Dp = 0.dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 勾选键 = 「组序:包名」：同一宿主在多组出现时各算一行，
    // 执行时按包名去重只重启一次、结果按包名回显到每一行。
    val labels = remember {
        SCOPE_GROUPS.flatMap { it.hosts }.map { it.pkg }.distinct()
            .associateWith { scopeHostLabel(context, it) }
    }
    // 实际展示的分组：滤掉未安装与仅探针模式的宿主行，
    // 整组无行则整组不显示；勾选键的组序以此清单为准。
    val visibleGroups = remember(labels) {
        SCOPE_GROUPS.mapNotNull { group ->
            val hosts = group.hosts.filter { !it.probeOnly && labels[it.pkg] != null }
            if (hosts.isEmpty()) null else ScopeGroup(group.title, hosts)
        }
    }
    var checked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var running by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    fun key(groupIndex: Int, pkg: String) = "$groupIndex:$pkg"
    fun groupKeys(groupIndex: Int): List<String> =
        visibleGroups[groupIndex].hosts
            .map { key(groupIndex, it.pkg) }
    val selectedPkgs = checked.map { it.substringAfter(':') }.distinct()

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = "重启作用域",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = MiuixIcons.Back, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .overScrollVertical()
                .scrollEndHaptic(),
            contentPadding = PaddingValues(bottom = 24.dp + bottomInset),
        ) {
            item {
                Text(
                    "勾选要重启的宿主进程，改完设置的的功能靠重启对应宿主生效。" +
                        "系统界面走令牌重启、桌面有令牌兜底，其余宿主走 root 强停；" +
                        "没有 root 的宿主会执行失败，请到系统设置里手动强停。",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            visibleGroups.forEachIndexed { groupIndex, group ->
                item(key = "group-$groupIndex") {
                    Column {
                        SmallTitle(
                            text = group.title,
                            insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                        )
                        Card(modifier = Modifier.padding(horizontal = 12.dp)) {
                            Column {
                                val gKeys = groupKeys(groupIndex)
                                val groupAll = gKeys.isNotEmpty() && gKeys.all { it in checked }
                                BasicComponent(
                                    title = "全选本组",
                                    summary = "${gKeys.size} 个可重启宿主",
                                    endActions = {
                                        Checkbox(
                                            checked = groupAll,
                                            onCheckedChange = { v ->
                                                checked = if (v) {
                                                    checked + gKeys
                                                } else {
                                                    checked - gKeys.toSet()
                                                }
                                                results = emptyMap()
                                            },
                                        )
                                    },
                                    onClick = {
                                        checked = if (groupAll) {
                                            checked - gKeys.toSet()
                                        } else {
                                            checked + gKeys
                                        }
                                        results = emptyMap()
                                    },
                                )
                                group.hosts.forEach { host ->
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    // 能进 visibleGroups 的行必然已安装，label 必有值。
                                    val label = labels[host.pkg] ?: host.pkg
                                    val k = key(groupIndex, host.pkg)
                                    val result = results[host.pkg]
                                    BasicComponent(
                                        title = label,
                                        summary = buildString {
                                            if (label != host.pkg) {
                                                append(host.pkg).append(" · ")
                                            }
                                            append(host.refNote)
                                            if (result != null) {
                                                append(if (result) " · 已重启" else " · 重启失败")
                                            }
                                        },
                                        endActions = {
                                            Checkbox(
                                                checked = k in checked,
                                                onCheckedChange = { v ->
                                                    checked = if (v) {
                                                        checked + k
                                                    } else {
                                                        checked - k
                                                    }
                                                    results = emptyMap()
                                                },
                                            )
                                        },
                                        onClick = {
                                            checked = if (k in checked) {
                                                checked - k
                                            } else {
                                                checked + k
                                            }
                                            results = emptyMap()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "actions") {
                Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                    Spacer(Modifier.height(20.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            text = "全选",
                            onClick = {
                                checked = visibleGroups.indices
                                    .flatMap { groupKeys(it) }.toSet()
                                results = emptyMap()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        TextButton(
                            text = "取消全选",
                            onClick = {
                                checked = emptySet()
                                results = emptyMap()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val targets = selectedPkgs
                            if (targets.isEmpty() || running) return@Button
                            running = true
                            scope.launch {
                                val out = LinkedHashMap<String, Boolean>()
                                for (pkg in targets) {
                                    out[pkg] = withContext(Dispatchers.IO) {
                                        restartScopeHost(context, pkg)
                                    }
                                }
                                results = out
                                running = false
                                val okCount = out.values.count { it }
                                Toast.makeText(
                                    context,
                                    "已重启 $okCount 个宿主" +
                                        if (okCount < out.size) {
                                            "，${out.size - okCount} 个失败（无 root 时请到系统设置手动强停）"
                                        } else {
                                            ""
                                        },
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        enabled = selectedPkgs.isNotEmpty() && !running,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        cornerRadius = 16.dp,
                        minHeight = 52.dp,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(
                            text = when {
                                running -> "正在重启…"
                                selectedPkgs.isEmpty() -> "重启选中"
                                else -> "重启选中（${selectedPkgs.size}）"
                            },
                            color = Color.White,
                            fontSize = 16.sp,
                        )
                    }
                    if (results.isNotEmpty()) {
                        val okCount = results.values.count { it }
                        Text(
                            "上次执行：成功 $okCount / ${results.size}" +
                                if (okCount < results.size) {
                                    "；失败的宿主多半是本机没有 root，请到系统设置里手动强停"
                                } else {
                                    ""
                                },
                            fontSize = 13.sp,
                            color = if (okCount == results.size) {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            } else {
                                Color(0xFFE5484D)
                            },
                            modifier = Modifier.padding(start = 4.dp, top = 12.dp, end = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 系统页：现有全部荣耀功能只在这里出现一次，按组排。每行
 * 带总开关（与 v1.1.0 首页行尾开关同一套读写通道），点行
 * 进各自的完整设置子页。资源库与耳机是第二阶段占位。
 */
@Composable
private fun SystemScreen(
    state: HomeState,
    syncHint: String?,
    bottomInset: Dp,
    onToggleQuickGesture: (Boolean) -> Unit,
    onToggleNavWake: (Boolean) -> Unit,
    onToggleShade: (Boolean) -> Unit,
    onToggleNightIcon: (Boolean) -> Unit,
    onToggleDeviceCenterBack: (Boolean) -> Unit,
    onOpenQuickGesture: () -> Unit,
    onOpenNavWake: () -> Unit,
    onOpenShade: () -> Unit,
    onOpenLockPanel: () -> Unit,
    onOpenNightIcon: () -> Unit,
    onOpenLibraryPlus: () -> Unit,
    onOpenHonorSearch: () -> Unit,
    onOpenEarphone: () -> Unit,
    onOpenXm4: () -> Unit,
) {
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            SmallTopAppBar(
                title = "系统",
                color = Color.Transparent,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp + bottomInset),
            ) {
                SmallTitle(
                    text = "通知中心",
                    insideMargin = PaddingValues(start = 4.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    FeatureRow(
                        title = "通知中心主题",
                        summary = "在通知中心顶部渲染锁屏主题样式，也可隐藏运营商文字",
                        checked = state.shadeclockEnabled,
                        onCheckedChange = onToggleShade,
                        onClick = onOpenShade,
                    )
                }

                SmallTitle(
                    text = "锁屏",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "锁屏快捷面板",
                        summary = "锁屏底部快捷面板的呼出控制与 5 个快捷槽位自定义",
                        onClick = onOpenLockPanel,
                    )
                }

                SmallTitle(
                    text = "桌面与资源库",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    FeatureRow(
                        title = "图标日夜切换",
                        summary = "桌面图标随系统日夜模式在两套主题之间切换",
                        checked = state.nighticonEnabled,
                        onCheckedChange = onToggleNightIcon,
                        onClick = onOpenNightIcon,
                    )
                    SuperArrow(
                        title = "资源库增强",
                        summary = "隐藏应用、分类、排序与手势",
                        onClick = onOpenLibraryPlus,
                    )
                }

                SmallTitle(
                    text = "搜索",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "荣耀搜索",
                        summary = "净化、搜索范围、搜索引擎、应用别名",
                        onClick = onOpenHonorSearch,
                    )
                }

                SmallTitle(
                    text = "手势与唤醒",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    FeatureRow(
                        title = "快服务手势改向",
                        summary = state.quickgestureSummary,
                        checked = state.quickgestureEnabled,
                        onCheckedChange = onToggleQuickGesture,
                        onClick = onOpenQuickGesture,
                    )
                    FeatureRow(
                        title = "长按导航条唤醒",
                        summary = "把长按导航条唤醒 YOYO 改成打开自选应用",
                        checked = state.navwakeEnabled,
                        onCheckedChange = onToggleNavWake,
                        onClick = onOpenNavWake,
                    )
                }

                SmallTitle(
                    text = "设备中心",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    // v1.11.21 自通知中心主题子页迁来：它管的是
                    // 控制中心↔设备中心往返，场景归本组；代码里
                    // 仍受通知中心主题总开关（FeatureGate）门控，
                    // 落盘仍走 stamp 第 13 行，摘要在此注明门控。
                    BasicComponent(
                        title = "设备中心退出返回控制中心",
                        summary = "退出设备中心直接回控制中心（随通知中心主题总开关一同生效）",
                        endActions = {
                            Switch(
                                checked = state.deviceCenterBackEnabled,
                                onCheckedChange = onToggleDeviceCenterBack,
                            )
                        },
                    )
                    SuperArrow(
                        title = "OPPO Enco Free4",
                        summary = "电量、降噪、EQ、手势与固件",
                        onClick = onOpenEarphone,
                    )
                    SuperArrow(
                        title = "索尼 WH-1000XM4",
                        summary = "电量、降噪、EQ 与固件",
                        onClick = onOpenXm4,
                    )
                }

                if (syncHint != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        syncHint,
                        fontSize = 13.sp,
                        color = Color(0xFFE5484D),
                    )
                }
            }
        }
    }
}

/**
 * 应用页：给第三方应用做的增强放这里。v1.11.21 起按用途
 * 分组、条目是功能不是模块（4 组 9 条）：去广告与净化 /
 * 界面与沉浸 / 输入增强 / 工具。掌盟、书旗各拆净化与沉浸
 * （精简）两个入口，小黑盒拆四个子页分流三组；每个子功能
 * 只出现一次。
 */
@Composable
private fun AppsScreen(
    bottomInset: Dp,
    onOpenPalmPurify: () -> Unit,
    onOpenPalmImmersive: () -> Unit,
    onOpenHeyboxAds: () -> Unit,
    onOpenHeyboxClean: () -> Unit,
    onOpenHeyboxBrowse: () -> Unit,
    onOpenHeyboxMedia: () -> Unit,
    onOpenShuqiAds: () -> Unit,
    onOpenShuqiClean: () -> Unit,
    onOpenWetypeGlass: () -> Unit,
    onOpenInlineFill: () -> Unit,
) {
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            SmallTopAppBar(
                title = "应用",
                color = Color.Transparent,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp + bottomInset),
            ) {
                SmallTitle(
                    text = "去广告与净化",
                    insideMargin = PaddingValues(start = 4.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "掌盟净化",
                        summary = "掌上英雄联盟 · 开屏/弹窗/首页精简",
                        onClick = onOpenPalmPurify,
                    )
                    SuperArrow(
                        title = "小黑盒去广告与过滤",
                        summary = "广告过滤、发帖/评论过滤、信息流",
                        onClick = onOpenHeyboxAds,
                    )
                    SuperArrow(
                        title = "书旗去广告",
                        summary = "开屏、阅读插页/横幅、书架横幅",
                        onClick = onOpenShuqiAds,
                    )
                }

                SmallTitle(
                    text = "界面与沉浸",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "掌盟沉浸",
                        summary = "掌上英雄联盟 · 透明沉浸",
                        onClick = onOpenPalmImmersive,
                    )
                    SuperArrow(
                        title = "小黑盒界面精简",
                        summary = "搜索页/帖子详情/游戏库精简、红点",
                        onClick = onOpenHeyboxClean,
                    )
                    SuperArrow(
                        title = "书旗界面精简",
                        summary = "隐藏页签、跟随系统日夜、底栏页签",
                        onClick = onOpenShuqiClean,
                    )
                    SuperArrow(
                        title = "输入法玻璃",
                        summary = "微信/豆包输入法 · 液态玻璃键盘",
                        onClick = onOpenWetypeGlass,
                    )
                }

                SmallTitle(
                    text = "输入增强",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "内联填充",
                        summary = "密码建议进输入法候选栏",
                        onClick = onOpenInlineFill,
                    )
                }

                SmallTitle(
                    text = "工具",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "小黑盒浏览增强",
                        summary = "解除复制、评论交互、网页重定向",
                        onClick = onOpenHeyboxBrowse,
                    )
                    SuperArrow(
                        title = "小黑盒媒体与自动化",
                        summary = "截图、视频下载、每日任务、动态推送",
                        onClick = onOpenHeyboxMedia,
                    )
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Text(
                        "这一页放的不是荣耀系统的应用——给某个第三方应用做的增强都收在这里，以后同类模块继续往这页加。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

/**
 * 设置页：全应用通用设置 + 关于。三项偏好只影响设置应用
 * 自身呈现（落盘见 [AppSettings]），选中/拨动即时生效。
 */
@Composable
private fun SettingsScreen(
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    floatingBar: Boolean,
    onFloatingBarChange: (Boolean) -> Unit,
    glassBar: Boolean,
    onGlassBarChange: (Boolean) -> Unit,
    onOpenAbout: () -> Unit,
    bottomInset: Dp,
) {
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            SmallTopAppBar(
                title = "设置",
                color = Color.Transparent,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp + bottomInset),
            ) {
                SmallTitle(
                    text = "外观",
                    insideMargin = PaddingValues(start = 4.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "软件主题",
                        summary = "只影响魔方自己的界面",
                    )
                    ThemeModeRow(
                        title = "跟随系统",
                        selected = themeMode == AppThemeMode.System,
                        onClick = { onThemeModeChange(AppThemeMode.System) },
                    )
                    ThemeModeRow(
                        title = "浅色",
                        selected = themeMode == AppThemeMode.Light,
                        onClick = { onThemeModeChange(AppThemeMode.Light) },
                    )
                    ThemeModeRow(
                        title = "深色",
                        selected = themeMode == AppThemeMode.Dark,
                        onClick = { onThemeModeChange(AppThemeMode.Dark) },
                    )
                }

                SmallTitle(
                    text = "底栏",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "悬浮底栏",
                        summary = "关掉后底栏贴在屏幕底部、不再悬浮",
                        endActions = {
                            Switch(
                                checked = floatingBar,
                                onCheckedChange = onFloatingBarChange,
                            )
                        },
                    )
                    BasicComponent(
                        title = "玻璃质感",
                        summary = if (floatingBar) {
                            "悬浮底栏透出毛玻璃；关掉后是实色不透明"
                        } else {
                            "悬浮底栏关着时不生效"
                        },
                        enabled = floatingBar,
                        endActions = {
                            Switch(
                                checked = glassBar,
                                onCheckedChange = { if (floatingBar) onGlassBarChange(it) },
                            )
                        },
                    )
                }

                SmallTitle(
                    text = "关于",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    SuperArrow(
                        title = "关于",
                        summary = "版本 ${BuildConfig.VERSION_NAME} · 来源与致谢",
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

/** 软件主题的一个选项行：选中时行尾打勾。 */
@Composable
private fun ThemeModeRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        onClick = onClick,
        endActions = {
            if (selected) {
                Icon(
                    imageVector = MiuixIcons.Ok,
                    contentDescription = "当前选择",
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        },
    )
}

/**
 * 「重启系统界面」：沿用通知中心主题原按钮的实现——写 restart.txt
 * 请求标记，SystemUI 侧看守读到后结束自己进程被系统拉起（等同
 * 强停、不依赖 root）。长按唤醒的总开关改动也靠它生效。
 */
private fun restartSystemUi(context: Context, scope: CoroutineScope) {
    scope.launch {
        val ok = withContext(Dispatchers.IO) { ThemeStore.writeRestartRequest(context) }
        Toast.makeText(
            context,
            if (ok) "已发送重启请求，系统界面马上会重启" else "发送失败，请再试一次",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

/**
 * 「重启桌面」：与图标日夜切换页原按钮同机制——首选 root
 * `am force-stop`，无 root 时兜底写落盘配置的 restart_token，
 * 由桌面进程复查到后结束自身。
 */
private fun restartLauncher(context: Context, scope: CoroutineScope) {
    scope.launch(Dispatchers.IO) {
        val rootOk = forceStopViaRoot("com.hihonor.android.launcher")
        val msg = when {
            rootOk -> "已重启桌面"
            writeLauncherRestartToken(context) -> "已发送重启桌面的请求"
            else -> "重启桌面失败，请到系统设置里强停桌面"
        }
        withContext(Dispatchers.Main) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
}

/**
 * 「强停快服务」：快服务手势改向的宿主进程没有重启令牌
 * 通道，机制与「重启桌面」的 root 强停同款；root 不可用时
 * 只能提示去系统设置里手动强停。
 */
private fun forceStopServiceCenter(context: Context, scope: CoroutineScope) {
    scope.launch(Dispatchers.IO) {
        val rootOk = forceStopViaRoot("com.hihonor.servicecenter")
        withContext(Dispatchers.Main) {
            Toast.makeText(
                context,
                if (rootOk) "已强停快服务" else "强停失败，请到系统设置里手动强停快服务",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}

/** 功能行：点行进该功能的设置子页，行尾开关是总开关。 */
@Composable
private fun FeatureRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        onClick = onClick,
        endActions = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        },
    )
}

/** 第二阶段占位行：无开关、不可点。 */
@Composable
private fun PlaceholderRow(
    title: String,
    summary: String,
) {
    BasicComponent(
        title = title,
        summary = summary,
        enabled = false,
    )
}

/** 各功能开关的快照（从各自配置通道读，读不到按默认）。 */
private data class HomeState(
    val shadeclockEnabled: Boolean = true,
    val navwakeEnabled: Boolean = true,
    val quickgestureEnabled: Boolean = false,
    val quickgestureSummary: String = "把底角斜滑手势改成打开自选应用",
    val nighticonEnabled: Boolean = false,
    /** 锁屏快捷面板总开关（v1.9.0 合入 LockPanel；镜像偏好 lockpanel_settings 的 master 键）。 */
    val lockpanelEnabled: Boolean = false,
    /**
     * 设备中心退出返回控制中心（v1.11.19 合入；开关自
     * v1.11.21 起在系统根页设备中心组，落盘仍是 shadeclock
     * 的 settings 偏好 device_center_back 键 + stamp 第 13 行）。
     */
    val deviceCenterBackEnabled: Boolean = true,
    /** 全部功能开关的已启用数 / 总数（v1.11.25 新口径，见 [countFeatureSwitches]）。 */
    val featureEnabled: Int = 0,
    val featureTotal: Int = 0,
)

private fun loadHomeState(context: Context): HomeState {
    val features = ToolboxStore.readFeatureStates(context)
    // v1.11.10：目标左右分设后，摘要按两侧拼（与设置页同源读镜像配置）
    val qgConfig = ConfigStore.readMirrorConfig(context)
    val qgEnabled = qgConfig.enabled
    fun qgTargetText(t: GestureTarget): String = when {
        !t.isConfigured -> "未设置"
        t.mode == GestureConfig.MODE_SIDEBAR -> "AI 侧边栏"
        else -> try {
            val ai = context.packageManager.getApplicationInfo(t.pkg, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        } catch (e: Throwable) {
            t.pkg
        }
    }
    val qgSummary = if (!qgConfig.isConfigured) {
        "把底角斜滑手势改成打开自选应用"
    } else {
        "左：${qgTargetText(qgConfig.left)} · 右：${qgTargetText(qgConfig.right)}"
    }
    val niPrefs = context.getSharedPreferences("nighticon_settings", Context.MODE_PRIVATE)
    val lpPrefs = context.getSharedPreferences("lockpanel_settings", Context.MODE_PRIVATE)
    // shadeclock 偏好文件名与 ShadeSettingsActivity 的 PREFS_NAME 同值（"settings"）
    val shadePrefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val shadeEnabled = features[FeatureGate.SHADE_CLOCK] ?: true
    val niEnabled = niPrefs.getBoolean("enabled", false)
    val (featureEnabled, featureTotal) =
        countFeatureSwitches(context, shadeEnabled, qgEnabled, niEnabled)
    return HomeState(
        shadeclockEnabled = shadeEnabled,
        navwakeEnabled = NavWakeStore.readEnabled(context),
        quickgestureEnabled = qgEnabled,
        quickgestureSummary = qgSummary,
        nighticonEnabled = niEnabled,
        lockpanelEnabled = lpPrefs.getBoolean("master", false),
        deviceCenterBackEnabled = shadePrefs.getBoolean(ThemeStore.KEY_DEVICE_CENTER_BACK, true),
        featureEnabled = featureEnabled,
        featureTotal = featureTotal,
    )
}

/** 小黑盒增强设置四子页全部开关行的键（与 BetterHeyboxSettings 的 HeySwitch 行逐项核对）。 */
private val HEYBOX_SWITCH_KEYS: List<String> = listOf(
    App.KEY_OPEN_SCREEN, App.KEY_FEED_AD, App.KEY_BUBBLE_AD, App.KEY_CORNER_AD,
    App.KEY_PROMOTE_AD, App.KEY_FLOW_DIAGNOSE, App.KEY_BLOCK_VIDEO_POST,
    App.KEY_POST_NO_LEVEL, App.KEY_POST_AI_ENABLED, App.KEY_FEED_REFRESH_UNDO,
    App.KEY_FEED_KEEP_PREVIOUS, App.KEY_HOST_HIDE_CY, App.KEY_CY_KEEP_FIRST,
    App.KEY_BLOCK_CY_COMMENT, App.KEY_BLOCK_GAME_RELAY, App.KEY_RELAY_IGNORE_EMOJI,
    App.KEY_SEARCH_HIDE_BANNER, App.KEY_SEARCH_HIDE_DISCOVER, App.KEY_SEARCH_HIDE_HOT_RANK,
    App.KEY_POST_DETAIL_CLEAN, App.KEY_POST_DETAIL_TOPIC_NO_CLICK,
    App.KEY_POST_DETAIL_TOPIC_HIDE, App.KEY_GAME_LIB_HIDE_BANNER,
    App.KEY_GAME_LIB_HIDE_MENU, App.KEY_GAME_LIB_HIDE_SECTIONS, App.KEY_COPY_POST,
    App.KEY_CUSTOM_TEXT_SELECT, App.KEY_COMMENT_FREE_COPY, App.KEY_COMMENT_REPLY_PANEL,
    App.KEY_COMMENT_AUTO_EXPAND, App.KEY_SYSTEM_SHARE, App.KEY_VIDEO_DOWNLOAD,
    App.KEY_VIDEO_TO_MP4, App.KEY_SINGLE_COLUMN_FEED, App.KEY_IMAGE_AUTO_ORIGINAL,
    App.KEY_IMAGE_SHARE_NO_SAVE, App.KEY_PURIFY_SHARE_LINK, App.KEY_BROWSER_REDIRECT,
    App.KEY_BROWSER_REDIRECT_KNOWN, App.KEY_SCREENSHOT_ENABLED,
    App.KEY_SCREENSHOT_HIDE_TAGS, App.KEY_SCREENSHOT_HIDE_TIMESTAMPS,
    App.KEY_SCREENSHOT_HIDE_ACTIONS, App.KEY_SCREENSHOT_ADD_WATERMARK,
    App.KEY_SCREENSHOT_HIDE_IRRELEVANT, App.KEY_SCREENSHOT_HIDE_CLOSE,
    App.KEY_SCREENSHOT_HIDE_FOLLOW, App.KEY_SCREENSHOT_HIDE_LIKE_COUNT,
    App.KEY_SCREENSHOT_HIDE_IMAGE_COUNT, App.KEY_SCREENSHOT_SHARE_NO_SAVE,
    App.KEY_DAILY_TASK_ENABLED, App.KEY_DAILY_TASK_BACK_HOME, App.KEY_DAILY_TASK_SILENT,
    App.KEY_MY_TASK_ENABLED, App.KEY_MY_TASK_AUTO_POST, App.KEY_MY_TASK_CLAIM,
    App.KEY_MY_TASK_DELETE_AFTER, App.KEY_MY_TASK_URGENT_ONLY, App.KEY_SCAN_SHORTCUT,
    App.KEY_FAKE_NOTIFICATION, App.KEY_FAKE_USAGE_ACCESS, App.KEY_FAKE_USAGE_EMPTY_DATA,
    App.KEY_FAVOUR_AUTO_CLEAN, App.KEY_HIDE_MSG_DOT, App.KEY_HIDE_MSG_BADGE,
    App.KEY_BLOCK_UPDATE, App.KEY_WATCH_ENABLED, App.KEY_WATCH_BANNER,
    App.KEY_WATCH_NOTIFY, App.KEY_WATCH_PUSH_ENABLED, App.KEY_WATCH_TITLE_ONLY,
    App.KEY_WATCH_STREAM_FETCH, App.KEY_LOG, App.KEY_VERBOSE_LOG,
    App.KEY_WEB_LOG, App.KEY_WEBVIEW_DEVTOOLS,
)

/**
 * 首页「已启用功能」计数（v1.11.25 新口径，取代旧的「5 个
 * 大功能组总开关」——那是少数总开关的数，与现在系统页+
 * 应用页几十个功能开关的现实对不上，小乐点名重审）：
 * 数设置里全部功能开关——系统页与应用页各子页上真实存在
 * 的布尔开关行，逐项走各功能自己的配置通道现读、缺省按
 * 各开关自己的默认值。逐模块清单（合计 136）：
 * - 通知中心主题 6：总开关（FeatureGate）+ 显示背景图 /
 *   小模块 / 隐藏运营商 / 头部卡片模式（settings 偏好四键）
 *   + 设备中心退出返回（同偏好，开关在系统根页设备中心组）；
 * - 快服务改向 1：enabled（与 loadHomeState 同源读）；
 * - 长按唤醒 3：redirect_enabled / tap_back_enabled /
 *   probe_mode（navwake_settings 镜像偏好，与子页 NavConfig
 *   同源、默认值同 NavConfig）；
 * - 日夜图标 1：enabled（与 loadHomeState 同源读）；
 * - 锁屏快捷面板 2：master / hide_change_style（Cfg 现读）；
 * - 资源库增强 5：LpConfig 的 topPullPanel / rightEntry /
 *   swipeUpSearch（按子页显示值 swipeUpSearchActive 计）/
 *   slideFromRight / useRoot（ConfigStore.load 现读）；
 * - 荣耀搜索 4：SearchCfg 的 reqNoAd / hideAi / onlyLocal /
 *   externalBrowser（同一份 LpConfig）；
 * - 掌盟净化 7：ModulePrefs 七键（PalmPrefs 现读）；
 * - 小黑盒增强 76：[HEYBOX_SWITCH_KEYS] 全表
 *   （HeyboxSettingsStore 现读，默认值走 App.BOOLEAN_DEFAULTS）；
 * - 书旗净化 19：ShuqiConfig.DEFAULTS 全表（readAll 现读，
 *   该表即子页展示顺序）；
 * - 输入法玻璃 11：总开关 / 微信 / 豆包 / 去底板 / 边缘
 *   高光 / 桌面搜索铺满 / 语音键 / 荣耀振感 / 豆包英文
 *   字体走 WgSettingsStore 布尔口径；iOS 按键配色与荣耀
 *   logo 是双值开关，按各自 onValue（"ios" / "honor"）计开；
 * - 内联填充 1：InlineFillStore.enabled。
 * 不数：单选 / 滑杆 / 文本类设置（主题与样式选择、偏移与
 * 字号、阈值、关键词、AI 接口配置等——不是开关）；集合逐
 * 项勾选（搜索隐藏卡片 / 首页条目 / 标签页、应用别名清单、
 * 锁屏槽位动作）；魔方自身外观设置（主题模式 / 悬浮底栏 /
 * 玻璃质感，在 app_settings 里，是应用设置不是功能开关）；
 * 耳机详情页的开关行是耳机本体实时控制（佩戴检测等），
 * 模块侧没有功能开关（Free4/XM4 的 AppConfig 无布尔项），
 * 不计。系统/应用根页上的总开关行与子页总开关是同一个
 * 开关，只计一次。
 */
private fun countFeatureSwitches(
    context: Context,
    shadeMaster: Boolean,
    quickgestureEnabled: Boolean,
    nighticonEnabled: Boolean,
): Pair<Int, Int> {
    var enabled = 0
    var total = 0
    fun add(value: Boolean) {
        total++
        if (value) enabled++
    }
    // 通知中心主题：总开关 + settings 偏好四键 + 设备中心退出返回
    val shadePrefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    add(shadeMaster)
    add(shadePrefs.getBoolean(ThemeStore.KEY_SHOW_BACKGROUND, false))
    add(shadePrefs.getBoolean(ThemeStore.KEY_SHOW_WIDGETS, false))
    add(shadePrefs.getBoolean(ThemeStore.KEY_HIDE_CARRIER, true))
    add(shadePrefs.getBoolean(ThemeStore.KEY_CARD_MODE, true))
    add(shadePrefs.getBoolean(ThemeStore.KEY_DEVICE_CENTER_BACK, true))
    // 快服务改向
    add(quickgestureEnabled)
    // 长按唤醒（镜像偏好与默认值与 NavConfig 一致）
    val navPrefs = context.getSharedPreferences("navwake_settings", Context.MODE_PRIVATE)
    add(navPrefs.getBoolean("redirect_enabled", true))
    add(navPrefs.getBoolean("tap_back_enabled", false))
    add(navPrefs.getBoolean("probe_mode", false))
    // 日夜图标
    add(nighticonEnabled)
    // 锁屏快捷面板
    add(Cfg.read(context, Cfg.K_MASTER))
    add(Cfg.read(context, Cfg.K_HIDE_STYLE))
    // 资源库增强 + 荣耀搜索（同一份 LpConfig）
    val lp = LpConfigStore.load(context)
    add(lp.topPullPanel)
    add(lp.rightEntry)
    add(lp.swipeUpSearchActive)
    add(lp.slideFromRight)
    add(lp.useRoot)
    add(lp.search.reqNoAd)
    add(lp.search.hideAi)
    add(lp.search.onlyLocal)
    add(lp.search.externalBrowser)
    // 掌盟净化
    add(PalmPrefs.bool(ModulePrefs.KEY_BLOCK_SPLASH_AD, ModulePrefs.DEFAULT_BLOCK_SPLASH_AD))
    add(PalmPrefs.bool(ModulePrefs.KEY_SLIM_HOME_MODULES, ModulePrefs.DEFAULT_SLIM_HOME_MODULES))
    add(PalmPrefs.bool(ModulePrefs.KEY_BLOCK_PROMO_DIALOG, ModulePrefs.DEFAULT_BLOCK_PROMO_DIALOG))
    add(PalmPrefs.bool(ModulePrefs.KEY_BLOCK_UPDATE_DIALOG, ModulePrefs.DEFAULT_BLOCK_UPDATE_DIALOG))
    add(PalmPrefs.bool(ModulePrefs.KEY_BLOCK_SHAKE, ModulePrefs.DEFAULT_BLOCK_SHAKE))
    add(PalmPrefs.bool(ModulePrefs.KEY_DEBUG_LOG, ModulePrefs.DEFAULT_DEBUG_LOG))
    add(PalmPrefs.bool(ModulePrefs.KEY_IMMERSIVE, ModulePrefs.DEFAULT_IMMERSIVE))
    // 小黑盒增强
    for (key in HEYBOX_SWITCH_KEYS) add(HeyboxSettingsStore.bool(context, key))
    // 书旗净化
    for (value in ShuqiConfig.readAll(context).values) add(value)
    // 输入法玻璃（双值开关按 onValue 计开）
    add(WgSettingsStore.bool(context, Config.ENABLE))
    add(WgSettingsStore.bool(context, Config.IME_WECHAT))
    add(WgSettingsStore.bool(context, Config.IME_DOUBAO))
    add(WgSettingsStore.bool(context, Config.SKIP))
    add(WgSettingsStore.bool(context, Config.EDGE))
    add(WgSettingsStore.bool(context, Config.SEARCH_FILL))
    add(WgSettingsStore.bool(context, Config.VOICE))
    add(WgSettingsStore.bool(context, Config.HONOR_HAPTIC))
    add(WgSettingsStore.bool(context, Config.DOUBAO_WE_FONT))
    add(WgSettingsStore.get(context, Config.KEY_STYLE) == "ios")
    add(WgSettingsStore.get(context, Config.LOGO) == "honor")
    // 内联填充
    add(InlineFillStore.enabled(context))
    return enabled to total
}

/** 写手势改向开关：改镜像偏好 + 落盘文件（保留已选的左右目标）。 */
private fun writeQuickgestureEnabled(context: Context, enabled: Boolean): Boolean {
    val prefs = context.getSharedPreferences("quickgesture_settings", Context.MODE_PRIVATE)
    val current = ConfigStore.readMirrorConfig(context)
    val next = current.copy(enabled = enabled)
    prefs.edit().putBoolean("enabled", enabled).apply()
    return ConfigWriter.writeConfig(context, next)
}
