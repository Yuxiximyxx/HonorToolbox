package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.content.Context
import android.content.SharedPreferences

/**
 * 工具箱进程侧的内联填充配置存储：设置页读写都落在这份
 * 镜像偏好上，[InlineFillConfigProvider] 把它供给系统框架
 * 与各输入法进程现读。目前只有总开关一项（默认开）。
 */
object InlineFillStore {

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(InlineFillContract.MIRROR_PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean =
        prefs(context).getString(InlineFillContract.KEY_ENABLE, "1") != "0"

    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit()
            .putString(InlineFillContract.KEY_ENABLE, if (value) "1" else "0")
            .apply()
    }

    fun installed(context: Context, pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (t: Throwable) {
        false
    }
}
