package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.app.Application
import android.content.Context
import com.mugua.keyfill.AutofillModule
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 内联填充入口（v1.11.0 合入 KeyFill + WeTypeInline 渲染层）：
 * 由 ToolboxHook 按宿主分发到这里，分两侧——
 *
 * - 系统框架（宿主 "android"，system_server）：[installSystem]
 *   装闸门翻转（InputMethodInfo 构造器按登记表翻
 *   mInlineSuggestionsEnabled）、样式替换与渲染服务重定向
 *   （com.mugua.keyfill.AutofillModule.installSystemServer）。
 *   门控：先经 ActivityThread 取系统 Context 拉配置快照，
 *   明确读到「关」就不装；读不到（系统刚起、Provider 还
 *   不可达）按默认开装，闸门翻转的拦截体内再经
 *   [InlineFillGate.enabledNow] 现读兜底。
 * - 输入法进程：[installIme] 先按进程名认领登记表里的目标
 *   （微信是 :hld 进程、其余是主进程），再照输入法玻璃的
 *   范式挂 Application.onCreate，拉快照做总开关门控，
 *   通过才装注入接线与呈现 hook（AutofillModule.installInIme）。
 *   与输入法玻璃（WetypeGlassHook）在微信/豆包进程里并行
 *   安装，两边 hook 的方法不重叠、代码路径不合并。
 */
object InlineFillHook {

    fun installSystem(lpparam: XC_LoadPackage.LoadPackageParam) {
        val ctx = systemContext(lpparam.classLoader)
        if (ctx != null) {
            InlineFillGate.hookContext = ctx
            if (InlineFillGate.readExplicit(ctx) == false) return
        }
        val module = AutofillModule()
        module.setGate { InlineFillGate.enabledNow() }
        module.installSystemServer(lpparam.classLoader)
    }

    fun installIme(lpparam: XC_LoadPackage.LoadPackageParam) {
        val module = AutofillModule()
        if (!module.claimProcess(lpparam.processName)) return
        XposedHelpers.findAndHookMethod(
            Application::class.java,
            "onCreate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val app = param.thisObject as? Context ?: return
                    InlineFillGate.hookContext = app
                    if (!InlineFillGate.enabled(app)) return
                    runCatching { module.installInIme(lpparam.classLoader) }
                }
            },
        )
    }

    /** system_server 的系统 Context（ActivityThread.systemMain 已建好）。 */
    private fun systemContext(loader: ClassLoader): Context? {
        return runCatching {
            val activityThread = XposedHelpers.findClass("android.app.ActivityThread", loader)
            val thread = XposedHelpers.callStaticMethod(activityThread, "currentActivityThread")
                ?: return@runCatching null
            XposedHelpers.callMethod(thread, "getSystemContext") as? Context
        }.getOrNull()
    }
}
