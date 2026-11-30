package io.github.yuxiximyxx.honortoolbox

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.yuxiximyxx.honortoolbox.nighticon.Keys
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconConfig
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconStore
import io.github.yuxiximyxx.honortoolbox.shadeclock.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import java.util.concurrent.TimeUnit

/**
 * 作用域重启的共享通道（v1.11.8 从 MainActivity 抽出，首页
 * 重启行/「全部作用域」页/各功能子页顶栏按钮共用同一套，
 * 不许另发明通道）：
 * - 系统界面走 restart.txt 令牌（SystemUI 看守自杀重拉，
 *   不依赖 root）；
 * - 桌面首选 root 强停、兜底日夜图标的 restart_token；
 * - 其余宿主走 root `am force-stop`，root 不可用即失败。
 * 返回 true = 请求已发出/已执行。
 */
internal fun restartScopeHost(context: Context, pkg: String): Boolean = when (pkg) {
    "com.android.systemui" -> ThemeStore.writeRestartRequest(context)
    "com.hihonor.android.launcher" ->
        forceStopViaRoot(pkg) || writeLauncherRestartToken(context)
    else -> forceStopViaRoot(pkg)
}

internal fun forceStopViaRoot(pkg: String): Boolean = runCatching {
    val p = ProcessBuilder("su", "-c", "am force-stop $pkg")
        .redirectErrorStream(true).start()
    p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
}.getOrDefault(false)

/** 桌面重启兜底令牌（与图标日夜切换页原 writeRestartToken 同口径）。 */
internal fun writeLauncherRestartToken(context: Context): Boolean {
    val cur = NightIconStore.readState(context) ?: run {
        val mirror = context.getSharedPreferences("nighticon_settings", Context.MODE_PRIVATE)
        NightIconConfig.State(
            enabled = mirror.getBoolean(Keys.ENABLED, false),
            lightVersion = mirror.getLong("${Keys.Slot.LIGHT.id}_pushed_version", 0),
            darkVersion = mirror.getLong("${Keys.Slot.DARK.id}_pushed_version", 0),
            lightHasBackup = mirror.getBoolean(Keys.hasBackupKey(Keys.Slot.LIGHT), false),
            darkHasBackup = mirror.getBoolean(Keys.hasBackupKey(Keys.Slot.DARK), false),
        )
    }
    return NightIconStore.writeConfig(
        context,
        cur.copy(restartToken = System.currentTimeMillis()),
    )
}

/**
 * 子页顶栏右上角的「重启作用域」按钮（v1.11.8）：点了只重启
 * 本功能对应的宿主进程（[hosts] 逐个走 [restartScopeHost]），
 * 不用再回首页找重启行。[label] 是给用户看的宿主称呼，进
 * 完成提示（如「已重启系统界面」）。
 */
@Composable
fun RestartScopeAction(
    hosts: List<String>,
    label: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    IconButton(
        modifier = modifier,
        onClick = {
            scope.launch {
                val results = withContext(Dispatchers.IO) {
                    hosts.map { restartScopeHost(context, it) }
                }
                val okCount = results.count { it }
                val msg = when {
                    okCount == results.size -> "已重启$label"
                    okCount > 0 -> "已重启$label（${results.size - okCount} 个宿主失败）"
                    else -> "重启${label}失败，请到系统设置里手动强停"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        },
    ) {
        Icon(
            imageVector = MiuixIcons.Refresh,
            contentDescription = "重启作用域",
        )
    }
}
