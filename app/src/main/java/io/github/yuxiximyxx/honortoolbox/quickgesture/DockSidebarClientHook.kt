package io.github.yuxiximyxx.honortoolbox.quickgesture

import android.app.Application
import android.app.Instrumentation
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Process
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.yuxiximyxx.honortoolbox.BuildConfig
import java.io.File

/**
 * AI 侧边栏调出——SystemUI 客户端接法（v1.11.14，接法 C）。
 *
 * 为什么换通道（三轮广播实测判死后的定案）：
 * - 接法 B（快服务决策点广播给智慧多窗进程内的运行时
 *   接收器）在真机三轮零投递：2026-12-01 11:29 日志里
 *   广播 11:29:03 发出、智慧多窗进程 11:29:11 才新启
 *   （hook installed / receiver registered 都在手势之
 *   后）——手势那一刻该进程根本不在，运行时接收器又不
 *   拉活进程，广播必然落空；它平时是长期冻结/缓存态的
 *   系统组件，这不是参数能修的。
 * - 原生调用链（jadx + dexdump 双核，SystemUI
 *   classes.dex）：侧边条的宿主是 SystemUI 自家的
 *   navigationbar.hngesture.dock.NavDockBarController
 *   ——showDock() 里若静态字段 sDockService（类型
 *   com.hihonor.hndockbar.IDockAidlInterface，dex 原文
 *   字段名/方法名未混淆）存活就直接 connect(mNavId)，
 *   否则 bindServiceAsUser(Intent(动作
 *   "com.hihonor.hndockbar.IDockAidlInterface") +
 *   ComponentName(智慧多窗, DockMainService),
 *   BIND_AUTO_CREATE=1, UserHandle.CURRENT)，连接回调
 *   里置 sDockService 后立刻补呼。也就是说：原生客户
 *   端在 SystemUI 里、SystemUI 常驻不冻结、binder 绑定
 *   自带按需拉活目标进程，与广播的死活无关。
 *
 * 本接法：在 SystemUI 进程内注册同一个模块广播的接收
 * 器（快服务决策点改把广播定向发到 com.android
 * .systemui），收到后在后台线程里：
 * 1. 首选复用宿主自家连接：反射读 NavDockBarController
 *    .sDockService，binder 存活就调 connect(侧别码)——
 *    与原生侧边条内滑呼出走的是同一个代理、同一次
 *    transact 语义；
 * 2. 宿主代理不可用（侧边条功能没初始化过等）时按宿主
 *    原样自绑一份：同动作、同组件、AUTO_CREATE +
 *    Process.myUserHandle()（SystemUI 即系统用户，与
 *    宿主用的 CURRENT 等价），onServiceConnected 里按
 *    宿主回调的同款写法（queryLocalInterface 优先、
 *    否则 new Proxy 并置 mRemote——dexdump 已核 Proxy
 *    的 mRemote/connect 均为原文名）转出代理后补呼，
 *    绑定留着复用。
 * connect 是普通 AIDL 调用（宿主自己也在任意手势路径
 * 上直调），但它在宿主侧可能走 200ms 的 dismiss 睡眠，
 * 故一律放在本类后台 HandlerThread 上执行，不堵
 * SystemUI 主线程；全程无 Provider/文件类同步跨进程
 * 调用（红线）。每次尝试与结果都打 [DockSidebar] 日志
 * （触发源、走的哪条代理、connect 结果/异常）。
 *
 * 作用域：com.android.systemui 本就在工具箱作用域内
 * （通知中心主题等在用），本接法不新增任何作用域。
 * hndockbar 进程内的 [DockSidebarHook] 保留不动（抓
 * DockBinder 的诊断行仍有价值），只是不再有广播发它。
 *
 * v1.11.15 注册时机修正：v1.11.14 把接收器注册挂在
 * Application.onCreate 上，真机日志里 registered 与
 * FAILED 双双缺席——该回调在 SystemUI 里根本没被触
 * 发，接收器从未注册。改挂 Instrumentation
 * .callApplicationOnCreate（本仓已验通的注册挂法），
 * 并加 NavDockBarController 构造器补注册作保险，两
 * 条路幂等、谁先到谁注册。
 */
object DockSidebarClientHook {

    private const val SYSTEMUI_PACKAGE = "com.android.systemui"
    private const val NAV_DOCK_CONTROLLER =
        "com.android.systemui.navigationbar.hngesture.dock.NavDockBarController"
    private const val DOCK_INTERFACE = "com.hihonor.hndockbar.IDockAidlInterface"
    private const val DOCK_PROXY =
        "com.hihonor.hndockbar.IDockAidlInterface\$Stub\$Proxy"
    private const val DOCK_STUB =
        "com.hihonor.hndockbar.IDockAidlInterface\$Stub"
    private const val DOCK_SERVICE_ACTION =
        "com.hihonor.hndockbar.IDockAidlInterface"
    private const val DOCK_PACKAGE = "com.hihonor.hndockbar"
    private const val DOCK_MAIN_SERVICE =
        "com.hihonor.hndockbar.DockMainService"

    @Volatile
    private var receiverRegistered = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var hostClassLoader: ClassLoader? = null

    /** 自绑通道的代理与绑定状态（宿主 sDockService 不可用时才走）。 */
    @Volatile
    private var ownProxy: Any? = null

    @Volatile
    private var ownBindingInFlight = false

    /** 待补呼的侧别码（1=左/2=右，0=无待办）：绑定先行、呼出随后。 */
    @Volatile
    private var pendingShowCode = 0

    private val pendingLock = Any()

    private val slogLock = Any()

    @Volatile
    private var workerHandler: Handler? = null

    /** [DockSidebar] 日志：与 DockSidebarHook 同口径双通道（XposedBridge + 文件）。 */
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

    private fun worker(): Handler {
        workerHandler?.let { return it }
        synchronized(this) {
            workerHandler?.let { return it }
            val thread = HandlerThread("mc-dock-sidebar")
            thread.start()
            val handler = Handler(thread.looper)
            workerHandler = handler
            return handler
        }
    }

    private fun takePending(): Int = synchronized(pendingLock) {
        val code = pendingShowCode
        pendingShowCode = 0
        code
    }

    private fun binderAlive(proxy: Any): Boolean = try {
        val binder = XposedHelpers.callMethod(proxy, "asBinder") as? IBinder
        binder != null && binder.isBinderAlive && binder.pingBinder()
    } catch (t: Throwable) {
        false
    }

    private fun connectVia(proxy: Any, code: Int, via: String) {
        XposedHelpers.callMethod(proxy, "connect", code)
        slog("systemui client: connect($code) invoked (via=$via)")
    }

    /**
     * 读宿主自家代理：先按字段名 sDockService 取（dexdump
     * 已核原文名），取不到再按字段类型全扫一遍兜底。
     */
    private fun hostProxy(cl: ClassLoader): Any? {
        val controllerCls = XposedHelpers.findClass(NAV_DOCK_CONTROLLER, cl)
        try {
            val value = XposedHelpers.getStaticObjectField(controllerCls, "sDockService")
            if (value != null) return value
        } catch (t: Throwable) {
            slog(
                "systemui client: read sDockService by name failed: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        for (field in controllerCls.declaredFields) {
            if (!java.lang.reflect.Modifier.isStatic(field.modifiers)) continue
            if (field.type.name != DOCK_INTERFACE) continue
            field.isAccessible = true
            val value = field.get(null)
            if (value != null) return value
        }
        return null
    }

    /**
     * 转代理（v1.11.16 修正）：本地接口优先；否则走标准 AIDL
     * 路径 Stub.asInterface(binder)；最后兜底带 IBinder 的
     * Proxy 构造器（mRemote 由构造器自填）。旧写法无参构造
     * Proxy 真机抛 NoSuchMethodError——AIDL Proxy 只有带
     * IBinder 的构造器。
     */
    private fun asInterface(binder: IBinder, cl: ClassLoader): Any? {
        val local = binder.queryLocalInterface(DOCK_INTERFACE)
        if (local != null) {
            slog("systemui client: asInterface via queryLocalInterface")
            return local
        }
        try {
            val stubCls = XposedHelpers.findClass(DOCK_STUB, cl)
            val viaStub = XposedHelpers.callStaticMethod(stubCls, "asInterface", binder)
            if (viaStub != null) {
                slog("systemui client: asInterface via Stub.asInterface")
                return viaStub
            }
        } catch (t: Throwable) {
            slog(
                "systemui client: asInterface via Stub.asInterface FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        val proxyCls = XposedHelpers.findClass(DOCK_PROXY, cl)
        val proxy = XposedHelpers.newInstance(proxyCls, binder)
        slog("systemui client: asInterface via Proxy(IBinder) ctor")
        return proxy
    }

    /**
     * 失败自愈：onServiceConnected 抛错时绑定在框架层已建
     * 立，后续 bindService 不会再回调、状态楔死（v1.11.15
     * 真机后续日志全是 bind already in flight）。主动解绑
     * 一次，让下一次手势能重走完整绑定流程；解绑本身的异
     * 常（未注册等）吞掉。
     */
    private fun unbindOwnConnection(reason: String) {
        try {
            appContext?.unbindService(ownConnection)
            slog("systemui client: unbound wedged binding ($reason)")
        } catch (t: Throwable) {
            // ignore
        }
    }

    private val ownConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            slog("systemui client: own binding connected (binder=$binder)")
            try {
                if (binder == null) {
                    ownBindingInFlight = false
                    return
                }
                val cl = hostClassLoader
                if (cl == null) {
                    ownBindingInFlight = false
                    unbindOwnConnection("no classloader")
                    return
                }
                val proxy = asInterface(binder, cl)
                if (proxy == null) {
                    ownBindingInFlight = false
                    slog("systemui client: own binding asInterface returned null")
                    unbindOwnConnection("asInterface null")
                    return
                }
                ownProxy = proxy
                ownBindingInFlight = false
                val code = takePending()
                if (code != 0) {
                    worker().post {
                        try {
                            connectVia(proxy, code, "own binding (after bind)")
                        } catch (t: Throwable) {
                            slog(
                                "systemui client: connect after bind FAILED: " +
                                    "${t.javaClass.name}: ${t.message}"
                            )
                        }
                    }
                } else {
                    slog("systemui client: own binding ready, no pending show")
                }
            } catch (t: Throwable) {
                ownBindingInFlight = false
                slog(
                    "systemui client: own onServiceConnected FAILED: " +
                        "${t.javaClass.name}: ${t.message}"
                )
                unbindOwnConnection("onServiceConnected failed")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            slog("systemui client: own binding disconnected")
            ownProxy = null
        }

        override fun onBindingDied(name: ComponentName?) {
            slog("systemui client: own binding died")
            ownProxy = null
            ownBindingInFlight = false
        }

        override fun onNullBinding(name: ComponentName?) {
            slog("systemui client: own binding got null binder")
            ownBindingInFlight = false
        }
    }

    /** 后台线程执行：宿主代理优先、自家代理其次、都没有就发起自绑。 */
    private fun showDock(code: Int) {
        val cl = hostClassLoader
        if (cl == null) {
            slog("systemui client: showDock($code) aborted: no classloader")
            return
        }
        try {
            val host = hostProxy(cl)
            if (host != null && binderAlive(host)) {
                connectVia(host, code, "host sDockService")
                return
            }
            slog(
                "systemui client: host sDockService " +
                    (if (host == null) "is null" else "not alive") +
                    " -> fallback"
            )
        } catch (t: Throwable) {
            slog(
                "systemui client: host proxy path FAILED: " +
                    "${t.javaClass.name}: ${t.message} -> fallback"
            )
        }
        val own = ownProxy
        if (own != null && binderAlive(own)) {
            try {
                connectVia(own, code, "own binding")
            } catch (t: Throwable) {
                slog(
                    "systemui client: connect via own binding FAILED: " +
                        "${t.javaClass.name}: ${t.message}"
                )
            }
            return
        }
        requestOwnBind(code)
    }

    /** 按宿主 showDock() 的同款参数自绑 DockMainService（AUTO_CREATE 按需拉活目标进程）。 */
    private fun requestOwnBind(code: Int) {
        synchronized(pendingLock) { pendingShowCode = code }
        if (ownBindingInFlight) {
            slog("systemui client: bind already in flight, pending side updated")
            return
        }
        val ctx = appContext
        if (ctx == null) {
            slog("systemui client: bind skipped: no app context")
            return
        }
        ownBindingInFlight = true
        try {
            val intent = Intent(DOCK_SERVICE_ACTION).apply {
                component = ComponentName(DOCK_PACKAGE, DOCK_MAIN_SERVICE)
            }
            // flags=1 即 BIND_AUTO_CREATE，与宿主原文一致；
            // UserHandle 用 Process.myUserHandle()（SystemUI
            // 是系统用户，与宿主的 UserHandle.CURRENT 等价）。
            val bound = ctx.bindServiceAsUser(
                intent, ownConnection, 1, Process.myUserHandle()
            )
            slog("systemui client: bindServiceAsUser sent (result=$bound)")
            if (!bound) {
                ownBindingInFlight = false
                takePending()
            }
        } catch (t: Throwable) {
            ownBindingInFlight = false
            takePending()
            slog(
                "systemui client: bindServiceAsUser FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
    }

    /**
     * 注册广播接收器（幂等：两条注册路径谁先到都只注册
     * 一次）。注册用的 Context 同时存作 appContext 供自
     * 绑通道使用。
     */
    private fun registerReceiver(context: Context, via: String) {
        if (receiverRegistered) return
        synchronized(this) {
            if (receiverRegistered) return
            try {
                appContext = context.applicationContext ?: context
                val filter = IntentFilter(QuickGestureHook.SIDEBAR_ACTION)
                context.registerReceiver(
                    receiver, filter, null, null,
                    Context.RECEIVER_EXPORTED,
                )
                receiverRegistered = true
                slog("systemui client: receiver registered (via=$via)")
            } catch (t: Throwable) {
                slog(
                    "systemui client: receiver register FAILED (via=$via): " +
                        "${t.javaClass.name}: ${t.message}"
                )
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // 第一行留痕：投递到没到与逻辑走没走分开看。
            val side = intent?.getStringExtra(QuickGestureHook.SIDEBAR_EXTRA_SIDE)
            slog("systemui client: broadcast received side=$side")
            val code = if (side == GestureConfig.SIDE_RIGHT) 2 else 1
            worker().post {
                try {
                    showDock(code)
                } catch (t: Throwable) {
                    slog(
                        "systemui client: showDock($code) FAILED: " +
                            "${t.javaClass.name}: ${t.message}"
                    )
                }
            }
        }
    }

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != SYSTEMUI_PACKAGE) return
        if (lpparam.processName != SYSTEMUI_PACKAGE) {
            // 只装主进程：子进程里的接收器只会造成重复呼出。
            return
        }
        hostClassLoader = lpparam.classLoader
        // 定音行：模块被加载进 SystemUI 主进程时必出现。
        slog("client hook installed in $SYSTEMUI_PACKAGE")
        // 注册路径一（主）：Instrumentation.callApplicationOnCreate。
        // v1.11.14 挂的 Application.onCreate 在 SystemUI 里从未
        // 触发（真机日志 registered/FAILED 双双缺席、接收器从未
        // 注册），改挂仓内验通的这条（LibraryPlus 在桌面/搜索
        // 都靠它稳定注册）。
        try {
            XposedHelpers.findAndHookMethod(
                Instrumentation::class.java, "callApplicationOnCreate",
                Application::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            if (receiverRegistered) return
                            val app = param.args.getOrNull(0) as? Application
                                ?: return
                            registerReceiver(app, "instrumentation")
                        } catch (t: Throwable) {
                            slog(
                                "systemui client: callApplicationOnCreate " +
                                    "callback FAILED: ${t.javaClass.name}: " +
                                    "${t.message}"
                            )
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            slog(
                "systemui client: Instrumentation hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        // 注册路径二（保险）：NavDockBarController 构造时若还没
        // 注册，用当时能拿到的 Context 补注册一次。构造器签名
        // 经 jadx 核实为无参（GestureNavManager 处 new 后由构
        // 造体/管理器赋 mContext），故 hookAllConstructors 全
        // 覆盖，Context 依次从构造入参、实例 mContext 字段、
        // mGestureNavManager 的 mContext 里找。
        try {
            val controllerCls =
                XposedHelpers.findClass(NAV_DOCK_CONTROLLER, lpparam.classLoader)
            XposedBridge.hookAllConstructors(
                controllerCls,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            if (receiverRegistered) return
                            val ctx = param.args
                                .firstOrNull { it is Context } as? Context
                                ?: XposedHelpers.getObjectField(
                                    param.thisObject, "mContext"
                                ) as? Context
                                ?: (XposedHelpers.getObjectField(
                                    param.thisObject, "mGestureNavManager"
                                )?.let {
                                    XposedHelpers.getObjectField(
                                        it, "mContext"
                                    )
                                } as? Context)
                            if (ctx != null) {
                                registerReceiver(ctx, "controller-ctor")
                            } else {
                                slog(
                                    "systemui client: controller ctor: " +
                                        "no context available yet"
                                )
                            }
                        } catch (t: Throwable) {
                            slog(
                                "systemui client: controller ctor " +
                                    "callback FAILED: ${t.javaClass.name}: " +
                                    "${t.message}"
                            )
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            slog(
                "systemui client: controller ctor hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        slog(
            "systemui client: hooks installed (module " +
                "${BuildConfig.VERSION_NAME})"
        )
    }
}
