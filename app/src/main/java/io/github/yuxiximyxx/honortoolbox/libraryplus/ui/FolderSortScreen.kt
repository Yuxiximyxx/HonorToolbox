package io.github.yuxiximyxx.honortoolbox.libraryplus.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.yuxiximyxx.honortoolbox.RestartScopeAction
import io.github.yuxiximyxx.honortoolbox.libraryplus.Const
import io.github.yuxiximyxx.honortoolbox.libraryplus.LpConfig
import io.github.yuxiximyxx.honortoolbox.libraryplus.StatusStore
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 文件夹排序：全部文件夹（建议 + 系统分类 + 新建分类）的显示顺序，长按拖动排序，点行进夹内排序 */
@Composable
fun FolderSortScreen(
    cfg: LpConfig,
    update: ((LpConfig) -> LpConfig) -> Unit,
    open: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val statusVersion = rememberStatusVersion()
    val real = remember(statusVersion) { StatusStore.categories(ctx) }
    val order = cfg.effectiveFolderOrder()

    fun memberCount(id: Int): Int {
        val known = real.keys + cfg.mapping.keys
        return known.count { (cfg.mapping[it] ?: real[it]) == id && it !in cfg.hidden }
    }

    // 拖动期间用本地列表跟手，松手才落盘（folderOrder 格式与
    // 原上移/下移逐步保存收敛到的结果一致，hook 侧读取不变）。
    var localOrder by remember { mutableStateOf(order) }
    val listState = rememberLazyListState()
    val reorderState = rememberDragReorderState<Int>(
        listState = listState,
        indexBase = 1,
        itemCount = { localOrder.size },
        currentIndexOf = { localOrder.indexOf(it) },
        onMove = { from, to ->
            localOrder = localOrder.toMutableList().apply { add(to, removeAt(from)) }
        },
        onFinished = {
            val finished = localOrder
            update { c -> c.copy(folderOrder = finished) }
        },
    )
    LaunchedEffect(order) {
        if (reorderState.draggingKey == null) localOrder = order
    }

    MiuixPage(
        title = "文件夹排序",
        onBack = onBack,
        actions = {
            RestartScopeAction(
                hosts = listOf("com.hihonor.hiboard", "com.hihonor.android.launcher"),
                label = "资源库",
            )
        },
        listState = listState,
    ) {
        item { SmallTitle("文件夹顺序 · 长按拖动排序，点文件夹排夹内应用") }
        items(localOrder, key = { it }) { id ->
            val dragging = reorderState.isDragging(id)
            val count = memberCount(id)
            Card(
                Modifier
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .fillMaxWidth()
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = reorderState.offsetFor(id) }
                    .dragReorder(reorderState, id)
                    .then(if (dragging) Modifier else Modifier.animateItem()),
            ) {
                BasicComponent(
                    title = cfg.displayName(id),
                    summary = when {
                        id == Const.SUGGEST_FOLDER_ID -> "系统建议文件夹" + if (count > 0) " · $count 个应用" else ""
                        Const.isCustomFolderId(id) -> "新建分类 · $count 个应用"
                        count > 0 -> "$count 个应用"
                        else -> "点开排夹内应用"
                    },
                    endActions = { DragHandle() },
                    onClick = { open("sortapp:$id") },
                )
            }
        }
        if (cfg.folderOrder.isNotEmpty()) {
            item {
                TextButton(
                    text = "恢复默认顺序",
                    onClick = { update { it.copy(folderOrder = emptyList()) } },
                    colors = ButtonDefaults.textButtonColors(),
                    modifier = Modifier.padding(horizontal = 12.dp).padding(top = 16.dp).fillMaxWidth(),
                )
            }
        }
        item {
            Text(
                "排在前面的文件夹在资源库中先显示。\n「建议」文件夹若在你的资源库版本中没有独立成夹，这一项不会生效。\n应用数量来自资源库同步与自定义分类记录，未打开过资源库时可能不完整。\n修改后若资源库未刷新，请重启作用域。",
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
    }
}

/** 文件夹内排序：排单个文件夹里的应用顺序，长按拖动排序 */
@Composable
fun FolderAppSortScreen(
    folderId: Int,
    cfg: LpConfig,
    update: ((LpConfig) -> LpConfig) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    LaunchedEffect(Unit) { apps = AppRepo.load(ctx) }
    val statusVersion = rememberStatusVersion()
    val real = remember(statusVersion) { StatusStore.categories(ctx) }
    val labelOf = remember(apps) { apps?.associate { it.pkg to it.label } ?: emptyMap() }

    // 该夹成员：有效分类（自定义分类映射优先，其次资源库同步的真实分类）等于本夹，且未被隐藏
    val base = remember(real, cfg.mapping, cfg.hidden, labelOf) {
        val known = real.keys + cfg.mapping.keys
        known.filter { (cfg.mapping[it] ?: real[it]) == folderId && it !in cfg.hidden }
            .sortedBy { labelOf[it] ?: it }
    }
    val ordered = cfg.effectiveAppOrder(folderId, base)

    // 拖动期间本地列表跟手，松手经 withAppOrder 落盘（格式不变）。
    var localOrder by remember { mutableStateOf(ordered) }
    val listState = rememberLazyListState()
    val reorderState = rememberDragReorderState<String>(
        listState = listState,
        indexBase = 1,
        itemCount = { localOrder.size },
        currentIndexOf = { localOrder.indexOf(it) },
        onMove = { from, to ->
            localOrder = localOrder.toMutableList().apply { add(to, removeAt(from)) }
        },
        onFinished = {
            val finished = localOrder
            update { c -> c.withAppOrder(folderId, finished) }
        },
    )
    LaunchedEffect(ordered) {
        if (reorderState.draggingKey == null) localOrder = ordered
    }

    MiuixPage(
        title = cfg.displayName(folderId),
        onBack = onBack,
        actions = {
            RestartScopeAction(
                hosts = listOf("com.hihonor.hiboard", "com.hihonor.android.launcher"),
                label = "资源库",
            )
        },
        listState = listState,
    ) {
        item { SmallTitle("夹内应用顺序 · 共 ${localOrder.size} 个，长按拖动排序") }
        if (localOrder.isEmpty()) {
            item {
                Card(Modifier.padding(horizontal = 12.dp, vertical = 3.dp).fillMaxWidth()) {
                    Text(
                        "暂无可排序的应用。先打开一次资源库完成同步，或在「自定义分类」中把应用加入本文件夹。",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
        } else {
            items(localOrder, key = { it }) { pkg ->
                val dragging = reorderState.isDragging(pkg)
                Card(
                    Modifier
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .fillMaxWidth()
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = reorderState.offsetFor(pkg) }
                        .dragReorder(reorderState, pkg)
                        .then(if (dragging) Modifier else Modifier.animateItem()),
                ) {
                    BasicComponent(
                        title = labelOf[pkg] ?: pkg,
                        summary = pkg,
                        startAction = { AppIcon(pkg, Modifier.padding(end = 12.dp)) },
                        endActions = { DragHandle() },
                        onClick = {},
                    )
                }
            }
        }
        if (cfg.folderAppOrder[folderId]?.isNotEmpty() == true) {
            item {
                TextButton(
                    text = "清除本夹排序",
                    onClick = { update { it.withAppOrder(folderId, emptyList()) } },
                    colors = ButtonDefaults.textButtonColors(),
                    modifier = Modifier.padding(horizontal = 12.dp).padding(top = 16.dp).fillMaxWidth(),
                )
            }
        }
        item {
            Text(
                "已排过的应用按上面的顺序显示；未排过的保持资源库原有顺序，跟在后面。\n列表只包含资源库已同步或已在「自定义分类」中调整过的应用。\n修改后若资源库未刷新，请重启作用域。",
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
    }
}
