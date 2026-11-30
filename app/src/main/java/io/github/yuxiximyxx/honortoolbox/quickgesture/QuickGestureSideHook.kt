package io.github.yuxiximyxx.honortoolbox.quickgesture

import android.content.Intent
import android.content.res.Resources
import android.view.MotionEvent
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 侧别截获（v1.11.10）：在桌面进程里给「拉起快服务」的手势
 * Intent 塞侧别 extra（mc_side=left/right），供快服务决策点
 * 按左右分设目标。
 *
 * 为什么必须在这一层拿：快服务侧三路定案均无侧别——拉起
 * 快服务的 Intent extras 只有 from_tag/jump_source/
 * jump_destination 等渠道字段（servicecenter-probe jadx
 * 核过），AIDL IControlCenterGesture 的触摸流只有 Y 向
 * 进度，LauncherScrollProvider 也不带。侧别只存在于手势
 * 的物理起点：底角斜滑从左下角或右下角起手，触摸必经
 * 桌面进程的输入分发。
 *
 * 信号采集两处（任一命中即可，后写覆盖）：
 * - InputEventReceiver.dispatchInputEvent：进程级入口，
 *   桌面窗口与手势监视器的事件都从这个基类方法过（原生
 *   侧入口、子类不覆写此方法，只覆写 onInputEvent）；
 * - Activity.dispatchTouchEvent：桌面窗口路径的保底。
 * 两处都只记最近一次 ACTION_DOWN 的 rawX/rawY 与时刻。
 *
 * 打标点：Instrumentation.execStartActivity（桌面进程内
 * 一切 startActivity 的必经之路），目标组件是快服务
 * LauncherActivity 且 from_tag=LauncherScroll 时，按最近
 * DOWN 的 X 在左/右半屏判定侧别并 putExtra。新鲜度窗口
 * 3s：无新鲜 DOWN 时不打标（决策点回退左侧并记日志），
 * 绝不凭旧触摸误判。每次打标/放弃都写 [QuickGesture]
 * diag，真机首验左右各滑一次即可对照核对。
 * 全部异常吞掉，绝不影响桌面本职。
 */
object QuickGestureSideHook {

    private const val LAUNCHER_PACKAGE = "com.hihonor.android.launcher"
    private const val SC_PACKAGE = "com.hihonor.servicecenter"
    private const val SC_ACTIVITY =
        "com.hihonor.servicecardcenter.activity.LauncherActivity"
    private const val FROM_TAG_GESTURE = "LauncherScroll"

    /** DOWN 记录的新鲜度窗口：手势从起到拉起快服务远短于此。 */
    private const val FRESH_MS = 3_000L

    @Volatile
    private var lastDownX = -1f

    @Volatile
    private var lastDownY = -1f

    @Volatile
    private var lastDownAtMs = 0L

    private fun recordDown(event: MotionEvent) {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return
        lastDownX = event.rawX
        lastDownY = event.rawY
        lastDownAtMs = System.currentTimeMillis()
    }

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != LAUNCHER_PACKAGE) return
        val cl = lpparam.classLoader
        try {
            val ier = XposedHelpers.findClass("android.view.InputEventReceiver", cl)
            XposedBridge.hookAllMethods(
                ier, "dispatchInputEvent",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val ev = param.args.firstOrNull { it is MotionEvent }
                                as? MotionEvent ?: return
                            recordDown(ev)
                        } catch (t: Throwable) {
                            // 采集失败不影响桌面
                        }
                    }
                },
            )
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
                            recordDown(ev)
                        } catch (t: Throwable) {
                            // 采集失败不影响桌面
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "side: Activity.dispatchTouchEvent hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
        try {
            val instr = XposedHelpers.findClass("android.app.Instrumentation", cl)
            XposedBridge.hookAllMethods(
                instr, "execStartActivity",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            tagIntent(param)
                        } catch (t: Throwable) {
                            QuickGestureHook.diag(
                                "side: tag error: ${t.javaClass.name}: ${t.message}"
                            )
                        }
                    }
                },
            )
            QuickGestureHook.diag(
                "side: installed in $LAUNCHER_PACKAGE " +
                    "(touch capture + execStartActivity tagger)"
            )
        } catch (t: Throwable) {
            QuickGestureHook.diag(
                "side: Instrumentation hook FAILED: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
    }

    /** 命中快服务手势 Intent 时按最近 DOWN 的 X 打侧别标。 */
    private fun tagIntent(param: XC_MethodHook.MethodHookParam) {
        val intent = param.args.firstOrNull { it is Intent } as? Intent ?: return
        val comp = intent.component ?: return
        if (comp.packageName != SC_PACKAGE || comp.className != SC_ACTIVITY) return
        if (intent.getStringExtra("from_tag") != FROM_TAG_GESTURE) return
        if (intent.hasExtra(QuickGestureHook.EXTRA_SIDE)) return
        val metrics = Resources.getSystem().displayMetrics
        val age = System.currentTimeMillis() - lastDownAtMs
        if (lastDownAtMs == 0L || age > FRESH_MS || metrics.widthPixels <= 0) {
            QuickGestureHook.diag(
                "side: LauncherScroll intent but no fresh DOWN " +
                    "(age=${age}ms) -> untagged"
            )
            return
        }
        val side = if (lastDownX * 2 < metrics.widthPixels) {
            GestureConfig.SIDE_LEFT
        } else {
            GestureConfig.SIDE_RIGHT
        }
        intent.putExtra(QuickGestureHook.EXTRA_SIDE, side)
        QuickGestureHook.diag(
            "side: tagged mc_side=$side (downX=${lastDownX.toInt()} " +
                "downY=${lastDownY.toInt()} w=${metrics.widthPixels} " +
                "h=${metrics.heightPixels} age=${age}ms)"
        )
    }
}
