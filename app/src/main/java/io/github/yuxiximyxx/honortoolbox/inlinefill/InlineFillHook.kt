package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.app.Application
import android.content.Context
import com.mugua.keyfill.AutofillModule
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * 内联填充入口（v1.11.0 合入 KeyFill + WeTypeInline 渲染层）：
 * 由 ToolboxHook 按宿主分发到这里，分两侧——
 *
 * - 系统框架（宿主 "android"，system_server）：[installSystem]
 *   无条件装闸门翻转（InputMethodInfo 构造器按登记表翻
 *   mInlineSuggestionsEnabled）、样式替换与渲染服务重定向
 *   （com.mugua.keyfill.AutofillModule.installSystemServer），
 *   照原版 KeyFill 形态：系统侧不做任何总开关门控——
 *   v1.11.0 曾在安装期与闸门拦截体内同步读配置 Provider，
 *   system_server 启动早期 AMS/Provider 未就绪，同步 binder
 *   调用堵死主线程、软重启必现「用户界面无响应」（v1.11.1
 *   修复定案）。总开关只管输入法侧：闸门只是给登记输入法
 *   置一个布尔字段，没有输入法侧接线就不会有建议出现，
 *   常开无害。
 * - 输入法进程：[installIme] 先按进程名认领登记表里的目标
 *   （微信是 :hld 进程、其余是主进程），再照输入法玻璃的
 *   范式挂 Application.onCreate，拉快照做总开关门控，
 *   通过才装注入接线与呈现 hook（AutofillModule.installInIme）。
 *   与输入法玻璃（WetypeGlassHook）在微信/豆包进程里并行
 *   安装，两边 hook 的方法不重叠、代码路径不合并。
 */
object InlineFillHook {

    fun installSystem(lpparam: XC_LoadPackage.LoadPackageParam) {
        // 无条件安装（原版形态）：这里绝不能碰 ContentProvider——
        // handleLoadPackage("android") 在系统启动极早期执行，
        // 同步 binder 调用会堵死 system_server 主线程。
        AutofillModule().installSystemServer(lpparam.classLoader)
    }

    fun installIme(lpparam: XC_LoadPackage.LoadPackageParam) {
        applyHiddenApiBypass()
        val module = AutofillModule()
        if (!module.claimProcess(lpparam.processName)) return
        XposedHelpers.findAndHookMethod(
            Application::class.java,
            "onCreate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val app = param.thisObject as? Context ?: return
                    if (!InlineFillGate.enabled(app)) return
                    runCatching { module.installInIme(lpparam.classLoader) }
                }
            },
        )
    }

    /**
     * 隐藏 API 豁免（v1.11.3-blurtest 试验）：候选栏两端渐变
     * 模糊要反射调用 @hide 的 SurfaceControl.Transaction
     * .setBackgroundBlurRadius（公开 SDK 没有、直接调用编译
     * 不过），先在输入法进程内用 HiddenApiBypass 全量豁免
     * 放行。只在本进程生效、不外溢；成败各打一行
     * XposedBridge.log（进 LSPosed 导出，真机定案用）。
     */
    private fun applyHiddenApiBypass() {
        try {
            if (HiddenApiBypass.addHiddenApiExemptions("")) {
                XposedBridge.log("Inline blur: hiddenapi bypass applied")
            } else {
                XposedBridge.log(
                    "Inline blur: hiddenapi bypass FAILED:" +
                        " addHiddenApiExemptions returned false",
                )
            }
        } catch (t: Throwable) {
            XposedBridge.log(
                "Inline blur: hiddenapi bypass FAILED: " +
                    t.javaClass.simpleName + ": " + t.message,
            )
        }
    }
}
