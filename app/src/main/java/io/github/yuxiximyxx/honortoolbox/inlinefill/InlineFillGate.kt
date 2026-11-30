package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.content.Context
import android.os.Bundle

/**
 * hook 侧的总开关读取（经 [InlineFillConfigProvider] 直供）：
 * - [readExplicit]：读到明确值才返回 Boolean，拉不到快照
 *   返回 null——安装期用它做「明确关才不装」的判定；
 * - [enabled]：快照缺失/读取失败一律按默认开（与输入法
 *   玻璃 WetypeGlassHook 的回落口径一致）。
 *
 * 系统框架侧的闸门翻转拦截体内经 [enabledNow] 现读：构造
 * InputMethodInfo 不是高频事件，每次现读一次 Provider 的
 * 成本可忽略，换来开关切换不用等 system_server 重启就对
 * 新构造的输入法信息生效（hook 已装的前提下）。
 */
object InlineFillGate {

    @Volatile
    var hookContext: Context? = null

    fun snapshot(context: Context): Bundle? = try {
        context.contentResolver.call(
            InlineFillContract.URI, InlineFillContract.METHOD_GET_ALL, null, null,
        )
    } catch (t: Throwable) {
        null
    }

    fun readExplicit(context: Context): Boolean? {
        val out = snapshot(context) ?: return null
        if (!out.containsKey(InlineFillContract.KEY_ENABLE)) return null
        return out.getString(InlineFillContract.KEY_ENABLE) != "0"
    }

    fun enabled(context: Context): Boolean {
        val out = snapshot(context) ?: return true
        val v = out.getString(InlineFillContract.KEY_ENABLE)
        return v == null || v == "1"
    }

    /** 拦截体现读：没有可用 Context 时按默认开。 */
    fun enabledNow(): Boolean {
        val ctx = hookContext ?: return true
        return enabled(ctx)
    }
}
