package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.content.Context
import android.os.Bundle

/**
 * 输入法侧的总开关读取（经 [InlineFillConfigProvider]
 * 直供）：[enabled] 在快照缺失/读取失败时一律按默认开
 * （与输入法玻璃 WetypeGlassHook 的回落口径一致）。
 *
 * 只在输入法进程（应用进程）里调用——系统框架侧自
 * v1.11.1 起不再读 Provider：system_server 启动早期
 * 同步 binder 调用会堵死主线程（v1.11.0 事故定案），
 * 系统侧闸门改为常开无害（见 InlineFillHook 类头）。
 */
object InlineFillGate {

    fun snapshot(context: Context): Bundle? = try {
        context.contentResolver.call(
            InlineFillContract.URI, InlineFillContract.METHOD_GET_ALL, null, null,
        )
    } catch (t: Throwable) {
        null
    }

    fun enabled(context: Context): Boolean {
        val out = snapshot(context) ?: return true
        val v = out.getString(InlineFillContract.KEY_ENABLE)
        return v == null || v == "1"
    }
}
