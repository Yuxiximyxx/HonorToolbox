package io.github.yuxiximyxx.honortoolbox.shuqipure

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * 开关配置 Provider（SearchAlias 同款已验范式）：hook 所在进程
 * （书旗）没有任何特殊权限也能跨进程拿到当前开关表的通道。
 * exported、call("get") 返回 Bundle（每个开关一个 boolean），
 * 配置不含敏感信息、不做调用方校验（同工具箱各 ConfigProvider 口径）。
 *
 * 数据源与设置页同源：设置页读写的镜像偏好 [ShuqiConfig.PREFS_NAME]，
 * 本 Provider 在本应用进程内经 [ShuqiConfig.readAll] 读同一份供出。
 * 读走 call("get")；唯一的写方法（v1.0.5）是
 * call("set_night_skin", 皮肤名)：夜间自定义颜色的记录由
 * hook 进程回写落盘，供书旗进程重启后恢复（空串=清除）。
 */
class ShuqiConfigProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        return when (method) {
            ShuqiConfig.PROVIDER_METHOD_GET -> Bundle().apply {
                for ((key, value) in ShuqiConfig.readAll(ctx)) putBoolean(key, value)
                putString(ShuqiConfig.KEY_STARTUP_TAB, ShuqiConfig.readStartupTab(ctx))
                putString(
                    ShuqiConfig.KEY_NIGHT_CUSTOM_SKIN,
                    ShuqiConfig.readNightCustomSkin(ctx),
                )
            }
            ShuqiConfig.PROVIDER_METHOD_SET_NIGHT_SKIN -> {
                ShuqiConfig.writeNightCustomSkin(ctx, arg)
                null
            }
            else -> null
        }
    }

    override fun query(
        uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
