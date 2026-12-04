package com.better.heybox.hooks

import android.app.Activity
import android.app.Application
import android.content.pm.PackageInfo
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.Window
import android.widget.Toast
import com.better.heybox.App
import com.better.heybox.ForegroundTracker
import com.better.heybox.LogRecorder
import com.better.heybox.MainModule
import com.better.heybox.liquidglass.WindowImmersiveController
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean

class GeneralHook(private val module: MainModule) {

    fun install(cl: ClassLoader) {
        hookFullImmersive(cl)
        hookNavBarColorGuard(cl)
        hookImageViewerDialog(cl)
        hookVersionNotice(cl)
        hookUpdateBlocking(cl)
        hookFakeNotification(cl)
    }

    private fun hookFakeNotification(cl: ClassLoader) {
        try {
            val nm = Class.forName("android.app.NotificationManager", false, cl)
            val m = nm.getDeclaredMethod("areNotificationsEnabled")
            module.hook(m).intercept { chain ->
                if (module.isEnabled(App.KEY_FAKE_NOTIFICATION, false)) {
                    java.lang.Boolean.TRUE
                } else {
                    chain.proceed()
                }
            }
            module.logd(Log.INFO, MainModule.TAG, "✔ 伪装通知权限 Hook 已安装")
        } catch (t: Throwable) {
            module.logd(Log.ERROR, MainModule.TAG, "✘ 伪装通知权限 Hook 失败", t)
        }
    }

    /**
     * fork 定制：导航条沉浸做全界面（v0.10.1 分级）。
     * v0.10.0 对所有页面都做全量沉浸（清零导航条 inset），把搜索页的
     * 布局顶坏了（顶部搜索框消失）。改为分级：类名像图片/媒体查看页的
     * 做全量，其余页面只做轻量沉浸（透明导航条、不动 inset）；
     * 窗口重新获得焦点时再补一次，防止页面自己重置窗口标志。
     *
     * 工具箱版补强（v1.7.4）：冷启动首个窗口在 onResume 即时应用后，
     * 宿主自己的首帧初始化（底栏/皮肤等）会把窗口标志覆写回去，
     * 表现为「第一次进入底栏有实色带、切个页面回来才沉浸」。故除
     * onResume / onWindowFocusChanged(true) 的即时应用外，再排
     * decorView attach、下一帧与 350ms 后三档幂等补设（与掌盟沉浸
     * 控制器的多点重设做法对齐）；WindowImmersiveController 的
     * apply 本身幂等（原始窗口状态只在首次捕获），重复应用无副作用。
     *
     * 工具箱版补强（v1.11.18）：新增「小程序档」（自独立版
     * BetterHeybox v0.10.4 验通后合入）。主界面的 media/轻量两档
     * 与落法一字不动；小程序档是新增档位：类名命中小程序关键词、
     * 或 decor 里有占大半屏的 WebView（小黑盒「小程序」是 heybox-h5
     * 的 H5 工具页、宿主是通用 WebView 容器，类名无关键词可猜）时，
     * 登记该窗口并走全量沉浸（魔方自己的 WindowImmersiveController
     * .apply，与 media 档同路，不搬独立版的落法）。onResume 当场
     * decor 可能还没量出尺寸，全屏 WebView 判定靠既有 350ms 补设点
     * 重跑 applyImmersiveGraded 时以真实尺寸重判（等价于独立版的
     * 400ms 延迟重判，不另加计时器）。颜色守卫见 hookNavBarColorGuard，
     * 只作用于已登记的小程序窗口，与主界面两档互不干扰。
     */
    private fun hookFullImmersive(cl: ClassLoader) {
        try {
            val activityClass = Class.forName("android.app.Activity", false, cl)
            val onResume = activityClass.getDeclaredMethod("onResume")
            module.hook(onResume).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.instanceOrNull as? Activity
                if (activity != null) {
                    applyImmersiveGraded(activity)
                    scheduleImmersiveReapply(activity)
                }
                result
            }
            val onFocus = activityClass.getDeclaredMethod(
                "onWindowFocusChanged", Boolean::class.javaPrimitiveType
            )
            module.hook(onFocus).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.instanceOrNull as? Activity
                val hasFocus = chain.arg(0) as? Boolean
                if (activity != null && hasFocus == true) {
                    applyImmersiveGraded(activity)
                    scheduleImmersiveReapply(activity)
                }
                result
            }
            // WARN 级：Logs.shouldLog 在 Release 只放行 WARN 以上，
            // INFO 的安装行在真机 LSPosed 日志里看不见（独立版 v0.10.4 教训）。
            module.logd(Log.WARN, MainModule.TAG, "✔ 全界面导航条沉浸 Hook 已安装（fork 定制）")
        } catch (t: Throwable) {
            module.logd(Log.ERROR, MainModule.TAG, "✘ 全界面导航条沉浸 Hook 失败", t)
        }
    }

    private fun applyImmersiveGraded(activity: Activity) {
        if (activity.javaClass.name.startsWith("com.better.heybox")) {
            return
        }
        val name = activity.javaClass.name.lowercase()
        val appletLike = APPLET_KEYWORDS.any { name.contains(it) }
        val mediaLike = MEDIA_KEYWORDS.any { name.contains(it) }
        // 小程序档（v1.11.18 合入，自独立版 v0.10.4）：类名无关键词的
        // 通用 WebView 容器靠类名猜不到，改为按视图内容定档——decor
        // 里有占大半屏的 WebView 即按小程序档做全量沉浸。判定顺序与
        // 独立版对齐：关键词 → 全屏 WebView → media → 轻量；media 与
        // 轻量两档的落法与改前完全一致，未被小程序档触碰。
        val webLike = !appletLike && !mediaLike && hasFullScreenWebView(activity)
        if (appletLike || webLike) {
            // 小程序容器走轻量沉浸时内容不往导航条下铺、底部呈实色带；
            // 全量版透明导航条 + 清导航条 inset 才铺到底。落法用魔方
            // 自己的 WindowImmersiveController.apply（与 media 档同路）。
            registerAppletWindow(activity)
            WindowImmersiveController.apply(activity)
        } else if (mediaLike) {
            WindowImmersiveController.apply(activity)
        } else {
            WindowImmersiveController.applyLite(activity)
        }
        logTier(activity, appletLike, mediaLike, webLike)
    }

    /** decor 里是否有占大半屏的 WebView（全页 H5 容器的特征）。 */
    private fun hasFullScreenWebView(activity: Activity): Boolean {
        return try {
            val decor = activity.window?.decorView ?: return false
            val dw = decor.width
            val dh = decor.height
            if (dw <= 0 || dh <= 0) {
                return false
            }
            val stack = ArrayDeque<View>()
            stack.addLast(decor)
            var guard = 0
            var found = false
            while (stack.isNotEmpty() && guard++ < 600) {
                val v = stack.removeLast()
                if (v.javaClass.name.contains("WebView") &&
                    v.width >= dw * 0.85 && v.height >= dh * 0.5
                ) {
                    found = true
                    break
                }
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
                }
            }
            found
        } catch (t: Throwable) {
            false
        }
    }

    private fun registerAppletWindow(activity: Activity) {
        try {
            val window = activity.window ?: return
            APPLET_WINDOWS[window] = activity.javaClass.name
        } catch (ignored: Throwable) {
        }
    }

    /**
     * 分级结果打点（自独立版 v0.10.4）：同一类档位变化时才打，避免
     * onResume 时 decor 还没量出尺寸、先误判轻量后不再出声。用 WARN
     * 过 Logs.shouldLog 的 Release 闸；module.logd 在魔方内经 YLog
     * 垫片同时写 logcat 与 LSPosed 日志（双通道），带宿主类名。
     */
    private fun logTier(
        activity: Activity, appletLike: Boolean, mediaLike: Boolean, webLike: Boolean
    ) {
        val cls = activity.javaClass.name
        val tier = when {
            appletLike -> "全量(小程序关键词)"
            webLike -> "全量(全屏WebView)"
            mediaLike -> "全量(媒体页)"
            else -> "轻量"
        }
        if (TIER_LOGGED[cls] == tier) {
            return
        }
        TIER_LOGGED[cls] = tier
        val process = try {
            Application.getProcessName() ?: "?"
        } catch (t: Throwable) {
            "?"
        }
        module.logd(
            Log.WARN, MainModule.TAG,
            "沉浸分级：$cls [进程 $process] -> $tier，导航条颜色=#" +
                Integer.toHexString(activity.window?.navigationBarColor ?: 0)
        )
    }

    /**
     * 导航条颜色守卫（自独立版 v0.10.4，v1.11.18 合入）：小程序框架
     * 会在沉浸生效后把自己窗口的导航条颜色重置成实色（页面加载/焦点
     * 变化时），这里 hook Window.setNavigationBarColor：仅对已登记的
     * 小程序窗口，试图设非透明色时一律改透明并打一行日志（含宿主
     * 类名）。未登记的窗口（主界面 media/轻量两档、图片 Dialog 等）
     * 一律原样放行，守卫不触碰它们——与主界面沉浸的隔离点在此。
     * 魔方版沉浸无开关常开，故不带独立版的 GlassConfig 开关门控。
     */
    private fun hookNavBarColorGuard(cl: ClassLoader) {
        try {
            val windowClass = Class.forName("android.view.Window", false, cl)
            val setter = windowClass.getDeclaredMethod(
                "setNavigationBarColor", Int::class.javaPrimitiveType
            )
            module.hook(setter).intercept { chain ->
                val window = chain.instanceOrNull as? Window
                val color = chain.arg(0) as? Int
                val owner = if (window != null) APPLET_WINDOWS[window] else null
                if (window != null && owner != null && color != null &&
                    color != Color.TRANSPARENT
                ) {
                    if (GUARD_LOGGED_WINDOWS.add(window)) {
                        module.logd(
                            Log.WARN, MainModule.TAG,
                            "小程序导航条颜色重置已拦截：$owner 试图设为 #" +
                                Integer.toHexString(color) + "，已改透明"
                        )
                    }
                    chain.proceed(arrayOf<Any?>(Color.TRANSPARENT))
                } else {
                    chain.proceed()
                }
            }
            module.logd(Log.WARN, MainModule.TAG, "✔ 小程序导航条颜色守卫 Hook 已安装（fork 定制）")
        } catch (t: Throwable) {
            module.logd(Log.ERROR, MainModule.TAG, "✘ 小程序导航条颜色守卫 Hook 失败", t)
        }
    }

    /** 已挂 attach 监听的 Activity（防重复注册，弱引用不留引用链）。 */
    private val immersiveAttachHooked: MutableSet<Activity> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Activity, Boolean>()))

    /** 给首窗排队补设沉浸：attach 时、下一帧、350ms 后各补一次。 */
    private fun scheduleImmersiveReapply(activity: Activity) {
        try {
            val decor = activity.window?.decorView ?: return
            if (immersiveAttachHooked.add(activity)) {
                decor.addOnAttachStateChangeListener(object :
                    View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            applyImmersiveGraded(activity)
                        }
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                    }
                })
            }
            decor.post {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    applyImmersiveGraded(activity)
                }
            }
            decor.postDelayed({
                if (!activity.isFinishing && !activity.isDestroyed) {
                    applyImmersiveGraded(activity)
                }
            }, 350L)
        } catch (t: Throwable) {
            module.logd(Log.WARN, MainModule.TAG, "沉浸补设排队失败", t)
        }
    }

    /**
     * fork 定制：查看图片若是全屏 Dialog（独立 Window），Activity 级
     * 沉浸够不着、底部会留黑条。这里 hook Dialog.show，对全屏且含
     * 大图/翻页容器的 Dialog 单独给它的 Window 做全量沉浸。
     */
    private fun hookImageViewerDialog(cl: ClassLoader) {
        try {
            val dialogClass = Class.forName("android.app.Dialog", false, cl)
            val show = dialogClass.getDeclaredMethod("show")
            module.hook(show).intercept { chain ->
                val result = chain.proceed()
                val dialog = chain.instanceOrNull as? android.app.Dialog
                val window = dialog?.window
                val decor = window?.decorView
                if (window != null && decor != null) {
                    decor.post {
                        if (isMediaViewer(decor)) {
                            WindowImmersiveController.applyToWindow(window)
                        }
                    }
                    decor.postDelayed({
                        if (isMediaViewer(decor)) {
                            WindowImmersiveController.applyToWindow(window)
                        }
                    }, 350L)
                }
                result
            }
            module.logd(Log.INFO, MainModule.TAG, "✔ 图片查看 Dialog 沉浸 Hook 已安装（fork 定制）")
        } catch (t: Throwable) {
            module.logd(Log.ERROR, MainModule.TAG, "✘ 图片查看 Dialog 沉浸 Hook 失败", t)
        }
    }

    private fun isMediaViewer(decor: View): Boolean {
        try {
            val metrics = decor.resources.displayMetrics
            if (decor.width < metrics.widthPixels * 0.85 ||
                decor.height < metrics.heightPixels * 0.85
            ) {
                return false
            }
            var hasMedia = false
            var hasInput = false
            val stack = ArrayDeque<View>()
            stack.addLast(decor)
            var guard = 0
            while (stack.isNotEmpty() && guard++ < 600) {
                val v = stack.removeLast()
                val cn = v.javaClass.name
                if (cn.contains("ViewPager") ||
                    (v is android.widget.ImageView &&
                        v.width >= decor.width * 0.8 &&
                        v.height >= decor.height * 0.5)
                ) {
                    hasMedia = true
                }
                if (v is android.widget.EditText) {
                    hasInput = true
                }
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
                }
            }
            return hasMedia && !hasInput
        } catch (t: Throwable) {
            return false
        }
    }

    private fun hookVersionNotice(cl: ClassLoader) {
        try {
            val baseActivity = Class.forName("com.max.hbcommon.base.BaseActivity", false, cl)
            val onResume = baseActivity.getDeclaredMethod("onResume")
            module.hook(onResume).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.instanceOrNull as? Activity
                if (activity != null) {
                    ForegroundTracker.onActivityResumed(activity)
                    com.better.heybox.SessionGuard.heartbeat()
                    val decor: View = activity.window.decorView
                    decor.postDelayed({ showVersionNotice(activity, cl) }, 600L)
                }
                result
            }
            module.logd(Log.INFO, MainModule.TAG, "✔ Heybox 版本检测 Hook 已安装")
        } catch (t: Throwable) {
            module.logd(Log.ERROR, MainModule.TAG, "✘ Heybox 版本检测 Hook 失败", t)
        }
    }

    private fun showVersionNotice(activity: Activity, cl: ClassLoader) {
        LogRecorder.setContext(activity)
        if (activity.isFinishing || VERSION_NOTICE_SHOWN.get()) {
            return
        }
        var version = "unknown"
        try {
            val info: PackageInfo =
                activity.packageManager.getPackageInfo(MainModule.TARGET_PKG, 0)
            val name = info.versionName
            if (name != null) {
                version = name
            }
        } catch (t: Throwable) {
            module.logd(Log.WARN, MainModule.TAG, "读取 Heybox 版本失败", t)
            return
        }
        if (MainModule.SUPPORTED_HEYBOX_VERSIONS.contains(version) ||
            !VERSION_NOTICE_SHOWN.compareAndSet(false, true)
        ) {
            return
        }

        val message = "BetterHeybox 支持 Heybox " +
                MainModule.SUPPORTED_HEYBOX_VERSIONS.joinToString(" / ") + "，当前检测到 $version"
        // 工具箱版定制：不再弹版本警告提示——小黑盒版本漂移是常态，
        // 每次进入都弹一次悬浮提示纯属打扰（小乐 2026-11-23 点名去掉）。
        // 版本检测与本条日志保留不动，hook 安装与防降级逻辑不受影响。
        module.logd(Log.WARN, MainModule.TAG, message)
    }

    private fun hookUpdateBlocking(cl: ClassLoader) {
        try {
            val manager = Class.forName("com.max.xiaoheihe.utils.AppUpdateManager", false, cl)
            var updateEntry: Method? = null
            for (method in manager.declaredMethods) {
                if (method.name == "P" && method.parameterCount == 1 &&
                    method.parameterTypes[0] == java.lang.Boolean::class.java
                ) {
                    updateEntry = method
                    break
                }
            }
            if (updateEntry == null) {
                module.logd(Log.WARN, MainModule.TAG, "✘ 未找到 AppUpdateManager.P(Boolean)")
                return
            }
            module.hook(updateEntry).intercept { chain ->
                if (module.isEnabled(App.KEY_BLOCK_UPDATE, false)) {
                    module.logd(Log.INFO, MainModule.TAG, "已屏蔽 Heybox 更新入口 AppUpdateManager.P()")
                    return@intercept chain.instanceOrNull
                }
                chain.proceed()
            }
            module.logd(Log.INFO, MainModule.TAG, "✔ Heybox 更新屏蔽 Hook 已安装")
        } catch (t: Throwable) {
            module.logd(Log.ERROR, MainModule.TAG, "✘ Heybox 更新屏蔽 Hook 失败", t)
        }
    }

    companion object {
        private val MEDIA_KEYWORDS = listOf(
            "image", "photo", "preview", "gallery", "media", "picture", "browse"
        )
        private val APPLET_KEYWORDS = listOf(
            "applet", "miniprogram", "miniapp", "finclip", "finogeeks",
            "weapp", "wxapp"
        )
        private val TIER_LOGGED: MutableMap<String, String> =
            Collections.synchronizedMap(HashMap())
        private val APPLET_WINDOWS: MutableMap<Window, String> =
            Collections.synchronizedMap(WeakHashMap())
        private val GUARD_LOGGED_WINDOWS: MutableSet<Window> =
            Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
        private val VERSION_NOTICE_SHOWN = AtomicBoolean(false)
        private val DOWNGRADE_NOTICE_SHOWN = AtomicBoolean(false)
        private val UPDATE_NOTICE_SHOWN = AtomicBoolean(false)
        private val NOTICE_CALLBACKS = ArrayList<Pair<Application, Application.ActivityLifecycleCallbacks>>()

        @JvmStatic
        fun notifyDowngraded(app: Any?) =
            notifyOnce(app, DOWNGRADE_NOTICE_SHOWN, "BetterHeybox 已停用：模块过时，请更新模块后重启小黑盒")

        @JvmStatic
        fun notifyModuleUpdated(app: Any?) =
            notifyOnce(app, UPDATE_NOTICE_SHOWN, "模块已更新，建议重启小黑盒以完整生效")

        private fun notifyOnce(app: Any?, guard: AtomicBoolean, message: String) {
            val application = app as? Application ?: return
            lateinit var callbacks: Application.ActivityLifecycleCallbacks
            callbacks = object : Application.ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityResumed(activity: Activity) {
                    removeNoticeCallback(application, this)
                    if (!guard.compareAndSet(false, true)) {
                        return
                    }
                    try {
                        val toastUtil = Class.forName(
                            "com.max.hbutils.utils.f", false, activity.classLoader
                        )
                        val showBottomHint = toastUtil.getDeclaredMethod("d", String::class.java)
                        showBottomHint.invoke(null, message)
                    } catch (t: Throwable) {
                        Toast.makeText(activity.applicationContext, message, Toast.LENGTH_LONG).show()
                    }
                }

                override fun onActivityPaused(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            }
            synchronized(NOTICE_CALLBACKS) {
                NOTICE_CALLBACKS.add(application to callbacks)
            }
            application.registerActivityLifecycleCallbacks(callbacks)
        }

        private fun removeNoticeCallback(
            application: Application,
            callbacks: Application.ActivityLifecycleCallbacks
        ) {
            synchronized(NOTICE_CALLBACKS) {
                NOTICE_CALLBACKS.remove(application to callbacks)
            }
            try {
                application.unregisterActivityLifecycleCallbacks(callbacks)
            } catch (ignored: Throwable) {
            }
        }

        @JvmStatic
        fun shutdown() {
            val callbacks = synchronized(NOTICE_CALLBACKS) {
                ArrayList(NOTICE_CALLBACKS).also { NOTICE_CALLBACKS.clear() }
            }
            for ((application, callback) in callbacks) {
                try {
                    application.unregisterActivityLifecycleCallbacks(callback)
                } catch (ignored: Throwable) {
                }
            }
        }
    }
}
