package io.github.yuxiximyxx.honortoolbox

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 关于页：版本与来源致谢。魔方由小乐自己的几个单功能
 * 模块合并而来，来源模块名只在这里出现。
 *
 * v1.1.0：原独立 Activity 已并入魔方单 Activity 宿主，本页
 * 是从首页底部入口进的栏外页（不进底栏），内容不变。
 *
 * v1.11.22：版本卡下方加一行可点的「GitHub 仓库」条目，
 * 点击用浏览器打开魔方仓库，其余内容不动。
 */
@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            SmallTopAppBar(
                title = "关于",
                color = Color.Transparent,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = MiuixIcons.Back, contentDescription = null)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text("魔方 MagicCube", fontSize = 17.sp)
                        Text(
                            "版本 ${BuildConfig.VERSION_NAME} · 为荣耀 MagicOS 做的功能合集，设置按使用场景分组，功能之间互不影响、可以单独开关。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clickable {
                            try {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/Yuxiximyxx/MagicCube"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } catch (t: Throwable) {
                                // 无可用浏览器时静默，不影响本页其余内容
                            }
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text("GitHub 仓库", fontSize = 15.sp)
                        Text(
                            "github.com/Yuxiximyxx/MagicCube",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                SmallTitle(
                    text = "来源",
                    insideMargin = PaddingValues(start = 4.dp, top = 16.dp),
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "本应用由以下自有模块合并而来（原仓库保持不变）：\n" +
                            "· HonorShadeClock —— 通知中心主题\n" +
                            "· QuickGesture —— 快服务手势改向\n" +
                            "· NavWake —— 长按导航条唤醒\n" +
                            "· NightIcon —— 图标日夜切换\n" +
                            "· LibraryPlus —— 资源库增强\n" +
                            "· MagicPods —— OPPO Enco Free4 设备中心\n" +
                            "· MagicXM4 —— 索尼 WH-1000XM4 设备中心\n" +
                            "· PalmPurify —— 掌盟净化\n" +
                            "· BetterHeybox —— 小黑盒增强\n" +
                            "· ShuqiPure —— 书旗净化\n" +
                            "· MOS液态输入 —— 输入法玻璃（作者 熠寻，Apache-2.0）\n" +
                            "· LockPanel —— 锁屏快捷面板（作者 chaosz，由 APK 反编译移植）\n" +
                            "· KeyFill —— 内联填充（作者 木瓜_，Apache-2.0）\n" +
                            "· WeTypeInline —— 内联填充 · 渲染服务层（自有模块）",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
