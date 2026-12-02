package io.github.yuxiximyxx.honortoolbox.libraryplus.hook

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.yuxiximyxx.honortoolbox.libraryplus.Const
import io.github.yuxiximyxx.honortoolbox.libraryplus.LpConfig
import org.json.JSONObject
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.math.abs
import kotlin.math.max

/**
 * 资源库界面 com.hihonor.hiboard（magiclibrary 模块，部分类被混淆）。
 * 混淆类用 DexKit 按日志字符串定位，结果按 APK 指纹缓存。
 */
internal object HiboardHooks {
    private const val ML = "com.hihonor.magiclibrary"
    private const val DEAL_FOLDER = "$ML.appmanager.domain.intercept.initialize.DealAppIFolderInfoStrategy"
    private const val MAIN_VIEW = "$ML.mainpage.presentation.ui.MainView"

    // 11.1.4.302 中的已知名字，DexKit 失败时兜底
    private const val FALLBACK_HIDDEN_CLASS = "$ML.appmanager.domain.usecase.q"
    private const val FALLBACK_HIDDEN_METHOD = "a"
    private const val FALLBACK_FOLDER_CLASS = "$ML.appmanager.domain.model.f"

    private lateinit var cl: ClassLoader
    private val cfg: LpConfig get() = HookConfig.cfg

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        cl = lpparam.classLoader
        val targets = resolveTargets(lpparam)
        hookCollectAppByFolderType()
        hookHiddenUseCase(targets.hiddenClass, targets.hiddenMethod)
        hookFolderTitle(targets.folderClass)
        hookFolderOrder(targets)
        hookSlideFromRight()
        hookSwipeToClose()
        hookTopPullPanel()
    }

    fun onAppCreated(ctx: Context) {
        HookConfig.onRequestCategories = { scheduleCategoryReport(0L) }
    }

    // ------------------------------------------------------------------ 真实分类上报
    /** 包名 → hiboard 原始分类（101–112），供模块“自定义分类”页显示 */
    private val categories = HashMap<String, Int>()
    private val main = Handler(Looper.getMainLooper())
    private val reportRunnable = Runnable { sendCategories() }

    private fun recordCategory(pkg: String, folderType: Int) {
        if (folderType !in Const.FOLDER_IDS) return
        val changed = synchronized(categories) { categories.put(pkg, folderType) != folderType }
        if (changed) scheduleCategoryReport(2000L)
    }

    private fun scheduleCategoryReport(delay: Long) {
        main.removeCallbacks(reportRunnable)
        main.postDelayed(reportRunnable, delay)
    }

    private fun sendCategories() {
        val ctx = HookConfig.appContext ?: return
        val json = synchronized(categories) { JSONObject(categories as Map<*, *>).toString() }
        if (json == "{}") {
            Lg.i("categories: nothing collected yet (open the resource library once)")
            return
        }
        Thread({
            HookConfig.callProvider(ctx, Const.METHOD_PUT_CATEGORIES, json)
            Lg.i("categories reported: ${synchronized(categories) { categories.size }} apps")
        }, "LibraryPlus-cat").start()
    }

    // ------------------------------------------------------------------ DexKit
    /** 文件夹列表组装链上的一个方法（类名 + 方法名 + 参数类型名） */
    private data class MethodRef(val cls: String, val name: String, val params: List<String>)

    private data class Targets(
        val hiddenClass: String,
        val hiddenMethod: String,
        val folderClass: String,
        /** 组装/交付文件夹列表的方法：FolderModel 构造的调用方及其再上一层调用方 */
        val listMethods: List<MethodRef> = emptyList(),
    )

    private fun resolveTargets(lpparam: XC_LoadPackage.LoadPackageParam): Targets {
        val apk = lpparam.appInfo?.sourceDir
        val apkFile = apk?.let(::File)
        val key = if (apkFile != null) "${apkFile.length()}-${apkFile.lastModified()}-v2" else "unknown"
        val cacheFile = lpparam.appInfo?.dataDir?.let { File(it, "files/libraryplus_dexkit.json") }

        // 1. 缓存
        try {
            if (cacheFile != null && cacheFile.canRead()) {
                val o = JSONObject(cacheFile.readText())
                if (o.optString("key") == key) {
                    val refs = ArrayList<MethodRef>()
                    o.optJSONArray("listMethods")?.let { a ->
                        for (i in 0 until a.length()) {
                            val r = a.optJSONObject(i) ?: continue
                            val params = ArrayList<String>()
                            r.optJSONArray("p")?.let { pa -> for (j in 0 until pa.length()) params += pa.optString(j) }
                            refs += MethodRef(r.getString("c"), r.getString("m"), params)
                        }
                    }
                    val t = Targets(o.getString("hiddenClass"), o.getString("hiddenMethod"), o.getString("folderClass"), refs)
                    Lg.i("dexkit cache hit: $t")
                    return t
                }
            }
        } catch (t: Throwable) {
            Lg.e("read dexkit cache failed", t)
        }

        // 2. DexKit
        var hiddenClass = FALLBACK_HIDDEN_CLASS
        var hiddenMethod = FALLBACK_HIDDEN_METHOD
        var folderClass = FALLBACK_FOLDER_CLASS
        var listMethods: List<MethodRef> = emptyList()
        var ok = false
        if (apk != null) {
            try {
                System.loadLibrary("dexkit")
                DexKitBridge.create(apk).use { bridge ->
                    val m = bridge.findMethod {
                        searchPackages(ML)
                        matcher {
                            usingStrings("checkAppIsHidden isParallelSpaceApp")
                            returnType = "boolean"
                            paramTypes("java.lang.String", "int")
                        }
                    }.singleOrNull()
                    val c = bridge.findClass {
                        searchPackages("$ML.appmanager.domain.model")
                        matcher { usingStrings("FolderAppsCategory") }
                    }.singleOrNull()
                    if (m != null) {
                        hiddenClass = m.className; hiddenMethod = m.methodName
                    } else Lg.e("dexkit: hidden usecase not found, use fallback")
                    if (c != null) folderClass = c.name else Lg.e("dexkit: folder model not found, use fallback")
                    ok = m != null && c != null
                    if (c != null) listMethods = findFolderListMethods(bridge, folderClass)
                }
            } catch (t: Throwable) {
                Lg.e("dexkit failed, use fallback names", t)
            }
        }
        val t = Targets(hiddenClass, hiddenMethod, folderClass, listMethods)
        Lg.i("dexkit result ok=$ok: $t")
        if (ok && cacheFile != null) {
            try {
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText(JSONObject().apply {
                    put("key", key); put("hiddenClass", hiddenClass); put("hiddenMethod", hiddenMethod); put("folderClass", folderClass)
                    put("listMethods", org.json.JSONArray().apply {
                        listMethods.forEach { r ->
                            put(JSONObject().apply {
                                put("c", r.cls); put("m", r.name); put("p", org.json.JSONArray(r.params))
                            })
                        }
                    })
                }.toString())
            } catch (e: Throwable) {
                Lg.e("write dexkit cache failed", e)
            }
        }
        return t
    }

    /**
     * 定位文件夹列表的组装/交付点：文件夹列表必然由「构造 FolderModel 的方法」组装，
     * 取其调用方（第一层，多为组装列表的 usecase）与再上一层调用方（第二层，多为交付给
     * presenter/workspace 的方法），在这些方法上对入参/返回值中的 List<FolderModel> 重排。
     */
    private fun findFolderListMethods(bridge: DexKitBridge, folderClass: String): List<MethodRef> {
        val refs = ArrayList<MethodRef>()
        try {
            val ctors = bridge.findMethod {
                searchPackages(ML)
                matcher {
                    declaredClass = folderClass
                    name = "<init>"
                }
            }
            val seen = HashSet<String>()
            fun add(clsName: String, mName: String, params: List<String>) {
                if (clsName == folderClass) return
                val k = "$clsName#$mName(${params.joinToString(",")})"
                if (seen.add(k) && refs.size < 48) refs += MethodRef(clsName, mName, params)
            }
            val stage1 = ArrayList<org.luckypray.dexkit.result.MethodData>()
            ctors.forEach { ctor ->
                ctor.callers.forEach { caller ->
                    stage1 += caller
                    add(caller.className, caller.methodName, caller.paramTypeNames)
                }
            }
            stage1.forEach { m ->
                try {
                    m.callers.forEach { caller -> add(caller.className, caller.methodName, caller.paramTypeNames) }
                } catch (t: Throwable) {
                    Lg.e("dexkit: stage2 callers failed for ${m.className}.${m.methodName}", t)
                }
            }
            Lg.i("dexkit: folder list methods=${refs.size} (ctors=${ctors.size}, stage1=${stage1.size})")
        } catch (t: Throwable) {
            Lg.e("dexkit: folder list methods search failed", t)
        }
        return refs
    }

    // ------------------------------------------------------------------ 分类 / 隐藏
    private val pkgGetterCache = HashMap<Class<*>, Method?>()

    /** appResource(model.c) → 包名：找一个返回值带 getPackageName() 的无参方法。 */
    private fun packageOf(appResource: Any): String? {
        val cls = appResource.javaClass
        val getter = synchronized(pkgGetterCache) {
            pkgGetterCache.getOrPut(cls) {
                var found: Method? = null
                var c: Class<*>? = cls
                while (c != null && found == null) {
                    for (m in c.declaredMethods) {
                        if (m.parameterTypes.isNotEmpty() || Modifier.isStatic(m.modifiers)) continue
                        val rt = m.returnType
                        if (rt.isPrimitive || rt == String::class.java) continue
                        val gp = try { rt.getMethod("getPackageName") } catch (_: Throwable) { null }
                        if (gp != null && gp.returnType == String::class.java) {
                            m.isAccessible = true; found = m; break
                        }
                    }
                    c = c.superclass
                }
                Lg.i("package getter for ${cls.name}: ${found?.name}")
                found
            }
        } ?: return null
        val info = getter.invoke(appResource) ?: return null
        return XposedHelpers.callMethod(info, "getPackageName") as? String
    }

    /**
     * DealAppIFolderInfoStrategy.collectAppByFolderType(appResource, folderType, map)
     * - 隐藏：直接跳过（不放进任何文件夹）
     * - 自定义分类：替换 folderType（只替换 101–112 之间的普通分类）；
     *   目标可以是 101–112，也可以是新建分类（1001+），后者由原生代码按 id 新建文件夹
     *   （r.e(id) 返回 -1 → 文件夹名使用 customFolderName，再由标题 hook 提供名称）。
     */
    private fun hookCollectAppByFolderType() = safe("DealAppIFolderInfoStrategy.collectAppByFolderType") {
        val cls = XposedHelpers.findClass(DEAL_FOLDER, cl)
        val method = cls.declaredMethods.first { it.name == "collectAppByFolderType" && it.parameterTypes.size == 3 }
        XposedBridge.hookMethod(method, before("collectAppByFolderType") { p ->
            val c = cfg
            val pkg = packageOf(p.args[0] ?: return@before) ?: return@before
            (p.args[1] as? Int)?.let { recordCategory(pkg, it) }
            if (c.hidden.isEmpty() && c.mapping.isEmpty()) return@before
            if (pkg in c.hidden) {
                p.result = null
                return@before
            }
            val target = c.mapping[pkg] ?: return@before
            val orig = p.args[1] as? Int ?: return@before
            if (orig in Const.FOLDER_IDS && c.isValidTarget(target) && orig != target) {
                p.args[1] = target
                if (Const.isCustomFolderId(target)) Lg.d("custom folder: $pkg $orig -> $target")
            }
        })
    }

    /** usecase checkAppIsHidden(packageName, userId)：返回 true 即视为隐藏（搜索等其它入口也生效）。 */
    private fun hookHiddenUseCase(className: String, methodName: String) = safe("HiddenAppIconUseCase.$methodName") {
        val cls = XposedHelpers.findClass(className, cl)
        val m = cls.declaredMethods.first {
            it.name == methodName && it.returnType == Boolean::class.javaPrimitiveType &&
                it.parameterTypes.contentEquals(arrayOf(String::class.java, Int::class.javaPrimitiveType))
        }
        XposedBridge.hookMethod(m, before("checkAppIsHidden") { p ->
            val pkg = p.args[0] as? String ?: return@before
            if (pkg in cfg.hidden) p.result = true
        })
    }

    // ------------------------------------------------------------------ 文件夹改名
    @Volatile
    private var idField: Field? = null

    private fun hookFolderTitle(className: String) = safe("FolderModel title ($className)") {
        val cls = XposedHelpers.findClass(className, cl)
        // 构造函数 (int folderId, int titleResId, String name, CopyOnWriteArrayList apps, boolean)：标定 id 字段
        val ctors = cls.declaredConstructors.filter {
            val pt = it.parameterTypes
            pt.size >= 3 && pt[0] == Int::class.javaPrimitiveType && pt[1] == Int::class.javaPrimitiveType && pt[2] == String::class.java
        }
        require(ctors.isNotEmpty()) { "folder model ctor not found" }
        ctors.forEach { ctor ->
            XposedBridge.hookMethod(ctor, after("folderCtor") { p ->
                if (idField == null) {
                    val id = p.args.getOrNull(0) as? Int ?: return@after
                    val res = p.args.getOrNull(1) as? Int ?: return@after
                    if (id != res) {
                        val f = cls.declaredFields.firstOrNull { f ->
                            f.type == Int::class.javaPrimitiveType && !Modifier.isStatic(f.modifiers) &&
                                run { f.isAccessible = true; f.getInt(p.thisObject) == id }
                        }
                        if (f != null) {
                            idField = f
                            Lg.i("folder id field = ${f.name}")
                        }
                    }
                }
                reorderFolderApps(p.thisObject, p.args.getOrNull(0) as? Int, p.args.firstOrNull { it is List<*> } as? List<*>)
            })
        }
        // 标题 getter：无参、返回 String、非 toString
        val getters = cls.declaredMethods.filter {
            it.parameterTypes.isEmpty() && it.returnType == String::class.java && it.name != "toString" && !Modifier.isStatic(it.modifiers)
        }
        require(getters.isNotEmpty()) { "folder title getter not found" }
        getters.forEach { g ->
            XposedBridge.hookMethod(g, after("folderTitle") { p ->
                val c = cfg
                if (c.folderNames.isEmpty() && c.customFolders.isEmpty()) return@after
                val f = idField ?: return@after
                val id = f.getInt(p.thisObject)
                c.folderTitle(id)?.let { p.result = it }
            })
        }
        Lg.i("folder title getters: ${getters.joinToString { it.name }}")
    }

    // ------------------------------------------------------------------ 文件夹内排序
    @Volatile
    private var appsField: Field? = null

    /** 模型的 apps 列表字段（第一个 List 类型实例字段），构造参数里拿不到时兜底 */
    private fun appsListOf(model: Any): List<*>? {
        var f = appsField
        if (f == null) {
            f = model.javaClass.declaredFields.firstOrNull { fld ->
                !Modifier.isStatic(fld.modifiers) && List::class.java.isAssignableFrom(fld.type)
            } ?: return null
            f.isAccessible = true
            appsField = f
            Lg.i("folder apps field = ${f.name}")
        }
        return try {
            f.get(model) as? List<*>
        } catch (t: Throwable) {
            null
        }
    }

    /** 按包名期望顺序原地重排 apps（未列出的保持原序追加在后）；顺序无变化时不动 */
    private fun sortAppsInPlace(apps: List<*>, order: List<String>, folderId: Int) {
        if (apps.size < 2) return
        val rank = HashMap<String, Int>()
        order.forEachIndexed { i, pkg -> rank[pkg] = i }
        val sorted = apps.sortedWith(Comparator { a, b ->
            val ra = if (a == null) Int.MAX_VALUE else rank[packageOf(a)] ?: Int.MAX_VALUE
            val rb = if (b == null) Int.MAX_VALUE else rank[packageOf(b)] ?: Int.MAX_VALUE
            ra.compareTo(rb)
        })
        if (sorted == apps) return
        try {
            @Suppress("UNCHECKED_CAST")
            val m = apps as MutableList<Any?>
            m.clear()
            m.addAll(sorted)
            Lg.i("folder app order applied: folder=$folderId size=${sorted.size}")
        } catch (t: Throwable) {
            Lg.e("folder app order failed: folder=$folderId", t)
        }
    }

    /** FolderModel 构造完成时按配置重排其 apps 列表 */
    private fun reorderFolderApps(model: Any, idHint: Int?, appsArg: List<*>?) {
        val c = cfg
        if (c.folderAppOrder.isEmpty()) return
        val id = idField?.let { runCatching { it.getInt(model) }.getOrNull() } ?: idHint ?: return
        val order = c.folderAppOrder[id] ?: return
        val apps = appsArg ?: appsListOf(model) ?: return
        sortAppsInPlace(apps, order, id)
    }

    // ------------------------------------------------------------------ 文件夹排序
    private fun resolveMethod(ref: MethodRef): Method? = try {
        val cls = XposedHelpers.findClass(ref.cls, cl)
        cls.declaredMethods.firstOrNull { m ->
            m.name == ref.name && m.parameterTypes.map { it.name } == ref.params
        }
    } catch (t: Throwable) {
        Lg.e("resolve folder-list method $ref failed", t)
        null
    }

    /**
     * 文件夹排序：hook 组装链方法——before 重排入参中的 List<FolderModel>（消费方），
     * after 重排返回值中的 List<FolderModel>（生产方）；顺带按配置重排每个文件夹的 apps。
     * 列表不可变时以新列表替换 result（入参替换在 before 阶段同样有效）。
     */
    private fun hookFolderOrder(targets: Targets) {
        if (targets.listMethods.isEmpty()) {
            synchronized(HookReport) { HookReport.failed += "FolderOrder(no assembly method)" }
            Lg.e("folder order: no assembly method found by dexkit")
            return
        }
        val folderCls = try {
            XposedHelpers.findClass(targets.folderClass, cl)
        } catch (t: Throwable) {
            synchronized(HookReport) { HookReport.failed += "FolderOrder(folder model class)" }
            Lg.e("folder order: folder model class not found", t)
            return
        }
        var hooked = 0
        targets.listMethods.forEach { ref ->
            val m = resolveMethod(ref) ?: return@forEach
            try {
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(p: MethodHookParam) {
                        try {
                            if (cfg.folderOrder.isEmpty() && cfg.folderAppOrder.isEmpty()) return
                            for (i in p.args.indices) {
                                val a = p.args[i] as? List<*> ?: continue
                                val r = processFolderList(a, folderCls, "${ref.cls}.${ref.name} arg$i") ?: continue
                                if (r !== a) p.args[i] = r
                                return
                            }
                        } catch (t: Throwable) {
                            Lg.e("folderOrder before error", t)
                        }
                    }

                    override fun afterHookedMethod(p: MethodHookParam) {
                        try {
                            if (cfg.folderOrder.isEmpty() && cfg.folderAppOrder.isEmpty()) return
                            val res = p.result as? List<*> ?: return
                            val r = processFolderList(res, folderCls, "${ref.cls}.${ref.name} result") ?: return
                            if (r !== res) p.result = r
                        } catch (t: Throwable) {
                            Lg.e("folderOrder after error", t)
                        }
                    }
                })
                hooked++
            } catch (t: Throwable) {
                Lg.e("hook folder-list method $ref failed", t)
            }
        }
        if (hooked > 0) {
            synchronized(HookReport) { HookReport.ok += "FolderOrder(x$hooked)" }
            Lg.i("folder order: hooked $hooked assembly methods")
        } else {
            synchronized(HookReport) { HookReport.failed += "FolderOrder(resolve)" }
            Lg.e("folder order: no assembly method resolvable")
        }
    }

    /**
     * 处理一个候选列表：元素是 FolderModel 时，先按 folderAppOrder 重排各夹 apps，
     * 再按 folderOrder 重排列表本身。返回处理后的列表（原地改成功时即原列表，
     * 不可变时为新列表）；候选不是文件夹列表时返回 null。
     */
    private fun processFolderList(list: List<*>, folderCls: Class<*>, where: String): List<*>? {
        val first = list.firstOrNull { it != null } ?: return null
        if (!folderCls.isInstance(first)) return null
        val c = cfg
        // 夹内排序（组装点兜底：覆盖构造后才填充 apps 的情况）
        if (c.folderAppOrder.isNotEmpty()) {
            val f = idField
            if (f != null) {
                list.forEach { model ->
                    if (model == null || !folderCls.isInstance(model)) return@forEach
                    val id = runCatching { f.getInt(model) }.getOrNull() ?: return@forEach
                    val order = c.folderAppOrder[id] ?: return@forEach
                    appsListOf(model)?.let { sortAppsInPlace(it, order, id) }
                }
            }
        }
        if (c.folderOrder.isEmpty()) return list
        val f = idField ?: run {
            Lg.i("folder order: id field not calibrated yet, skip at $where")
            return list
        }
        val rank = HashMap<Int, Int>()
        c.folderOrder.forEachIndexed { i, id -> rank[id] = i }
        val sorted = list.sortedWith(Comparator { a, b ->
            val ra = if (a == null) Int.MAX_VALUE else rank[runCatching { f.getInt(a) }.getOrNull() ?: -1] ?: Int.MAX_VALUE
            val rb = if (b == null) Int.MAX_VALUE else rank[runCatching { f.getInt(b) }.getOrNull() ?: -1] ?: Int.MAX_VALUE
            ra.compareTo(rb)
        })
        if (sorted == list) return list
        return try {
            @Suppress("UNCHECKED_CAST")
            val m = list as MutableList<Any?>
            m.clear()
            m.addAll(sorted)
            Lg.i("folder order applied ($where): ${sorted.map { runCatching { f.getInt(it!!) }.getOrNull() }}")
            list
        } catch (t: Throwable) {
            Lg.i("folder order: list immutable at $where, use copy")
            ArrayList(sorted)
        }
    }

    // ------------------------------------------------------------------ 从右侧滑入
    /**
     * MainViewManager.f(transY) 通过 mainView.setTranslationY(height + transY) 驱动上滑进入。
     * 开关打开时把纵向位移换成等比例的横向位移。
     */
    private fun hookSlideFromRight() = safe("MainView.setTranslationY") {
        val mainView = XposedHelpers.findClass(MAIN_VIEW, cl)
        XposedHelpers.findAndHookMethod(View::class.java, "setTranslationY", Float::class.javaPrimitiveType,
            before("setTranslationY") { p ->
                val v = p.thisObject as View
                if (!mainView.isInstance(v)) return@before
                if (!cfg.slideFromRight) {
                    if (v.translationX != 0f) v.translationX = 0f
                    return@before
                }
                val h = v.height
                val w = v.width
                if (h <= 0 || w <= 0) return@before
                val y = p.args[0] as Float
                val frac = (y / h).coerceIn(0f, 1f)
                v.translationX = frac * w
                p.args[0] = 0f
            })
    }

    // ------------------------------------------------------------------ 右滑关闭
    private const val LIB_WORKSPACE = "com.hihonor.intelligent.feature.workspace.presentation.library.HiLibraryWorkSpace"

    private var gDownX = 0f
    private var gDownY = 0f
    private var gDecided = false
    private var gClosing = false
    private var gDownTime = -1L

    /**
     * 资源库窗口根 HiLibraryWorkSpace：原生的关闭手势是“内容在顶部时下拉”，
     * 由 BaseWorkSpace.onInterceptTouchEvent → determineStartScroll 拦截，再在 onTouchEvent 里按 Y 位移跟手、松手时按速度/进度吸附。
     * 这里把“手指从左往右”的横向手势换算成等量的下拉（Y = 按下点 + 右移距离），
     * 并让 determineStartScroll 在这种手势下直接返回 true，从而复用原生的跟手 + 吸附 + 关闭流程。
     */
    private fun hookSwipeToClose() {
        val ws = try {
            XposedHelpers.findClass(LIB_WORKSPACE, cl)
        } catch (t: Throwable) {
            synchronized(HookReport) { HookReport.failed += "HiLibraryWorkSpace(class)" }
            Lg.e("HiLibraryWorkSpace not found", t)
            return
        }
        safe("HiLibraryWorkSpace.dispatchTouchEvent(swipeRightToClose)") {
            XposedHelpers.findAndHookMethod(ws, "dispatchTouchEvent", MotionEvent::class.java,
                before("libDispatchTouchEvent") { p ->
                    val ev = p.args[0] as? MotionEvent ?: return@before
                    val v = p.thisObject as ViewGroup
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            gDownX = ev.x; gDownY = ev.y; gDownTime = ev.downTime
                            gDecided = false; gClosing = false
                            return@before
                        }
                    }
                    if (ev.downTime != gDownTime) return@before
                    if (!gClosing && !gDecided && ev.actionMasked == MotionEvent.ACTION_MOVE) {
                        if (!cfg.rightEntry) { gDecided = true; return@before }
                        val dx = ev.x - gDownX
                        val dy = ev.y - gDownY
                        val slop = ViewConfiguration.get(v.context).scaledTouchSlop.toFloat()
                        if (dx > slop * 1.5f && dx > abs(dy) * 1.5f) {
                            gDecided = true
                            val why = blockReason(v, ev)
                            if (why != null) {
                                Lg.i("swipeClose: skip ($why) dx=$dx dy=$dy")
                            } else {
                                gClosing = true
                                v.requestDisallowInterceptTouchEvent(false)
                                Lg.i("swipeClose: START dx=$dx dy=$dy")
                            }
                        } else if (abs(dy) > slop * 1.5f || dx < -slop * 1.5f) {
                            gDecided = true // 纵向滚动 / 反方向：不处理
                            Lg.d("swipeClose: not horizontal-right, ignore dx=$dx dy=$dy")
                        }
                    }
                    if (gClosing) {
                        val c = MotionEvent.obtain(ev)
                        c.setLocation(gDownX, gDownY + max(0f, ev.x - gDownX))
                        p.args[0] = c
                        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                            Lg.i("swipeClose: release dx=${ev.x - gDownX}")
                            gClosing = false
                        }
                    }
                })
        }
        safe("HiLibraryWorkSpace.determineStartScroll(swipeRightToClose)") {
            XposedHelpers.findAndHookMethod(ws, "determineStartScroll", MotionEvent::class.java,
                before("determineStartScroll") { p ->
                    if (gClosing) p.result = true
                })
        }
    }

    // ------------------------------------------------------------------ 顶部下滑开面板
    private var pDownX = 0f
    private var pDownY = 0f
    private var pDownTime = -1L
    private var pDecided = false
    private var pFired = false
    private var pDragDownTime = -1L
    private var pDragEngaged = false

    /**
     * 资源库内容在顶部时原生“下拉回桌面”：BaseWorkSpace.onInterceptTouchEvent 里
     * determineStartScroll 返回 true 后工作区接管手势跟手拖动、松手关闭。
     * 这里在同一条 dispatchTouchEvent 上观察：determineStartScroll 已对本条手势
     * 返回 true（即原生关闭拖动已接管）、手指下滑过阈值且纵向占优时，按按下点
     * 左右半屏展开通知中心 / 控制中心，并把本条手势余下事件改写为 ACTION_CANCEL，
     * 让工作区取消拖动、不再关闭回桌面。任一环节失败都放行原生行为。
     */
    private fun hookTopPullPanel() {
        val ws = try {
            XposedHelpers.findClass(LIB_WORKSPACE, cl)
        } catch (t: Throwable) {
            synchronized(HookReport) { HookReport.failed += "HiLibraryWorkSpace(class,topPull)" }
            Lg.e("HiLibraryWorkSpace not found (topPull)", t)
            return
        }
        safe("HiLibraryWorkSpace.determineStartScroll(topPullObserve)") {
            XposedHelpers.findAndHookMethod(ws, "determineStartScroll", MotionEvent::class.java,
                after("determineStartScrollObserve") { p ->
                    val ev = p.args[0] as? MotionEvent ?: return@after
                    if (p.result == true) {
                        pDragDownTime = ev.downTime
                        pDragEngaged = true
                    }
                })
        }
        safe("HiLibraryWorkSpace.dispatchTouchEvent(topPullPanel)") {
            XposedHelpers.findAndHookMethod(ws, "dispatchTouchEvent", MotionEvent::class.java,
                before("topPullDispatch") { p ->
                    val ev = p.args[0] as? MotionEvent ?: return@before
                    val v = p.thisObject as ViewGroup
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            pDownX = ev.x; pDownY = ev.y; pDownTime = ev.downTime
                            pDecided = false; pFired = false
                            return@before
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (pFired) {
                                val c = MotionEvent.obtain(ev)
                                c.action = MotionEvent.ACTION_CANCEL
                                p.args[0] = c
                                Lg.i("topPull: stream end rewritten to CANCEL")
                            }
                            if (ev.downTime == pDownTime) { pFired = false; pDecided = true }
                            return@before
                        }
                    }
                    if (ev.downTime != pDownTime) return@before
                    if (pFired) {
                        val c = MotionEvent.obtain(ev)
                        c.action = MotionEvent.ACTION_CANCEL
                        p.args[0] = c
                        return@before
                    }
                    if (pDecided || ev.actionMasked != MotionEvent.ACTION_MOVE) return@before
                    if (!cfg.topPullPanel) { pDecided = true; return@before }
                    val dy = ev.y - pDownY
                    val dx = ev.x - pDownX
                    val slop = ViewConfiguration.get(v.context).scaledTouchSlop.toFloat()
                    if (dy > slop * 3f && dy > abs(dx) * 1.5f) {
                        pDecided = true
                        val engaged = pDragEngaged && pDragDownTime == ev.downTime
                        Lg.i("topPull: candidate dy=$dy dx=$dx down=($pDownX,$pDownY) closeDragEngaged=$engaged")
                        if (!engaged) return@before
                        val why = blockReason(v, ev)
                        if (why != null) {
                            Lg.i("topPull: skip ($why)")
                            return@before
                        }
                        val left = pDownX < v.width / 2f
                        if (expandPanel(v.context, left)) {
                            pFired = true
                            val c = MotionEvent.obtain(ev)
                            c.action = MotionEvent.ACTION_CANCEL
                            p.args[0] = c
                            Lg.i("topPull: FIRED side=${if (left) "left->notifications" else "right->settings(control center)"} dy=$dy")
                        }
                    } else if (dy < -slop * 1.5f || abs(dx) > slop * 1.5f) {
                        pDecided = true // 上滑 / 横向：不处理
                    }
                })
        }
    }

    /** 在 hiboard 进程内反射 StatusBarManager 展开面板；成功返回 true，失败打日志并放行。 */
    private fun expandPanel(ctx: Context, notifications: Boolean): Boolean {
        val method = if (notifications) "expandNotificationsPanel" else "expandSettingsPanel"
        return try {
            val sbm = ctx.getSystemService(Context.STATUS_BAR_SERVICE)
                ?: run { Lg.e("topPull: STATUS_BAR_SERVICE is null"); return false }
            XposedHelpers.callMethod(sbm, method)
            Lg.i("topPull: $method invoked ok")
            true
        } catch (t: Throwable) {
            Lg.e("topPull: $method FAILED (fail-open)", t)
            false
        }
    }

    /** 返回不应接管的原因；null 表示可以关闭 */
    private fun blockReason(root: View, ev: MotionEvent): String? {
        if (ev.pointerCount > 1) return "multi touch"
        // 菜单展开 / 拖动文件夹（HiLibraryWorkSpace 的 isOpenMenu / isFolderDragIng，混淆名 k / l）
        for ((name, label) in listOf("isOpenMenu" to "menu open", "k" to "menu open", "isFolderDragIng" to "folder dragging", "l" to "folder dragging")) {
            try {
                val f = XposedHelpers.findField(root.javaClass, name)
                if (f.type == Boolean::class.javaPrimitiveType && f.getBoolean(root)) return label
            } catch (_: Throwable) {
            }
        }
        // 展开的文件夹内左右翻页优先
        if (findShown(root, "ExpandFolderView", 0)) return "expanded folder shown"
        return null
    }

    private fun findShown(v: View, simpleName: String, depth: Int): Boolean {
        if (depth > 40) return false
        if (v.javaClass.simpleName == simpleName && v.isShown) return true
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                if (findShown(v.getChildAt(i) ?: continue, simpleName, depth + 1)) return true
            }
        }
        return false
    }
}
