package io.github.yuxiximyxx.honortoolbox.inlinefill

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.LocalLpBottomInset
import io.github.yuxiximyxx.honortoolbox.RestartScopeAction
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.MiuixPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「内联填充」设置子页（v1.11.0 合入 KeyFill，作者 木瓜_，
 * Apache-2.0；渲染层来自自有模块 WeTypeInline）：让密码
 * 管理器（Monica 等）的填充建议直接出现在输入法候选栏里，
 * 不再走系统下拉。原 KeyFill 的管理端 UI 与内置测试页不
 * 搬入，本页只有总开关、已适配输入法状态与重启入口；
 * 配置走 [InlineFillStore] 镜像 + [InlineFillConfigProvider]
 * 直供各输入法进程（总开关只管输入法侧；系统框架侧不读
 * 配置、闸门常开，见 InlineFillHook 类头）。
 */
private val INLINE_FILL_IMES: List<Pair<String, String>> = listOf(
    "微信输入法" to "com.tencent.wetype",
    "超级小爱" to "com.xiaomi.type",
    "搜狗输入法" to "com.sohu.inputmethod.sogou",
    "百度输入法" to "com.baidu.input",
    "讯飞输入法" to "com.iflytek.inputmethod",
    "豆包输入法" to "com.bytedance.android.doubaoime",
)

@Composable
internal fun InlineFillScreen(
    onBack: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val bump: () -> Unit = { tick++ }

    CompositionLocalProvider(LocalLpBottomInset provides bottomInset) {
        MiuixPage(
            title = "内联填充",
            onBack = onBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf(
                        "android",
                        "com.tencent.wetype",
                        "com.bytedance.android.doubaoime",
                        "com.xiaomi.type",
                        "com.sohu.inputmethod.sogou",
                        "com.baidu.input",
                        "com.iflytek.inputmethod",
                    ),
                    label = "系统框架与输入法",
                )
            },
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    SuperSwitch(
                        title = "总开关",
                        summary = "让密码管理器的建议直接进输入法候选栏（KeyFill · 作者 木瓜_；渲染层 WeTypeInline）",
                        checked = InlineFillStore.enabled(context),
                        onCheckedChange = { value ->
                            InlineFillStore.setEnabled(context, value)
                            bump()
                        },
                    )
                    Text(
                        "需要在 LSPosed 里给魔方勾上「系统框架」和对应输入法的作用域；开关切换后重启输入法进程生效，首次启用需软重启一次让系统框架侧就位。装好本版后请停用独立版 KeyFill 与 WeTypeInline，避免双重 hook。系统侧闸门常开无害；关闭总开关后重启输入法即停止出建议。",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }

            item { SmallTitle("已适配输入法") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Column {
                        for ((name, pkg) in INLINE_FILL_IMES) {
                            val has = remember(pkg) { InlineFillStore.installed(context, pkg) }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(name, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                Text(
                                    if (has) "已安装" else "未安装",
                                    fontSize = 14.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }

            item { SmallTitle("操作") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    SuperArrow(
                        title = "重启输入法",
                        summary = "改动没有生效时点这里（root 强停已装的输入法）",
                        onClick = {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { restartImesViaRoot(context) }
                                Toast.makeText(
                                    context,
                                    if (ok) "已重启输入法" else "重启失败：root 不可用，请手动强停输入法",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 「重启输入法」：root 强停已安装的已适配输入法（与输入法玻璃页同款做法）。 */
private fun restartImesViaRoot(context: android.content.Context): Boolean = runCatching {
    val pkgs = INLINE_FILL_IMES.map { it.second }
        .filter { InlineFillStore.installed(context, it) }
    if (pkgs.isEmpty()) return false
    val cmd = pkgs.joinToString("; ") { "am force-stop $it" }
    val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
    p.waitFor() == 0
}.getOrDefault(false)
