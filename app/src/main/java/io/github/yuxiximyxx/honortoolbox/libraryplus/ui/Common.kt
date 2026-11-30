package io.github.yuxiximyxx.honortoolbox.libraryplus.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.github.yuxiximyxx.honortoolbox.RestartScopeAction
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

val BackIcon: ImageVector by lazy {
    ImageVector.Builder("Back", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(15f, 5f)
            lineTo(8f, 12f)
            lineTo(15f, 19f)
        }
    }.build()
}

/** 工具箱悬浮底栏的底部留白（合入后由 LibraryPlusScreen 提供，独立运行时为 0）。 */
val LocalLpBottomInset = compositionLocalOf { 0.dp }

/** 资源库系子页顶栏的「重启作用域」按钮：资源库增强的宿主是 hiboard + 桌面（桌面手势）。 */
@Composable
fun LibraryRestartAction() {
    RestartScopeAction(
        hosts = listOf("com.hihonor.hiboard", "com.hihonor.android.launcher"),
        label = "资源库",
    )
}

/** 荣耀搜索系子页顶栏的「重启作用域」按钮：宿主只有荣耀搜索。 */
@Composable
fun SearchRestartAction() {
    RestartScopeAction(
        hosts = listOf("com.hihonor.search"),
        label = "荣耀搜索",
    )
}

/** MIUIX 风格页面：大标题 TopAppBar + 可折叠滚动。[actions] 是顶栏右上角动作区（v1.11.8 起各功能子页放「重启作用域」按钮）。 */
@Composable
fun MiuixPage(
    title: String,
    onBack: (() -> Unit)?,
    extras: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState? = null,
    content: LazyListScope.() -> Unit,
) {
    val scroll = MiuixScrollBehavior()
    val state = listState ?: rememberLazyListState()
    Scaffold(
        // 与宿主一级页同口径（MainActivity v1.7.3 定版）：清零
        // contentWindowInsets，内容不被系统栏 inset 框住。
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = title,
                scrollBehavior = scroll,
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.padding(start = 16.dp)) {
                            Icon(BackIcon, contentDescription = "返回", tint = MiuixTheme.colorScheme.onBackground)
                        }
                    }
                },
                actions = actions,
            )
        },
    ) { inner ->
        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(top = inner.calculateTopPadding(), bottom = inner.calculateBottomPadding() + 16.dp + LocalLpBottomInset.current),
        ) {
            content()
            item { Spacer(Modifier.height(8.dp)) }
        }
        // SuperDialog 必须放在 Scaffold 内容槽内，才能写到 MiuixPopupHost 的 LocalDialogStates
        extras()
    }
}
