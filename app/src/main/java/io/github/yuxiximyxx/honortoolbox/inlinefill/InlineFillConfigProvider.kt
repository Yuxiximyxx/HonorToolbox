package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * 内联填充的配置 Provider（v1.11.0）：与输入法玻璃的
 * WetypeGlassConfigProvider 同范式（exported、call 供数）。
 * 镜像偏好里全是字符串值，快照 Bundle 以原键名平铺供出。
 * 配置内容只有模块自身的总开关，不含账号敏感信息，与既有
 * Provider 同口径不做调用方校验。
 */
class InlineFillConfigProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != InlineFillContract.METHOD_GET_ALL) return null
        val ctx = context ?: return null
        val out = Bundle()
        for ((key, value) in InlineFillStore.prefs(ctx).all) {
            if (value is String) out.putString(key, value)
        }
        return out
    }

    override fun query(
        uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
