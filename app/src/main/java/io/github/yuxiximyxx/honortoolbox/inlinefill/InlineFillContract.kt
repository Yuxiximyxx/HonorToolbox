package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.net.Uri

/**
 * 内联填充的配置直供合同（v1.11.0 合入 KeyFill + WeTypeInline
 * 渲染层，照 v1.8.0 输入法玻璃已验通的 ContentProvider 直供
 * 模式）：
 *
 * - 工具箱设置页把总开关以字符串写进工具箱私有镜像偏好
 *   [MIRROR_PREFS]，[InlineFillConfigProvider] 对外供出；
 * - 系统框架（system_server）与各输入法进程里的 hook 经
 *   ContentResolver.call 拉全量快照（[METHOD_GET_ALL]）；
 *   拉不到时按默认开处理（与输入法玻璃同口径）。
 */
object InlineFillContract {

    const val AUTHORITY = "io.github.yuxiximyxx.honortoolbox.inlinefill"
    val URI: Uri = Uri.parse("content://$AUTHORITY")

    const val METHOD_GET_ALL = "getAll"

    /** 工具箱进程内的镜像偏好文件名。 */
    const val MIRROR_PREFS = "inlinefill_settings"

    /** 总开关： "1" 开（默认）/ "0" 关。 */
    const val KEY_ENABLE = "enable"
}
