package io.github.yuxiximyxx.honortoolbox.quickgesture

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.view.MotionEvent
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 侧别传递（v1.11.11 改走模块自有广播）：桌面进程采集底角
 * 斜滑的起始 DOWN，判定左右后立刻发广播
 * [QuickGestureHook.GESTURE_SIDE_ACTION] 给快服务进程，
 * 由其决策点的接收器缓存最近侧别（3s 新鲜度）。
 *
 * 为什么换通道：v1.11.10 的打标法（hook 桌面进程的
 * Instrumentation.execStartActivity、命中拉起快服务的
 * Intent 时塞 mc_side extra）真机全程未命中——全部决策
 * 日志都是 side=unknown->left (mc_side=null)、桌面侧
 * tagged 行零条：拉起 LauncherActivity 的调用不经桌面
 * 进程的 execStartActivity（大概率走 ATMS 直达或
 * startActivityForResult 变体之外的路径），那条路就此
 * 放弃。快服务侧三路无侧别（Intent extras / AIDL 触摸
 * 流 / Provider）的旧定案不变，侧别只存在于手势的物理
 * 起点、必经桌面输入分发，故仍在这一层采集，只换传递
 * 方式：广播是异步投递，不新增任何同步跨进程调用
 * （v1.11.0 红线）。
 *
 * 触发口径：每次「底角区域 DOWN」就发一条（底角 DOWN
 * 本就稀少、广播很轻）。底角区域 = DOWN 落在屏幕底部
 * 15% 条带内、且横向在左 35% 或右 35% 内——底角斜滑的
 * 起手必在此处；普通底部点击（如 Dock 图标）即便误发，
 * 也只会刷新快服务侧的侧别缓存，而缓存只被 3s 内的
 * 手势决策消费，误判窗口可忽略。非底角 DOWN 直接忽略。
 *
 * 采集点仍是两路（任一命中即可）：
 * - InputEventReceiver.dispatchInputEvent：进程级入口，
 *   桌面窗口与手势监视器的事件都从这个基类方法过；
 * - Activity.dispatchTouchEvent：桌面窗口路径的保底，
 *   顺带提供 Context 兜底。
 * 发送用 Context 优先取 ActivityThread.currentApplication
 * （反射，与 QuickGestureHook.hostContext 同法），取到后
 * 缓存。每次发送/失败都写 [QuickGesture] diag，真机左右
 * 各滑一次即可对照核对。全部异常吞掉，绝不影响桌面。
 */
object QuickGestureSideHook {

    private const val LAUNCHER_PACKAGE = "com.hihonor.android.launcher"

    /** 底角区域：底部条带占屏高比例（DOWN 的 Y 须落在此条带内）。 */
    private const val BOTTOM_FRACTION = 0.15f

    /** 底角区域：左右各占屏宽比例（DOWN 的 X 须落在左段或右段内）。 */
    private const val SIDE_FRACTION = 0.35f

    @Volatile
    private var cachedContext: Context? = null

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != LAUNCHER_PACKAGE) return
        val cl = lpparam.classLoader
        var captureOk = false
        try {
            val ier = XposedHelpers.findClass("android.view.InputEventReceiver", cl)
            XposedBridge.hookAllMethods(
                ier, "dispatchInputEvent",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val ev = param.args.firstOrNull { it is MotionEvent }
                                as? MotionEvent ?: return
                            onDown(ev, null)
                        } catch (t: Throwable) {
                            // 采集失败不影响桌面
                        }
                    }
                },
            )
            captureOk = true
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "side: InputEventReceiver hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        try {
            XposedHelpers.findAndHookMethod(
                "android.app.Activity", cl, "dispatchTouchEvent",
                MotionEvent::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val ev = param.args.getOrNull(0) as? MotionEvent
                                ?: return
                            onDown(ev, param.thisObject as? Context)
                        } catch (t: Throwable) {
                            // 采集失败不影响桌面
                        }
                    }
                },
            )
            captureOk = true
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "side: Activity.dispatchTouchEvent hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        if (captureOk) {
            QuickGestureHook.diag("side hook installed in launcher")
        }
    }

    /** DOWN 落入底角区域时判定左右并广播给快服务进程。 */
    private fun onDown(event: MotionEvent, fallbackCtx: Context?) {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return
        val metrics = Resources.getSystem().displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        if (w <= 0 || h <= 0) return
        val x = event.rawX
        val y = event.rawY
        if (y < h * (1f - BOTTOM_FRACTION)) return
        val side = when {
            x <= w * SIDE_FRACTION -> GestureConfig.SIDE_LEFT
            x >= w * (1f - SIDE_FRACTION) -> GestureConfig.SIDE_RIGHT
            else -> return
        }
        val ctx = resolveContext(fallbackCtx)
        if (ctx == null) {
            QuickGestureHook.diag(
                "side: corner DOWN ($side) but no context for broadcast"
            )
            return
        }
        try {
            val intent = Intent(QuickGestureHook.GESTURE_SIDE_ACTION).apply {
                setPackage(QuickGestureHook.TARGET_PACKAGE)
                putExtra(QuickGestureHook.GESTURE_SIDE_EXTRA_SIDE, side)
                putExtra(
                    QuickGestureHook.GESTURE_SIDE_EXTRA_TS,
                    System.currentTimeMillis(),
                )
            }
            ctx.sendBroadcast(intent)
            QuickGestureHook.diag(
                "side: broadcast sent side=$side " +
                    "(downX=${x.toInt()} downY=${y.toInt()} w=$w h=$h)"
            )
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "side: broadcast FAILED: ${t.javaClass.name}: ${t.message}"
            )
        }
    }

    /** 发送广播用的 Context：优先 ActivityThread 的 Application，取到后缓存。 */
    private fun resolveContext(fallback: Context?): Context? {
        cachedContext?.let { return it }
        if (fallback != null) {
            val app = fallback.applicationContext ?: fallback
            cachedContext = app
            return app
        }
        return try {
            val clazz = Class.forName("android.app.ActivityThread")
            val app = clazz.getMethod("currentApplication").invoke(null) as? Context
            val ctx = app?.applicationContext ?: app
            if (ctx != null) cachedContext = ctx
            ctx
        } catch (t: Throwable) {
            null
        }
    }
}
