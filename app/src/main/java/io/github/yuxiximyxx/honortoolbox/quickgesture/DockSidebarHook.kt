package io.github.yuxiximyxx.honortoolbox.quickgesture

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.yuxiximyxx.honortoolbox.BuildConfig
import java.io.File

/**
 * AI 侧边栏调出（v1.11.10，接法 B）：在智慧多窗
 * com.hihonor.hndockbar 进程内抓宿主自家的 DockBinder
 * 实例并注册模块广播接收器；快服务决策点发广播（异步
 * 投递、无任何同步跨进程调用）后，这里调宿主自家 AIDL
 * 实现 connect(side) 呼出侧边栏。
 *
 * jadx 定案（hndockbar 17.26.9.321）：
 * - 显示入口是 IDockAidlInterface.connect(int)：DockBinder
 *   .connectDock 里 1=左（setRightCallOut(false)）、2=右
 *   （setRightCallOut(true)），随后走 FloatWindowCreate
 *   Operation 全套宿主显示逻辑（含隐私弹窗、悬浮窗权限
 *   检查、同侧重复呼出直接返回）；connectWithBundle 按
 *   rect.left 与屏宽/2 的比较映射 1/2，互为印证。竖直
 *   位置不由该 API 决定（宿主内部状态，与系统自身手势
 *   呼出的落点一致），无需写任何锚点存储。
 * - 外部接法 A 不成立：DockMainService 虽 exported，但
 *   被权限 com.hihonor.hndockbar.permission.START_DOCKMAIN
 *   （protectionLevel=signatureOrSystem）把门；进程内另
 *   有调试广播 com.hihonor.hndockbar.action.START_DOCK，
 *   其接收器要求发送方持有权限 …permission.START_DOCK
 *   ——该权限未在本包清单定义（只有 uses-permission），
 *   且调试路径根本不设侧别（不调 setRightCallOut）。
 * - DockBinder 在 DockMainService.onCreate 里构造
 *   （mDockBinder = new DockBinder(...)），构造器 hook
 *   即可稳定抓到实例。
 *
 * 接收器注册时机（v1.11.12 前移）：原先挂在
 * DockMainService.onCreate 之后——2026-12-01 03:05 日志
 * 定案：作用域已生效（[DockSidebar] hook installed 在
 * 03:03:04 出现）、进程活着，但该次启动后 DockMainService
 * 根本没被创建（DockBinder captured 与注册行全无），广播
 * 无人接收、快服务侧改向扑空。改挂宿主 Application
 * .onCreate（基类方法，子类覆写必调 super）：进程一起来
 * 就注册，与服务是否被拉起无关。收到广播时若实例还没
 * 抓到，用宿主 context startService 拉起 DockMainService
 * （同进程启自家服务、异步），并在约 2 秒内分几次重试
 * 等实例出现，抓到立刻 connect；实例若在构造器 hook 里
 * 先到，同一条待办也会被当场消费（takePending 防双呼）。
 *
 * 接收器注册口径：宿主 targetSdk 36，运行时接收器必须
 * 带 flags；发送方是快服务进程（异 uid），用
 * RECEIVER_EXPORTED(2)，与宿主自家接收器的注册一致。
 * 广播只带侧别字符串，任何应用都能伪造发送——最坏效
 * 果是侧边栏被呼出一次，无敏感面，可接受。
 * 全部异常吞掉，只写 [DockSidebar] / [QuickGesture] diag。
 *
 * v1.11.14 起广播改道：快服务决策点改把 SHOW_SIDEBAR
 * 发往 SystemUI 的 DockSidebarClientHook（接法 C，借
 * 宿主自家 AIDL 代理呼出），本类的接收器不再有发送方、
 * 事实休眠；保留安装是因为 DockBinder captured 等定音
 * 行仍是判断智慧多窗进程状态的诊断信号，且哪天要恢复
 * 进程内接法时发送端改回定向包即可。
 */
object DockSidebarHook {

    private const val TARGET_PACKAGE = "com.hihonor.hndockbar"
    private const val DOCK_BINDER = "com.hihonor.hndockbar.aidl.DockBinder"
    private const val DOCK_MAIN_SERVICE = "com.hihonor.hndockbar.DockMainService"
    private const val DOCK_VIEW_MODEL = "com.hihonor.hndockbar.dock.DockViewModel"
    private const val POWER_KIT_SERVICE =
        "com.hihonor.hndockbar.dock.notify.PowerKitService"

    @Volatile
    private var dockBinder: Any? = null

    @Volatile
    private var receiverRegistered = false

    /** 待呼出的侧别码（1=左/2=右，0=无待办）：广播先到、实例未到时暂存。 */
    @Volatile
    private var pendingShowCode = 0

    @Volatile
    private var kickInFlight = false

    private val pendingLock = Any()

    private val slogLock = Any()

    /**
     * [DockSidebar] 专用日志（v1.11.11 补可观测性）：
     * XposedBridge.log + quickgesture.log 文件双通道，前缀
     * 独立成 [DockSidebar]，与 [QuickGesture] 的 diag 分开
     * 计数。v1.11.10 真机时 hndockbar 进程里工具箱零日志
     * 行——到底是作用域没勾（模块根本没加载）还是 hook
     * 装了没生效无从分辨；本版在 install 入口、抓到
     * DockBinder、注册接收器三处各打一行定音，下次导出
     * 日志一眼定案。
     */
    private fun slog(message: String) {
        try {
            XposedBridge.log("[DockSidebar] $message")
        } catch (t: Throwable) {
            // ignore
        }
        val line = "${System.currentTimeMillis()} [DockSidebar] $message\n"
        synchronized(slogLock) {
            for (path in listOf(
                "/sdcard/Download/HonorToolbox/quickgesture.log",
                "/sdcard/Download/quickgesture_probe.log",
            )) {
                try {
                    val file = File(path)
                    file.parentFile?.mkdirs()
                    file.appendText(line)
                } catch (t: Throwable) {
                    // 写失败不影响 hook
                }
            }
        }
    }

    /** 取走待办侧别码（取到即清零，保证只被一条路径消费）。 */
    private fun takePending(): Int = synchronized(pendingLock) {
        val code = pendingShowCode
        pendingShowCode = 0
        code
    }

    private fun connectNow(binder: Any, code: Int, via: String) {
        XposedHelpers.callMethod(binder, "connect", code)
        slog("connect($code) invoked (via=$via)")
        QuickGestureHook.diag("sidebar: connect($code) invoked (via=$via)")
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // 第一行就留痕（v1.11.13）：「投递到没到」与「逻辑
            // 走没走」从此可分辨——此前 onReceive 前段无日志，
            // 2026-12-01 10:51 四发四空时无法区分没投递还是
            // 进了 onReceive 没走通。
            slog(
                "broadcast received side=" +
                    intent?.getStringExtra(QuickGestureHook.SIDEBAR_EXTRA_SIDE)
            )
            try {
                val side = intent?.getStringExtra(QuickGestureHook.SIDEBAR_EXTRA_SIDE)
                val code = if (side == GestureConfig.SIDE_RIGHT) 2 else 1
                val binder = dockBinder
                if (binder != null) {
                    connectNow(binder, code, "direct")
                    return
                }
                // 实例还没抓到（DockMainService 这次启动后还没被
                // 创建）：暂存待办，拉起宿主自家服务并重试等实例。
                slog(
                    "show requested side=$side but DockBinder " +
                        "not captured yet -> kick service + retry"
                )
                QuickGestureHook.diag(
                    "sidebar: show requested side=$side but " +
                        "DockBinder not captured yet -> kick service + retry"
                )
                synchronized(pendingLock) { pendingShowCode = code }
                kickAndRetry(context)
            } catch (t: Throwable) {
                QuickGestureHook.diag(
                    "sidebar: onReceive error: ${t.javaClass.name}: ${t.message}"
                )
            }
        }
    }

    /**
     * 拉起 DockMainService 并在约 2 秒内分几次重试：实例
     * 出现（重试命中或构造器 hook 先消费待办）即 connect，
     * 到点仍无实例则放弃并留痕。全程异步：startService 是
     * 宿主进程内启自家服务、重试走 Handler 投递，不做任何
     * 同步跨进程调用。
     */
    private fun kickAndRetry(context: Context?) {
        if (kickInFlight) {
            slog("kick already in flight, pending side updated")
            return
        }
        kickInFlight = true
        try {
            val ctx = context
            if (ctx == null) {
                slog("kick service skipped: no context")
            } else {
                val intent = Intent().setClassName(TARGET_PACKAGE, DOCK_MAIN_SERVICE)
                ctx.startService(intent)
                slog("kick service: startService DockMainService sent")
            }
        } catch (t: Throwable) {
            slog(
                "kick service FAILED: ${t.javaClass.name}: ${t.message}"
            )
        }
        val handler = Handler(Looper.getMainLooper())
        val delays = longArrayOf(300L, 500L, 600L, 600L)
        fun attempt(index: Int) {
            val binder = dockBinder
            if (binder != null) {
                val code = takePending()
                kickInFlight = false
                if (code != 0) {
                    try {
                        connectNow(binder, code, "retry#${index + 1}")
                    } catch (t: Throwable) {
                        slog(
                            "connect after kick FAILED: " +
                                "${t.javaClass.name}: ${t.message}"
                        )
                    }
                } else {
                    slog("retry#${index + 1}: binder ready, pending already consumed")
                }
                return
            }
            if (index >= delays.size - 1) {
                takePending()
                kickInFlight = false
                slog("gave up no binder (retried ${delays.size} times in ~2s)")
                QuickGestureHook.diag("sidebar: gave up no binder")
                return
            }
            handler.postDelayed({ attempt(index + 1) }, delays[index + 1])
        }
        handler.postDelayed({ attempt(0) }, delays[0])
    }

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PACKAGE) return
        // 定音行前置：只要模块被加载进本进程，这行必出现；
        // 它缺席即证明作用域未生效、hook 根本没装。
        slog("hook installed in $TARGET_PACKAGE")
        val cl = lpparam.classLoader
        try {
            val viewModelCls = XposedHelpers.findClass(DOCK_VIEW_MODEL, cl)
            val powerKitCls = XposedHelpers.findClass(POWER_KIT_SERVICE, cl)
            XposedHelpers.findAndHookConstructor(
                DOCK_BINDER, cl, viewModelCls, Context::class.java, powerKitCls,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        dockBinder = param.thisObject
                        slog("DockBinder captured: ${param.thisObject}")
                        QuickGestureHook.diag("sidebar: DockBinder captured")
                        // 广播先到、实例刚到：当场消费待办，不等重试轮次。
                        val code = takePending()
                        if (code != 0) {
                            try {
                                connectNow(param.thisObject, code, "binder-captured")
                            } catch (t: Throwable) {
                                slog(
                                    "connect on capture FAILED: " +
                                        "${t.javaClass.name}: ${t.message}"
                                )
                            }
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "sidebar: DockBinder ctor hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        try {
            // 接收器注册前移到宿主 Application.onCreate（挂基类
            // 方法：宿主 Application 子类覆写时必调 super，本钩子
            // 必触发；与 QuickGestureHook 侧别接收器的注册同法）。
            // 进程一起来就注册，不再等 DockMainService 被创建。
            XposedHelpers.findAndHookMethod(
                Application::class.java, "onCreate",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            if (receiverRegistered) return
                            val app = param.thisObject as? Application ?: return
                            val filter = IntentFilter(QuickGestureHook.SIDEBAR_ACTION)
                            app.registerReceiver(
                                receiver, filter, null, null,
                                Context.RECEIVER_EXPORTED,
                            )
                            receiverRegistered = true
                            slog("receiver registered")
                            QuickGestureHook.diag(
                                "sidebar: receiver registered (Application.onCreate)"
                            )
                        } catch (t: Throwable) {
                            slog(
                                "receiver register FAILED: " +
                                    "${t.javaClass.name}: ${t.message}"
                            )
                            QuickGestureHook.diag(
                                "sidebar: register receiver FAILED: " +
                                    "${t.javaClass.name}: ${t.message}"
                            )
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "sidebar: Application.onCreate hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        QuickGestureHook.diag(
            "sidebar: hooks installed in $TARGET_PACKAGE " +
                "(module ${BuildConfig.VERSION_NAME})"
        )
    }
}
