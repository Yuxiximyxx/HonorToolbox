package io.github.yuxiximyxx.honortoolbox.searchalias

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yuxiximyxx.honortoolbox.RestartScopeAction
import io.github.yuxiximyxx.honortoolbox.libraryplus.ui.MiuixPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「应用别名」设置子页（v1.11.7 随 SearchAlias 合入）：挂在
 * 「荣耀搜索」子页下（荣耀搜索主页 → 应用别名），内部三页
 * 照独立版 SearchAlias 设置页原样移植——别名列表（应用
 * 图标+原名、别名、删除）→ 选应用 → 填别名保存，功能只
 * 出现这一次。v1.11.8 起列表里点任意一条直接进编辑页
 * （预填当前别名、应用固定），保存即覆盖，不用删了重加；
 * 顶栏右上角带「重启作用域」（只重启荣耀搜索）。
 *
 * 数据改存工具箱侧：别名表存工具箱镜像偏好
 * [AliasStore.PREFS_NAME]，hook 侧（荣耀搜索进程）经
 * [SearchAliasConfigProvider] 直供现读 + 3 秒缓存，改完
 * 最迟 3 秒在搜索里生效，不用强停荣耀搜索。独立版
 * SearchAlias 的别名数据不迁移（包与偏好都是它自己的），
 * 需在这里重新添加。
 */
private const val PAGE_LIST = "list"
private const val PAGE_APPS = "apps"
private const val PAGE_ALIAS = "alias"

private data class AppEntry(
    val pkg: String,
    val label: String,
)

@Composable
internal fun SearchAliasScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    // 正在编辑的别名下标（null = 新增流程）；编辑时点列表行
    // 直达填别名页、返回也直接回列表，不经选应用页。
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    var page by remember { mutableStateOf(PAGE_LIST) }
    val goBack: () -> Unit = {
        page = if (page == PAGE_ALIAS && editingIndex == null) PAGE_APPS else PAGE_LIST
    }
    BackHandler(enabled = page != PAGE_LIST) { goBack() }

    var entries by remember { mutableStateOf(AliasStore.readEntries(context)) }

    fun persist(next: List<AliasEntry>) {
        entries = next
        AliasStore.writeEntries(context, next)
    }

    // 添加流程的中间状态
    var pendingApp by remember { mutableStateOf<AppEntry?>(null) }
    var appQuery by remember { mutableStateOf("") }
    var appList by remember { mutableStateOf<List<AppEntry>?>(null) }
    var aliasText by remember { mutableStateOf("") }
    var aliasError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(page) {
        if (page == PAGE_APPS && appList == null) {
            appList = withContext(Dispatchers.IO) { loadApps(context) }
        }
        if (page == PAGE_ALIAS) {
            // 编辑时预填当前别名；新增时为空。
            aliasText = editingIndex?.let { entries.getOrNull(it)?.alias } ?: ""
            aliasError = null
        }
    }

    when (page) {
        PAGE_APPS -> MiuixPage(
            title = "选择应用",
            onBack = goBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf("com.hihonor.search"),
                    label = "荣耀搜索",
                )
            },
        ) {
            item {
                TextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    label = "搜索应用",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                )
            }
            val list = appList
            if (list == null) {
                item {
                    Text(
                        text = "正在加载应用列表…",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp),
                    )
                }
            } else {
                val filtered = if (appQuery.isBlank()) {
                    list
                } else {
                    list.filter {
                        it.label.contains(appQuery, ignoreCase = true) ||
                            it.pkg.contains(appQuery, ignoreCase = true)
                    }
                }
                items(filtered, key = { it.pkg }) { entry ->
                    AppRow(
                        entry = entry,
                        onClick = {
                            pendingApp = entry
                            page = PAGE_ALIAS
                        },
                    )
                }
            }
        }
        PAGE_ALIAS -> MiuixPage(
            title = if (editingIndex != null) "编辑别名" else "填写别名",
            onBack = goBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf("com.hihonor.search"),
                    label = "荣耀搜索",
                )
            },
        ) {
            val app = pendingApp
            if (app == null) {
                item {
                    Text(
                        text = "没有选中的应用，请返回重新选择。",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp),
                    )
                }
            } else {
                item { SmallTitle("应用") }
                item {
                    Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                        AppRow(entry = app, onClick = {})
                    }
                }
                item { SmallTitle("别名") }
                item {
                    TextField(
                        value = aliasText,
                        onValueChange = {
                            aliasText = it
                            aliasError = null
                        },
                        label = "输入别名，如：wx",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    )
                }
                if (aliasError != null) {
                    item {
                        Text(
                            text = aliasError!!,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
                        )
                    }
                }
                item {
                    Button(
                        onClick = {
                            val alias = AliasStore.sanitizeAlias(aliasText)
                            val editing = editingIndex
                            when {
                                alias.isEmpty() -> aliasError = "别名不能为空"
                                entries.withIndex().any { (i, e) ->
                                    i != editing && e.alias == alias && e.pkg == app.pkg
                                } -> aliasError = "这条别名已经有了"
                                editing != null -> {
                                    persist(AliasStore.updateAlias(entries, editing, alias))
                                    editingIndex = null
                                    page = PAGE_LIST
                                }
                                else -> {
                                    persist(entries + AliasEntry(alias, app.pkg))
                                    page = PAGE_LIST
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                    ) {
                        Text(text = "保存")
                    }
                }
            }
        }
        else -> MiuixPage(
            title = "应用别名",
            onBack = onBack,
            actions = {
                RestartScopeAction(
                    hosts = listOf("com.hihonor.search"),
                    label = "荣耀搜索",
                )
            },
        ) {
            item { SmallTitle("别名列表") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    if (entries.isEmpty()) {
                        Text(
                            text = "还没有别名。给应用起个别名后，在荣耀搜索里搜别名也能搜到它。",
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        entries.forEachIndexed { index, entry ->
                            if (index > 0) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .padding(horizontal = 16.dp),
                                )
                            }
                            AliasRow(
                                label = appLabel(context, entry.pkg),
                                pkg = entry.pkg,
                                alias = entry.alias,
                                onDelete = { persist(entries - entry) },
                                onClick = {
                                    pendingApp = AppEntry(
                                        pkg = entry.pkg,
                                        label = appLabel(context, entry.pkg),
                                    )
                                    editingIndex = index
                                    page = PAGE_ALIAS
                                },
                            )
                        }
                    }
                }
            }
            item {
                Card(
                    Modifier
                        .padding(horizontal = 12.dp)
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    SuperArrow(
                        title = "添加别名",
                        summary = "选一个应用，给它起个别名",
                        onClick = {
                            editingIndex = null
                            page = PAGE_APPS
                        },
                    )
                }
            }
            item { SmallTitle("使用说明") }
            item {
                Card(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                    Text(
                        text = "1. 在 LSPosed 里确认魔方的作用域含「荣耀搜索」（与资源库增强同一个），并强停一次荣耀搜索；\n" +
                            "2. 若装过独立版「搜索别名」，请停用它，避免两边重复注入；它的别名不会迁移过来，需要在这里重新添加；\n" +
                            "3. 别名是追加匹配：原名照常可搜，别名额外命中，拼音与首字母同样支持；改完最迟 3 秒在搜索里生效。",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AliasRow(
    label: String,
    pkg: String,
    alias: String,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    val icon = rememberAppIcon(pkg)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(40.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 16.sp)
            Text(
                text = "别名：$alias",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Text(
            text = "删除",
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.error,
            modifier = Modifier
                .clickable { onDelete() }
                .padding(8.dp),
        )
    }
}

@Composable
private fun AppRow(entry: AppEntry, onClick: () -> Unit) {
    val icon = rememberAppIcon(entry.pkg)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 28.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(40.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = entry.label, fontSize = 16.sp)
            Text(
                text = entry.pkg,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 应用图标（IO 线程加载、Drawable 转 Bitmap），加载失败返回 null。 */
@Composable
private fun rememberAppIcon(pkg: String): ImageBitmap? {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            try {
                val drawable = context.packageManager.getApplicationIcon(pkg)
                val sizePx = 120
                val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(canvas)
                bmp.asImageBitmap()
            } catch (t: Throwable) {
                null
            }
        }
    }
    return icon
}

/** 应用显示名（列表渲染时同步取，取不到回退包名）。 */
private fun appLabel(context: Context, pkg: String): String {
    return try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (t: Throwable) {
        pkg
    }
}

/** 已安装应用（有启动入口）列表，按显示名排序。 */
private fun loadApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = try {
        pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
    } catch (t: Throwable) {
        emptyList()
    }
    val byPkg = LinkedHashMap<String, AppEntry>()
    for (ri in resolved) {
        val pkg = ri.activityInfo?.packageName ?: continue
        if (pkg == context.packageName) continue
        if (byPkg.containsKey(pkg)) continue
        val label = try {
            ri.loadLabel(pm).toString()
        } catch (t: Throwable) {
            pkg
        }
        byPkg[pkg] = AppEntry(pkg, label)
    }
    return byPkg.values.sortedBy { it.label.lowercase() }
}
