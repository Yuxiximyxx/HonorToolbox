package io.github.yuxiximyxx.honortoolbox.shuqipure

import android.app.Activity
import android.app.AndroidAppHelper
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.widget.TabHost
import java.util.Collections
import java.util.WeakHashMap
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 书旗净化（适配书旗 12.7.3.271 / vc350）：去广告 + 界面精简
 * + 跟随系统日夜模式。分析证据见仓内 docs/analysis.md。
 *
 * v1.0.1 新增五项（均为小乐框选点名，证据见 docs/analysis.md
 * 第 9~13 节，目标类/方法/字段均经 dexdump 核对 dex 真名）：
 * 隐藏追剧页签、隐藏猜你喜欢、隐藏阅读页会员横条、
 * 阅读页显示系统导航条并沉浸、底栏页签自定义隐藏。
 *
 * v1.0.2 两项（证据见 docs/analysis.md 第 14~15 节）：
 * 隐藏书架「去【历史】」入口卡（数据层摘除）；阅读页导航条
 * 改全路径覆盖（v1.0.1 只拦 ReadViewManager 一个视图、且没
 * 摘 IMMERSIVE 位、show 时机又赶在宿主 post 的重设 runnable
 * 之前，真机未生效）——本版按阅读窗口登记 + 任意承载视图的
 * flags 改写 + InsetsController.hide 拦截 + 获焦/恢复后
 * 延迟补设四路并行，每路日志带 path 标记。
 *
 * 纪律（WeTypeEnterSend 教训）：
 * - 每条 hook 独立安装、独立 try/catch：某条目标类/方法解析失败
 *   只废它自己并打日志，绝不带崩其余 hook，更不许把宿主带崩；
 * - 全部 fail-open：hook 内的任何异常都吞掉放行宿主原行为，
 *   模块失效时书旗与原版完全一致；
 * - 开关经 [ShuqiConfig] 走 Provider 直供（3 秒缓存），改开关
 *   不用强停书旗（最迟 3 秒在下个决策点生效）。
 *
 * 作用域：仅 com.shuqi.controller。会员解锁由 HookVip 负责，
 * 本模块不碰任何会员逻辑。
 *
 * v1.11.22（魔方）：导航条沉浸从阅读页扩到全局——开关
 * clean_reader_nav_bar 不改名改键、语义扩权：新增全局层
 * （12b 节，path=global/global-flags/paragraph/dialog）
 * 覆盖宿主全部非阅读页 Activity 窗口与 Dialog 窗口，段评
 * 弹层 CommentContainerDialog（本质是 translucent 主题的
 * Activity）重点覆盖；阅读页原四路覆盖保留为强化层，两
 * 层按窗口登记表分工、不重复打架。证据见 ShuqiPure 仓
 * docs/analysis.md 第 16 节。
 *
 * v1.11.20 合入魔方：独立版 ShuqiPure v1.0.2 的全部 hook
 * 逐字移植，仅底座适配——入口改由 ToolboxHook 按宿主包名
 * 分发到 [install]、配置 Provider 换工具箱侧
 * [ShuqiConfigProvider]、日志改走魔方双通道（[ShuqiPure]
 * 标记与 path 打点保留）；无总开关、各功能开关即门控，
 * 不经 FeatureGate（同 SearchAlias/BetterHeybox 合入口径）。
 * 独立版的配置不迁移，需在魔方「书旗净化」子页里重设。
 */
object ShuqiPureHook {

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PACKAGE) return
        val cl = lpparam.classLoader
        log("hook loading in ${lpparam.packageName}")
        install("splash_cold") { hookSplashCold(cl) }
        install("splash_hot") { hookSplashHot(cl) }
        install("reader_insert") { hookReaderInsert(cl) }
        install("reader_banner") { hookReaderBanner(cl) }
        install("bookshelf_banner") { hookBookshelfBanner(cl) }
        install("bookshelf_promo") { hookBookshelfPromo(cl) }
        install("follow_night") { hookFollowNight(cl) }
        install("tab_badges") { hookTabBadges(cl) }
        install("drama_tab") { hookDramaTab(cl) }
        install("guess_like") { hookGuessLike(cl) }
        install("history_card") { hookHistoryCard(cl) }
        install("reader_vip_bar") { hookReaderVipBar(cl) }
        install("reader_nav_bar") { hookReaderNavBar(cl) }
        install("global_nav_bar") { hookGlobalNavBar(cl) }
        install("tab_hide") { hookTabHide(cl) }
    }

    // ---------- 基础设施 ----------

    private fun install(name: String, block: () -> Unit) {
        try {
            block()
            log("hook $name installed")
        } catch (t: Throwable) {
            log("hook $name FAILED: ${t.javaClass.name}: ${t.message}")
        }
    }

    private fun log(msg: String) {
        // 魔方双通道：logcat 与 LSPosed 日志各写一份，
        // [ShuqiPure] 标记与 path 打点与独立版一致保留。
        try {
            Log.i("ShuqiPure", msg)
        } catch (t: Throwable) {
            // ignore
        }
        try {
            XposedBridge.log("[ShuqiPure] $msg")
        } catch (t: Throwable) {
            // ignore
        }
    }

    /** 当前开关值；拿不到 Application 时回落默认值（与设置页首屏一致）。 */
    private fun cfg(key: String): Boolean {
        val ctx: Context? = try {
            AndroidAppHelper.currentApplication()
        } catch (t: Throwable) {
            null
        }
        return if (ctx != null) ShuqiConfig.enabled(ctx, key)
        else ShuqiConfig.DEFAULTS[key] ?: false
    }

    // ---------- 1. 冷启开屏广告 ----------

    /**
     * SplashPage#N() 仅凭 com.shuqi.splash.a#g()（策略数据就绪）
     * 决定是否展示冷启开屏；让它恒 false，宿主自己走无广告分支。
     */
    private fun hookSplashCold(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.splash.a", cl)
        XposedBridge.hookAllMethods(clazz, "g", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_AD_SPLASH_COLD)) param.setResult(false)
                } catch (t: Throwable) {
                    log("splash_cold decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 2. 热启/解锁开屏广告 ----------

    /** HotSplashActivity 进门即 finish（它自身的早退路径同款）。 */
    private fun hookSplashHot(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.splash.HotSplashActivity", cl)
        XposedHelpers.findAndHookMethod(
            clazz, "onCreate", Bundle::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_SPLASH_HOT)) {
                            (param.thisObject as? Activity)?.finish()
                            log("hot splash finished on create")
                        }
                    } catch (t: Throwable) {
                        log("splash_hot decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 3. 阅读器动态插页广告 ----------

    /**
     * com.shuqi.reader.ad.b#e0 是阅读器动态插页的拦截器闸门，
     * 恒返回 ACTION_NOT_INSERT（宿主自带的「替换成正文」分支）。
     */
    private fun hookReaderInsert(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.reader.ad.b", cl)
        val actionClass = XposedHelpers.findClass(
            "com.shuqi.reader.ad.DynamicInsertAdPageInterceptor\$InterceptAction", cl,
        )
        val notInsert = actionClass.enumConstants?.firstOrNull {
            (it as? Enum<*>)?.name == "ACTION_NOT_INSERT"
        } ?: throw IllegalStateException("ACTION_NOT_INSERT not found")
        XposedBridge.hookAllMethods(clazz, "e0", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_AD_READER_INSERT)) {
                        param.setResult(notInsert)
                    }
                } catch (t: Throwable) {
                    log("reader_insert decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 4. 阅读器横幅广告 ----------

    /** ReadBannerAdContainerView#h 是横幅绑定入口，跳过即不渲染。 */
    private fun hookReaderBanner(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.reader.ad.ReadBannerAdContainerView", cl,
        )
        val adDataClass = XposedHelpers.findClass(
            "com.aliwx.android.ad.data.NativeAdData", cl,
        )
        XposedHelpers.findAndHookMethod(
            clazz, "h", adDataClass, String::class.java,
            android.view.ViewGroup::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_READER_BANNER)) param.setResult(null)
                    } catch (t: Throwable) {
                        log("reader_banner decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 5. 书架横幅广告 ----------

    /** BsBannerAdContainer#w 是书架 header 广告的数据绑定入口。 */
    private fun hookBookshelfBanner(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.bookshelf.ad.ui.BsBannerAdContainer", cl,
        )
        val adDataClass = XposedHelpers.findClass(
            "com.aliwx.android.ad.data.NativeAdData", cl,
        )
        XposedHelpers.findAndHookMethod(
            clazz, "w", adDataClass,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_BOOKSHELF_BANNER)) param.setResult(null)
                    } catch (t: Throwable) {
                        log("bookshelf_banner decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 6. 书架推广横幅 ----------

    /** HomeBookShelfState#showGenerAndBannerInfo 是书架推广横幅的展示入口。 */
    private fun hookBookshelfPromo(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.bookshelf.home.HomeBookShelfState", cl,
        )
        XposedHelpers.findAndHookMethod(
            clazz, "showGenerAndBannerInfo",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_BOOKSHELF_PROMO)) param.setResult(null)
                    } catch (t: Throwable) {
                        log("bookshelf_promo decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 7. 跟随系统日夜模式 ----------

    /**
     * 宿主自带跟随引擎（nf.a#b），门控是落盘键的读取口
     * com.shuqi.common.i#A()（默认 false）。模块开关开时让 A()
     * 恒 true，宿主引擎即在每个 Activity 创建时按系统状态对齐、
     * 系统切换时经 onConfigurationChanged 实时跟随——全程走宿主
     * 自己的切换入口（SkinHelper 皮肤切换），本模块不碰资源。
     * 另对 nf.a#b 前后做皮肤夜间态对比，变化时打一行跟随日志。
     */
    private fun hookFollowNight(cl: ClassLoader) {
        val settings = XposedHelpers.findClass("com.shuqi.common.i", cl)
        XposedBridge.hookAllMethods(settings, "A", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_FOLLOW_SYSTEM_NIGHT)) param.setResult(true)
                } catch (t: Throwable) {
                    log("follow_night gate failed: ${t.message}")
                }
            }
        })

        val skinHelper = XposedHelpers.findClass(
            "com.shuqi.platform.skin.SkinHelper", cl,
        )
        val engine = XposedHelpers.findClass("nf.a", cl)
        XposedBridge.hookAllMethods(engine, "b", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    val activity = param.args.getOrNull(0) as? Activity ?: return
                    val night = XposedHelpers.callStaticMethod(
                        skinHelper, "n0", activity,
                    ) as? Boolean
                    if (night != null) {
                        param.setObjectExtra(EXTRA_SKIN_NIGHT_BEFORE, night)
                    }
                } catch (t: Throwable) {
                    // 观测失败不影响跟随本身，静默
                }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    if (!cfg(ShuqiConfig.KEY_FOLLOW_SYSTEM_NIGHT)) return
                    val before = param.getObjectExtra(EXTRA_SKIN_NIGHT_BEFORE)
                        as? Boolean ?: return
                    val activity = param.args.getOrNull(0) as? Activity ?: return
                    val config = param.args.getOrNull(1) as? Configuration ?: return
                    val after = XposedHelpers.callStaticMethod(
                        skinHelper, "n0", activity,
                    ) as? Boolean ?: return
                    if (before != after) {
                        val systemNight =
                            (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                                Configuration.UI_MODE_NIGHT_YES
                        log(
                            "follow system: system=${if (systemNight) "night" else "day"}" +
                                " -> applied (skin night=$after)",
                        )
                    }
                } catch (t: Throwable) {
                    // 观测失败不影响跟随本身，静默
                }
            }
        })
    }

    // ---------- 8. 底栏角标/红点精简 ----------

    /**
     * HomeTabHostView 的 T/U/V 分别驱动底栏「new」标记、数字角标、
     * 未读计数的显隐状态；开关开时把入参改成隐藏。
     */
    private fun hookTabBadges(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.home.HomeTabHostView", cl)
        val boolHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_CLEAN_TAB_BADGES) && param.args.size >= 2) {
                        param.args[1] = false
                    }
                } catch (t: Throwable) {
                    log("tab_badges decision failed: ${t.message}")
                }
            }
        }
        XposedBridge.hookAllMethods(clazz, "T", boolHook)
        XposedBridge.hookAllMethods(clazz, "U", boolHook)
        XposedBridge.hookAllMethods(clazz, "V", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_CLEAN_TAB_BADGES) && param.args.size >= 2) {
                        param.args[1] = 0
                    }
                } catch (t: Throwable) {
                    log("tab_badges(V) decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 9. 隐藏「追剧」页签（v1.0.1） ----------

    /**
     * 书架页顶部三页签（书架/历史/追剧）由
     * HomeBookShelfState#createTabInfos() 一处组装 TabInfo 列表，
     * ViewPager 页与页签条都从这张表派生。after 里把 id="drama"
     * 的条目从返回列表中摘除，页与页签同步少一个，索引由宿主
     * 按剩余条目重排，不会错位；默认选中走宿主自己的
     * lastTab/default 逻辑（drama 不在表内即不会被选中）。
     */
    private fun hookDramaTab(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.bookshelf.home.HomeBookShelfState", cl,
        )
        XposedBridge.hookAllMethods(clazz, "createTabInfos", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    if (!cfg(ShuqiConfig.KEY_CLEAN_HIDE_DRAMA_TAB)) return
                    val list = param.result as? MutableList<*> ?: return
                    val iterator = list.iterator()
                    var removed = false
                    while (iterator.hasNext()) {
                        val item = iterator.next() ?: continue
                        val id = XposedHelpers.callMethod(item, "getId") as? String
                        if (id == "drama") {
                            iterator.remove()
                            removed = true
                        }
                    }
                    if (removed) log("drama tab removed from bookshelf tabs")
                } catch (t: Throwable) {
                    log("drama_tab decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 10. 隐藏「猜你喜欢」（v1.0.1） ----------

    /**
     * 书架书单下方的整块推荐区是 UC 模板流：宿主在
     * BookShelfDoubleColumnsLayout#C0() 里把模板视图（字段 C，
     * com.aliwx.android.template.core.d0）挂到列表下方，模板
     * 数据到达时内部监听器 $l#c(...) 把它置 VISIBLE 并把
     * 字段 F（有模板数据）置 true；无数据时宿主自己就置 GONE。
     * 本 hook 只做一件事：开关开时在这两个时机之后把 C 压回
     * GONE 并清 F，让宿主其余逻辑（编辑态显隐等）也以为没数据。
     * 视图不移除、数据不动，关掉开关后下个数据事件即恢复。
     */
    private fun hookGuessLike(cl: ClassLoader) {
        val layoutClass = XposedHelpers.findClass(
            "com.shuqi.bookshelf.ui.BookShelfDoubleColumnsLayout", cl,
        )
        XposedHelpers.findAndHookMethod(
            layoutClass, "C0",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    applyGuessLikeHidden(param.thisObject)
                }
            },
        )
        val listenerClass = XposedHelpers.findClass(
            "com.shuqi.bookshelf.ui.BookShelfDoubleColumnsLayout\$l", cl,
        )
        val stateClass = XposedHelpers.findClass(
            "com.aliwx.android.template.source.TemplateResource\$State", cl,
        )
        val resourceClass = XposedHelpers.findClass(
            "com.aliwx.android.template.source.TemplateResource", cl,
        )
        XposedHelpers.findAndHookMethod(
            listenerClass, "c", stateClass, resourceClass,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        val outer = XposedHelpers.getObjectField(param.thisObject, "a")
                        applyGuessLikeHidden(outer)
                    } catch (t: Throwable) {
                        log("guess_like state apply failed: ${t.message}")
                    }
                }
            },
        )
    }

    private fun applyGuessLikeHidden(layout: Any?) {
        try {
            if (layout == null) return
            if (!cfg(ShuqiConfig.KEY_CLEAN_HIDE_GUESS_LIKE)) return
            val templateView = XposedHelpers.getObjectField(layout, "C") as? View
                ?: return
            if (templateView.visibility != View.GONE) {
                templateView.visibility = View.GONE
                log("guess-like template view hidden")
            }
            XposedHelpers.setBooleanField(layout, "F", false)
        } catch (t: Throwable) {
            log("guess_like apply failed: ${t.message}")
        }
    }

    // ---------- 14. 隐藏书架「去【历史】」入口卡（v1.0.2） ----------

    /**
     * 书架书单末尾那张「去【历史】看更多书籍」卡是 RecyclerView
     * 的一个条目：适配器 com.shuqi.bookshelf.ui.c（dex 真名，
     * BookShelfStateAdapter）在 D(List, boolean, boolean,
     * boolean) 里组装数据，第 3 个 boolean 是「主书架（未过滤）
     * 时追加入口条目」的闸门（主书架调用点
     * BookShelfDoubleColumnsLayout$c#onExecute 传的是任务 d 的
     * z11=未过滤标志）——内部 i() 据此在书目后追加 type 13
     * （列表模式，AddBtnListModeViewHolder）/ type 3（格子模式）
     * 的入口条目。before 里把该参数压成 false，条目根本不进
     * 数据列表：不渲染、不占位，比视图层 GONE 更干净。
     * 另外两个调用点（书架过滤页、分组详情页）同过此闸，语义
     * 一致，一并受益。证据见 docs/analysis.md 第 14 节。
     */
    private fun hookHistoryCard(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.bookshelf.ui.c", cl)
        XposedHelpers.findAndHookMethod(
            clazz, "D",
            List::class.java,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (!cfg(ShuqiConfig.KEY_CLEAN_HIDE_HISTORY_CARD)) return
                        if (param.args.getOrNull(2) == true) {
                            param.args[2] = false
                            log("history card suppressed at adapter data gate")
                        }
                    } catch (t: Throwable) {
                        log("history_card decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 11. 隐藏阅读页底部会员横条（v1.0.1） ----------

    /**
     * 阅读页底部信息行中间的运营文案（「会员全场免广告…>>」）
     * 来自 FooterTextPresenter（dex 真名 com.shuqi.reader.x）
     * 的 a(MarkInfo, boolean): BottomTip —— 宿主 ShuqiFooterView
     * 拿到 null 时自走空分支：中间容器 GONE、不占位，左侧
     * 电量/时间与右侧进度是独立视图不受影响（方法本身在无
     * 数据时也返回 null，null 是宿主的正常态）。
     */
    private fun hookReaderVipBar(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.reader.x", cl)
        XposedBridge.hookAllMethods(clazz, "a", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_CLEAN_HIDE_READER_VIP_BAR)) {
                        param.setResult(null)
                    }
                } catch (t: Throwable) {
                    log("reader_vip_bar decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 12. 阅读页显示系统导航条并沉浸（v1.0.2 全路径覆盖） ----------

    /** 阅读窗口登记表（弱引用；供 flags/insets/window-flags 三路做作用域判定）。 */
    private val readerDecorViews: MutableSet<View> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<View, Boolean>()),
        )
    private val readerWindows: MutableSet<Window> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<Window, Boolean>()),
        )

    /** path 日志去重表：同一 key 的相同消息只打一次，防刷屏。 */
    private val lastPathLog = HashMap<String, String>()

    private fun logPath(key: String, msg: String) {
        val full = "reader nav bar: $msg"
        synchronized(lastPathLog) {
            if (lastPathLog[key] == full) return
            lastPathLog[key] = full
        }
        log(full)
    }

    /**
     * 导航条相关的 flags 改写：摘 HIDE_NAVIGATION / LOW_PROFILE /
     * IMMERSIVE / IMMERSIVE_STICKY，补 LAYOUT_HIDE_NAVIGATION
     * （条保持显示、正文铺到其下）。FULLSCREEN 位（状态栏）是
     * 宿主自己的全屏设置 territory，按 v1.0.1 口径不动。
     */
    private fun rewriteNavFlags(old: Int): Int =
        (old and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION.inv() and
            View.SYSTEM_UI_FLAG_LOW_PROFILE.inv() and
            View.SYSTEM_UI_FLAG_IMMERSIVE.inv() and
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY.inv()) or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

    /** 视图是否位于阅读窗口内：先查 decor 登记表，再沿 context 链找阅读 Activity。 */
    private fun isReaderWindowView(view: View, readActivityClass: Class<*>): Boolean {
        val root = view.rootView
        if (root != null && readerDecorViews.contains(root)) return true
        var ctx: Context? = view.context
        while (ctx != null) {
            if (readActivityClass.isInstance(ctx)) return true
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return false
    }

    private fun registerReaderWindow(activity: Activity) {
        try {
            val window = activity.window ?: return
            readerWindows.add(window)
            try {
                readerDecorViews.add(window.decorView)
            } catch (t: Throwable) {
                // decor 尚未生成时跳过，onResume 还会再登记
            }
        } catch (t: Throwable) {
            log("reader_nav_bar register failed: ${t.message}")
        }
    }

    /**
     * 获焦/恢复后的补设：立即一遍 + 延迟 400ms 一遍（宿主在
     * onWindowFocusChanged 里是把 F5/I5 以 runnable post 到
     * handler 上重设 flags 的，同步 show 会被它盖掉——v1.0.1
     * 就死在这里）。补设内容：decor flags 再改写、导航条颜色
     * 压透明、关对比度衬底、insetsController 显式 show，并把
     * 生效后的 decorVis 与 navVisible 打进日志供定案。
     */
    private fun scheduleReaderNavReapply(activity: Activity, source: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            registerReaderWindow(activity)
            val decor = activity.window?.decorView ?: return
            decor.post { applyReaderNavNow(activity, "reapply-$source") }
            decor.postDelayed(
                { applyReaderNavNow(activity, "reapply-$source-delayed") }, 400L,
            )
        } catch (t: Throwable) {
            log("reader_nav_bar reapply schedule failed: ${t.message}")
        }
    }

    private fun applyReaderNavNow(activity: Activity, tag: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            val window = activity.window ?: return
            val decor = window.decorView ?: return
            val before = decor.systemUiVisibility
            val after = rewriteNavFlags(before)
            if (after != before) decor.systemUiVisibility = after
            window.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            var navVisible = "unknown"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.show(WindowInsets.Type.navigationBars())
                navVisible = try {
                    decor.rootWindowInsets
                        ?.isVisible(WindowInsets.Type.navigationBars())
                        ?.toString() ?: "unknown"
                } catch (t: Throwable) {
                    "unknown"
                }
            }
            logPath(
                "reapply",
                "path=reapply tag=$tag decorVis=$after navVisible=$navVisible",
            )
        } catch (t: Throwable) {
            log("reader_nav_bar reapply failed: ${t.message}")
        }
    }

    /** 从 InsetsController 的 mHost（ViewRootImpl）解析其 decorView。 */
    private fun resolveInsetsHostDecor(controller: Any): View? {
        return try {
            val host = XposedHelpers.getObjectField(controller, "mHost")
                ?: return null
            XposedHelpers.callMethod(host, "getView") as? View
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * v1.0.2 全路径覆盖（审计证据见 docs/analysis.md 第 15 节）。
     * dex 全量枚举定案：阅读窗口里写 systemUiVisibility 的只有
     * ReadViewManager（经 j0.s/F、BaseReadActivity$16、Y4）与
     * decorView（SystemBarTintManager）；全仓没有任何
     * WindowInsetsController.hide(navigationBars/systemBars)
     * 调用点、阅读链也不设 FLAG_FULLSCREEN。但本机（Honor）
     * 上述 flags 里根本没有 HIDE_NAVIGATION，手势条照样消失，
     * 且 v1.0.1 的单点改写未生效——本版四路并行：
     * path=flags 阅读窗口内任意视图（含 decor）的 flags 改写；
     * path=insets-hide 框架 InsetsController.hide 拦截（保险）；
     * path=window-flags 阅读窗口的 FLAG_FULLSCREEN 仅观测打点；
     * path=reapply onResume/获焦后立即+延迟补设并回读生效状态。
     * 状态栏行为（宿主全屏设置）仍不动。
     */
    private fun hookReaderNavBar(cl: ClassLoader) {
        val readActivityClass = XposedHelpers.findClass(
            "com.shuqi.y4.activity.BaseReadActivity", cl,
        )

        // 登记与补设触发点（挂 Activity 基类，按实例过滤到阅读页）
        val registerHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val activity = param.thisObject as? Activity ?: return
                if (readActivityClass.isInstance(activity)) {
                    registerReaderWindow(activity)
                }
            }
        }
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onCreate", Bundle::class.java, registerHook,
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onResume",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (readActivityClass.isInstance(activity)) {
                        scheduleReaderNavReapply(activity, "resume")
                    }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onWindowFocusChanged",
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.getOrNull(0) != true) return
                    val activity = param.thisObject as? Activity ?: return
                    if (readActivityClass.isInstance(activity)) {
                        scheduleReaderNavReapply(activity, "focus")
                    }
                }
            },
        )

        // path=flags：阅读窗口内任意视图的 setSystemUiVisibility 改写
        XposedHelpers.findAndHookMethod(
            View::class.java, "setSystemUiVisibility",
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                        val view = param.thisObject as? View ?: return
                        if (!isReaderWindowView(view, readActivityClass)) return
                        val old = param.args[0] as Int
                        val rewritten = rewriteNavFlags(old)
                        if (rewritten != old) {
                            param.args[0] = rewritten
                            logPath(
                                "flags-${view.javaClass.name}",
                                "path=flags carrier=${view.javaClass.simpleName}" +
                                    " $old -> $rewritten",
                            )
                        }
                    } catch (t: Throwable) {
                        log("reader_nav_bar flags decision failed: ${t.message}")
                    }
                }
            },
        )

        // path=insets-hide：框架 InsetsController.hide 拦截（仅阅读窗口、仅导航条位）
        try {
            val insetsControllerClass = XposedHelpers.findClass(
                "android.view.InsetsController", cl,
            )
            XposedBridge.hookAllMethods(
                insetsControllerClass, "hide",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                            val mask = param.args.getOrNull(0) as? Int ?: return
                            val navType = WindowInsets.Type.navigationBars()
                            if (mask and navType == 0) return
                            val decor = resolveInsetsHostDecor(param.thisObject)
                            if (decor == null) {
                                logPath(
                                    "insets-unscoped",
                                    "path=insets-hide unscoped mask=$mask" +
                                        " (host decor unresolved, fail-open)",
                                )
                                return
                            }
                            if (!readerDecorViews.contains(decor)) return
                            val newMask = mask and navType.inv()
                            if (newMask == 0) {
                                param.setResult(null)
                                logPath(
                                    "insets-hide",
                                    "path=insets-hide blocked mask=$mask",
                                )
                            } else {
                                param.args[0] = newMask
                                logPath(
                                    "insets-hide",
                                    "path=insets-hide stripped nav mask=$mask -> $newMask",
                                )
                            }
                        } catch (t: Throwable) {
                            log("reader_nav_bar insets decision failed: ${t.message}")
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("reader_nav_bar insets hook unavailable: ${t.message}")
        }

        // path=insets-hide-compat：androidx Compat 的 hide 仅打点（实际拦截在框架层）
        try {
            val compatClass = XposedHelpers.findClass(
                "androidx.core.view.WindowInsetsControllerCompat", cl,
            )
            XposedBridge.hookAllMethods(
                compatClass, "hide",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val mask = param.args.getOrNull(0) as? Int ?: return
                            if (mask and WindowInsets.Type.navigationBars() != 0) {
                                logPath(
                                    "insets-compat",
                                    "path=insets-hide-compat mask=$mask (log only)",
                                )
                            }
                        } catch (t: Throwable) {
                            // 打点失败静默
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("reader_nav_bar insets-compat hook unavailable: ${t.message}")
        }

        // path=window-flags：阅读窗口的 FLAG_FULLSCREEN 仅观测（审计显示阅读链不设它）
        try {
            val fullscreenFlag = 0x00000400 // WindowManager.LayoutParams.FLAG_FULLSCREEN
            XposedHelpers.findAndHookMethod(
                Window::class.java, "setFlags",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val window = param.thisObject as? Window ?: return
                            if (!readerWindows.contains(window)) return
                            val flags = param.args.getOrNull(0) as? Int ?: return
                            val mask = param.args.getOrNull(1) as? Int ?: return
                            if (mask and fullscreenFlag != 0 &&
                                flags and fullscreenFlag != 0
                            ) {
                                logPath(
                                    "winflags",
                                    "path=window-flags FLAG_FULLSCREEN set" +
                                        " on reader window (observed only)",
                                )
                            }
                        } catch (t: Throwable) {
                            // 观测失败静默
                        }
                    }
                },
            )
            XposedHelpers.findAndHookMethod(
                Window::class.java, "addFlags",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val window = param.thisObject as? Window ?: return
                            if (!readerWindows.contains(window)) return
                            val flags = param.args.getOrNull(0) as? Int ?: return
                            if (flags and fullscreenFlag != 0) {
                                logPath(
                                    "winflags",
                                    "path=window-flags FLAG_FULLSCREEN added" +
                                        " on reader window (observed only)",
                                )
                            }
                        } catch (t: Throwable) {
                            // 观测失败静默
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("reader_nav_bar window-flags hook unavailable: ${t.message}")
        }
    }

    // ---------- 12b. 全局导航条沉浸（v1.11.22；开关 clean_reader_nav_bar 扩权） ----------

    /** 全局层登记表（弱引用）：非阅读页 Activity 窗口与宿主 Dialog 窗口。 */
    private val globalWindows: MutableSet<Window> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<Window, Boolean>()),
        )
    private val globalDecorViews: MutableSet<View> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<View, Boolean>()),
        )

    /** 全局层日志去重表（与阅读页 lastPathLog 分开，文案前缀不同）。 */
    private val lastGlobalLog = HashMap<String, String>()

    private fun logGlobal(key: String, msg: String) {
        val full = "global nav bar: $msg"
        synchronized(lastGlobalLog) {
            if (lastGlobalLog[key] == full) return
            lastGlobalLog[key] = full
        }
        log(full)
    }

    /** 沿 context 链找 Activity（找不到返回 null，调用方 fail-open 跳过）。 */
    private fun contextActivity(context: Context?): Activity? {
        var ctx = context
        while (ctx != null) {
            if (ctx is Activity) return ctx
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return null
    }

    /** 窗口归属者简名（日志用）：decor 的 context 链上的 Activity 类简名。 */
    private fun ownerName(decor: View): String {
        val activity = contextActivity(decor.context) ?: return "unknown"
        return activity.javaClass.simpleName
    }

    private fun registerGlobalWindow(window: Window) {
        try {
            globalWindows.add(window)
            try {
                globalDecorViews.add(window.decorView)
            } catch (t: Throwable) {
                // decor 尚未生成时跳过，后续补设时机还会再登记
            }
        } catch (t: Throwable) {
            log("global_nav_bar register failed: ${t.message}")
        }
    }

    /**
     * 全局层单次应用：导航条颜色/分隔线压透明、关对比度衬底、
     * decor 只「补」LAYOUT_HIDE_NAVIGATION | LAYOUT_STABLE
     * （背景延伸铺满导航条之下），不摘宿主任何既有位——普通
     * 页面的全屏/隐藏语义保持宿主原样，阅读页的摘位强化仍
     * 由阅读页层（12 节）独占。
     */
    private fun applyGlobalNavToWindow(window: Window, tag: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            val decor = window.decorView ?: return
            registerGlobalWindow(window)
            val before = decor.systemUiVisibility
            val after = before or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            if (after != before) decor.systemUiVisibility = after
            window.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.navigationBarDividerColor = Color.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            val owner = ownerName(decor)
            logGlobal(
                "apply-$tag-$owner",
                "path=global tag=$tag owner=$owner" +
                    " decorVis=$after navColor=${window.navigationBarColor}",
            )
        } catch (t: Throwable) {
            log("global_nav_bar apply failed: ${t.message}")
        }
    }

    /** 获焦/恢复后的补设：立即一遍 + 延迟 400ms 一遍（同阅读页层的抗覆盖时序）。 */
    private fun scheduleGlobalNavApply(activity: Activity, source: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            val window = activity.window ?: return
            registerGlobalWindow(window)
            val decor = window.decorView ?: return
            decor.post { applyGlobalNavToWindow(window, "global-$source") }
            decor.postDelayed(
                { applyGlobalNavToWindow(window, "global-$source-delayed") }, 400L,
            )
        } catch (t: Throwable) {
            log("global_nav_bar schedule failed: ${t.message}")
        }
    }

    /**
     * v1.11.22 全局层（证据见 ShuqiPure 仓 docs/analysis.md
     * 第 16 节）。开关仍是 clean_reader_nav_bar（不改名
     * 改键、免迁移），语义从「阅读页」扩到「全应用」：
     * - path=global：宿主进程内全部非阅读页 Activity 的
     *   onCreate 登记 + onResume/获焦补设（立即+400ms）；
     * - path=global-flags：已登记窗口内 setSystemUiVisibility
     *   持久化，只补 LAYOUT_HIDE_NAVIGATION 防宿主后续写
     *   flags 把铺底位冲掉（阅读窗口登记在阅读页层名下，
     *   本层主动跳过，两层不打架）；
     * - path=paragraph：段评弹层 CommentContainerDialog
     *   本质是 Activity（Theme.ActivityDialogStyle2，
     *   translucent 对话框主题），onCreate 后立即应用一次
     *   （赶在首帧前）+ 400ms 延迟再应用，专治截图里的
     *   底部白色实带；其 onResume 由 path=global 通用路覆盖；
     * - path=dialog：宿主 Dialog.show() 后对对话框窗口同
     *   做颜色/衬底处理（owner 不是 Activity 的不碰）。
     * 本层只在书旗进程内安装，输入法等系统级窗口在别的
     * 进程，天然不在作用域内；判定拿不准一律 fail-open。
     */
    private fun hookGlobalNavBar(cl: ClassLoader) {
        val readActivityClass = try {
            XposedHelpers.findClass("com.shuqi.y4.activity.BaseReadActivity", cl)
        } catch (t: Throwable) {
            log("global_nav_bar reader class unresolved (treat all as global): ${t.message}")
            null
        }
        fun isReaderActivity(activity: Activity): Boolean =
            readActivityClass?.isInstance(activity) == true

        // path=global：生命周期登记与补设（按实例跳过阅读页）
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onCreate", Bundle::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (!isReaderActivity(activity)) {
                        activity.window?.let { registerGlobalWindow(it) }
                    }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onResume",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (!isReaderActivity(activity)) {
                        scheduleGlobalNavApply(activity, "resume")
                    }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onWindowFocusChanged",
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.getOrNull(0) != true) return
                    val activity = param.thisObject as? Activity ?: return
                    if (!isReaderActivity(activity)) {
                        scheduleGlobalNavApply(activity, "focus")
                    }
                }
            },
        )

        // path=global-flags：已登记的全局窗口内 flags 持久化（只补铺底位）
        XposedHelpers.findAndHookMethod(
            View::class.java, "setSystemUiVisibility",
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                        val view = param.thisObject as? View ?: return
                        val root = view.rootView ?: return
                        if (readerDecorViews.contains(root)) return
                        if (!globalDecorViews.contains(root)) return
                        val old = param.args[0] as Int
                        val rewritten = old or
                            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        if (rewritten != old) {
                            param.args[0] = rewritten
                            logGlobal(
                                "flags-${view.javaClass.name}",
                                "path=global-flags carrier=${view.javaClass.simpleName}" +
                                    " $old -> $rewritten",
                            )
                        }
                    } catch (t: Throwable) {
                        log("global_nav_bar flags decision failed: ${t.message}")
                    }
                }
            },
        )

        // path=paragraph：段评弹层（Activity 形态）创建即应用 + 延迟补设
        try {
            val paragraphClass = XposedHelpers.findClass(
                "com.shuqi.platform.comment.comment.container.CommentContainerDialog", cl,
            )
            XposedHelpers.findAndHookMethod(
                paragraphClass, "onCreate", Bundle::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        val window = activity.window ?: return
                        applyGlobalNavToWindow(window, "paragraph-create")
                        try {
                            window.decorView.postDelayed(
                                {
                                    applyGlobalNavToWindow(
                                        window, "paragraph-delayed",
                                    )
                                }, 400L,
                            )
                        } catch (t: Throwable) {
                            // 延迟补设失败不影响立即应用
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("global_nav_bar paragraph hook unavailable: ${t.message}")
        }

        // path=dialog：宿主 Dialog 窗口同处理（owner 必须是 Activity）
        try {
            XposedHelpers.findAndHookMethod(
                Dialog::class.java, "show",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val dialog = param.thisObject as? Dialog ?: return
                            if (contextActivity(dialog.context) == null) return
                            val window = dialog.window ?: return
                            applyGlobalNavToWindow(window, "dialog")
                        } catch (t: Throwable) {
                            log("global_nav_bar dialog decision failed: ${t.message}")
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("global_nav_bar dialog hook unavailable: ${t.message}")
        }
    }

    // ---------- 13. 底栏页签自定义隐藏（v1.0.1） ----------

    /**
     * 主界面底栏由 TabHostView 按 tag 管理页签：条目视图在
     * B() 里以 setTag(tag) 标记、点击经 Indicator 内的 tag
     * 字符串分发（TabHostView$b），页面状态也按 tag 存取——
     * 宿主全程不按位置索引绑页面。因此隐藏落法只把条目视图
     * 置 GONE（LinearLayout 权重自动把宽度分给剩余条目），
     * 不删数据、不动条目顺序，剩余页签点击与页面对应零错位；
     * 关掉隐藏开关后在下个装配/恢复时机自动恢复 VISIBLE。
     * 装配点：TabHostView#Y（列表装配/重装配）、#K（构造期
     * 初始装配）、HomeTabHostView#onAttachedToWindow 与 #r
     * （宿主恢复点，顺带让改开关切回首页即生效）。
     * 书架（tag_bookshelf）是主页，不提供隐藏开关。
     */
    private fun hookTabHide(cl: ClassLoader) {
        val tabHostViewClass = XposedHelpers.findClass(
            "com.shuqi.android.ui.tabhost.TabHostView", cl,
        )
        val applyHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                applyTabVisibility(param.thisObject)
            }
        }
        XposedHelpers.findAndHookMethod(
            tabHostViewClass, "Y",
            List::class.java, Boolean::class.javaPrimitiveType, applyHook,
        )
        XposedHelpers.findAndHookMethod(tabHostViewClass, "K", applyHook)
        val homeTabHostClass = XposedHelpers.findClass(
            "com.shuqi.home.HomeTabHostView", cl,
        )
        XposedHelpers.findAndHookMethod(
            homeTabHostClass, "onAttachedToWindow", applyHook,
        )
        XposedHelpers.findAndHookMethod(homeTabHostClass, "r", applyHook)
        XposedHelpers.findAndHookMethod(
            homeTabHostClass, "onAttachedToWindow",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        val host = param.thisObject as? View ?: return
                        // 初始装配可能晚于 attach 一个布局周期，补一次延迟应用
                        host.post { applyTabVisibility(host) }
                    } catch (t: Throwable) {
                        log("tab_hide post apply failed: ${t.message}")
                    }
                }
            },
        )
    }

    private fun hiddenTabTags(): Set<String> {
        val out = HashSet<String>(4)
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_BOOKSTORE)) out.add("tag_bookstore")
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_WELFARE)) out.add("tag_welfare")
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_CATEGORY)) out.add("tag_category")
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_PERSONAL)) out.add("tag_personal")
        return out
    }

    private fun applyTabVisibility(host: Any?) {
        try {
            val tabHost = host as? TabHost ?: return
            val widget = try {
                tabHost.tabWidget
            } catch (t: Throwable) {
                null
            } ?: return
            val hidden = hiddenTabTags()
            for (i in 0 until widget.childCount) {
                val child = widget.getChildAt(i) ?: continue
                val tag = child.tag as? String ?: continue
                if (tag !in MANAGED_TAB_TAGS) continue
                val target = if (tag in hidden) View.GONE else View.VISIBLE
                if (child.visibility != target) {
                    child.visibility = target
                    log("tab $tag visibility -> ${if (target == View.GONE) "GONE" else "VISIBLE"}")
                }
            }
        } catch (t: Throwable) {
            log("tab_hide apply failed: ${t.message}")
        }
    }

    // 独立版里这组常量在 companion object 中；合入后本类已是
    // object，常量直接平铺（值一字未动，同 SearchAlias 合入先例）。
    private const val TARGET_PACKAGE = "com.shuqi.controller"
    private const val EXTRA_SKIN_NIGHT_BEFORE = "shuqipure.skinNightBefore"

    /** 底栏可隐藏页签的 tag 全集（书架 tag_bookshelf 不在此列）。 */
    private val MANAGED_TAB_TAGS = setOf(
        "tag_bookstore", "tag_welfare", "tag_category", "tag_personal",
    )
}
