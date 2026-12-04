package io.github.yuxiximyxx.honortoolbox

import de.robv.android.xposed.IXposedHookInitPackageResources
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_InitPackageResources
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.yuxiximyxx.honortoolbox.betterheybox.BetterHeyboxHook
import io.github.yuxiximyxx.honortoolbox.inlinefill.InlineFillHook
import io.github.yuxiximyxx.honortoolbox.libraryplus.hook.LibraryPlusHook
import io.github.yuxiximyxx.honortoolbox.lockpanel.LockPanelHook
import io.github.yuxiximyxx.honortoolbox.magicpods.hook.MagicPodsHook
import io.github.yuxiximyxx.honortoolbox.magicxm4.hook.MagicXm4Hook
import io.github.yuxiximyxx.honortoolbox.navwake.NavWakeHook
import io.github.yuxiximyxx.honortoolbox.nighticon.NightIconHook
import io.github.yuxiximyxx.honortoolbox.palmpurify.PalmPurifyHook
import io.github.yuxiximyxx.honortoolbox.quickgesture.DockSidebarClientHook
import io.github.yuxiximyxx.honortoolbox.quickgesture.DockSidebarHook
import io.github.yuxiximyxx.honortoolbox.quickgesture.QuickGestureHook
import io.github.yuxiximyxx.honortoolbox.quickgesture.QuickGestureSideHook
import io.github.yuxiximyxx.honortoolbox.searchalias.SearchAliasHook
import io.github.yuxiximyxx.honortoolbox.shuqipure.ShuqiPureHook
import io.github.yuxiximyxx.honortoolbox.shadeclock.DeviceCenterPauseSignal
import io.github.yuxiximyxx.honortoolbox.shadeclock.ShadeClockHook
import io.github.yuxiximyxx.honortoolbox.wetypeglass.WetypeGlassHook

/**
 * 荣耀工具箱统一入口（传统 Xposed API）：按宿主包名把
 * handleLoadPackage 分发给各功能自己的 hook 安装器；功能在
 * 工具箱首页被关掉时，它的 hook 一概不装——对应宿主进程的
 * 行为与没装模块完全一致。
 *
 * 分发口径：
 * - com.android.systemui：通知中心主题（ShadeClock，总开关走
 *   FeatureGate）+ 长按导航条唤醒（NavWake，总开关在它自己的
 *   navwake.txt 里、默认开，全关时它内部不装任何 hook）；
 * - com.hihonor.systemui / com.hihonor.magicvoice / com.hihonor.brain：
 *   NavWake 的其余宿主（后两者只在探针模式下装东西）；
 * - com.hihonor.android.launcher：通知中心主题的桌面只读
 *   探针（ShadeClockHook 内部处理）+ 图标日夜切换
 *   （NightIcon，自带总开关在它自己的配置里，默认关）；
 * - com.hihonor.servicecenter：快服务手势改向
 *   （QuickGesture，自带总开关在它自己的配置里，默认关）；
 * - com.hihonor.android.launcher（同分支追加，v1.11.10）：
 *   手势改向的侧别截获（QuickGestureSideHook，给拉起快
 *   服务的 Intent 塞 mc_side，无自有开关、只记 diag）；
 * - com.hihonor.hndockbar（v1.11.10 新增）：AI 侧边栏
 *   调出（DockSidebarHook，进程内抓 DockBinder + 注册
 *   模块广播接收器，等快服务决策点的广播，无自有开关）；
 * - com.android.systemui（同分支追加，v1.11.14）：AI 侧
 *   边栏客户端接法 C（DockSidebarClientHook）——广播判
 *   死后改借 SystemUI 自家 NavDockBarController 的 AIDL
 *   代理呼出，DockSidebarHook 降为诊断保留；
 * - com.hihonor.android.launcher / com.hihonor.hiboard /
 *   com.hihonor.search：资源库增强（LibraryPlus，v1.3.0 合入；
 *   启动器分支与 ShadeClock 探针、NightIcon 并行安装）。
 * - com.hihonor.search（同分支追加）：应用别名（SearchAlias，
 *   v1.11.7 合入；ResultData 构造器 after 注入别名命中的应用，
 *   配置走 Provider 直供 + 3 秒缓存、无总开关不经
 *   FeatureGate，见 searchalias/SearchAliasHook）。
 * - com.tencent.qt.qtl：掌盟净化（PalmPurify，v1.6.0 合入；
 *   与资源库同口径不经 FeatureGate——原模块无总开关、各功能
 *   开关即门控，FilePrefs 现读；旧配置 hook 侧导出、设置
 *   子页导入，见 palmpurify/PalmMigration）。
 * - com.max.xiaoheihe：小黑盒增强（BetterHeybox，v1.7.0 合入；
 *   YukiHook 声明式 hook 经适配层译成传统 API、各功能开关
 *   即门控不经 FeatureGate，配置走 Provider 直供，见
 *   betterheybox/BetterHeyboxHook）。
 * - com.shuqi.controller：书旗净化（ShuqiPure，v1.11.20 合入；
 *   独立版 v1.0.2 全部 hook 逐字移植、各功能开关即门控不经
 *   FeatureGate，配置走 Provider 直供 + 3 秒缓存，见
 *   shuqipure/ShuqiPureHook）。
 * - com.tencent.wetype / com.bytedance.android.doubaoime：
 *   输入法玻璃（MOS液态输入，v1.8.0 合入；libxposed 现代 API
 *   经适配层译成传统 API、总开关即门控，配置走 Provider
 *   直供，见 wetypeglass/WetypeGlassHook）。
 * - com.android.systemui（同分支追加）：锁屏快捷面板
 *   （LockPanel，v1.9.0 合入；由 APK 反编译移植、hook 零
 *   改，原版即无条件安装、行为由配置内 master 门控，不经
 *   FeatureGate，配置走 Provider 直供，见
 *   lockpanel/LockPanelHook）。
 * - android（系统框架 / system_server）：内联填充的系统侧
 *   （KeyFill + WeTypeInline 渲染层，v1.11.0 合入；
 *   InputMethodInfo 闸门翻转 + 样式替换 + 渲染服务重定向；
 *   系统侧无门控、无条件安装且绝不读 Provider——启动早期
 *   同步 binder 调用会堵死主线程，v1.11.1 修复定案；
 *   总开关只管输入法侧，见 inlinefill/InlineFillHook）。
 * - com.tencent.wetype / com.xiaomi.type /
 *   com.sohu.inputmethod.sogou / com.baidu.input /
 *   com.iflytek.inputmethod / com.bytedance.android.doubaoime：
 *   内联填充的输入法侧（同上；按进程认领目标，微信/豆包
 *   进程里与输入法玻璃并行安装、hook 方法不重叠）。
 */
class ToolboxHook : IXposedHookLoadPackage, IXposedHookInitPackageResources {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // 工具箱自己的进程：只装一个激活标记 hook（LSPosed 把
        // 已启用模块注入它自己的应用进程时才会命中），供设置
        // 应用首页如实显示「LSPosed 已激活」。不碰任何功能分发。
        if (lpparam.packageName == "io.github.yuxiximyxx.honortoolbox") {
            runCatching {
                XposedHelpers.findAndHookMethod(
                    "io.github.yuxiximyxx.honortoolbox.ModuleActivation",
                    lpparam.classLoader,
                    "isActive",
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            param.result = true
                        }
                    },
                )
            }
            return
        }
        when (lpparam.packageName) {
            "android" -> {
                // 内联填充（KeyFill 合入，v1.11.0）：系统框架侧——
                // 闸门翻转/样式替换/渲染服务重定向，无条件
                // 安装、系统侧不读 Provider（v1.11.1 定案）
                InlineFillHook.installSystem(lpparam)
            }
            "com.android.systemui" -> {
                if (FeatureGate.isEnabled(FeatureGate.SHADE_CLOCK, true)) {
                    ShadeClockHook().handleLoadPackage(lpparam)
                }
                NavWakeHook.install(lpparam)
                // MagicPods（v1.4.0 合入）：状态栏耳机图标 + 控制中心
                // 降噪卡的 systemui 双装路径（原版同款，见 MagicPodsHook）
                MagicPodsHook.install(lpparam)
                // MagicXM4（v1.5.0 合入）：与 MagicPods 并行装载同一
                // 双装路径，各自按本方设备身份过滤，互不干扰
                MagicXm4Hook.install(lpparam)
                // 锁屏快捷面板（LockPanel 合入，v1.9.0）：原版入口
                // 无条件安装全部 hook、idle until cfg loads，与
                // 本分支既有 hook 并存不冲突，口径见文件头
                LockPanelHook().handleLoadPackage(lpparam)
                // AI 侧边栏客户端（接法 C，v1.11.14）：在本进程
                // 注册模块广播接收器，收到快服务决策点的广播后
                // 借宿主自家 sDockService 代理呼出侧边栏，无自
                // 有开关，见 DockSidebarClientHook
                DockSidebarClientHook.install(lpparam)
            }
            "com.android.bluetooth",
            "com.hihonor.audioaccessorymanager",
            "com.hihonor.imedia.sws",
            "com.hihonor.controlcenter" -> {
                // MagicPods（v1.4.0 合入）：蓝牙协议/设备中心卡片/
                // 荣耀耳机面板/SWS 占位，宿主分发在 MagicPodsHook 内
                MagicPodsHook.install(lpparam)
                // MagicXM4（v1.5.0 合入）：与 MagicPods 并行装载；
                // 蓝牙进程内两台耳机的分发合并口径见 MagicXm4Hook
                // 文件头（谓词互斥、键前缀与 SPP 通道隔离）
                MagicXm4Hook.install(lpparam)
                if (lpparam.packageName == "com.hihonor.controlcenter" &&
                    FeatureGate.isEnabled(FeatureGate.SHADE_CLOCK, true)
                ) {
                    // 设备中心退出返回控制中心（v1.11.19 合入）的
                    // 最早信号发送侧：设备中心页 onPause 且
                    // isFinishing 时发广播给 SystemUI 侧的
                    // DeviceCenterReturn；与接收侧同走通知中心
                    // 主题总开关门控，见 shadeclock/
                    // DeviceCenterPauseSignal。
                    DeviceCenterPauseSignal.install(lpparam) { message ->
                        ShadeClockHook.diag(message)
                    }
                }
            }
            "com.hihonor.systemui",
            "com.hihonor.magicvoice",
            "com.hihonor.brain" -> {
                // NavWake 的其余宿主：magicvoice/brain 只在探针模式下装东西，
                // 平时 NavWakeHook 内部直接返回、不装任何 hook
                NavWakeHook.install(lpparam)
            }
            "com.hihonor.android.launcher" -> {
                if (FeatureGate.isEnabled(FeatureGate.SHADE_CLOCK, true)) {
                    ShadeClockHook().handleLoadPackage(lpparam)
                }
                NightIconHook.install(lpparam)
                // 资源库增强（LibraryPlus 合入，v1.3.0）：自带作用域
                // 判断与主进程判断，配置无总开关、各项默认关/跟随，
                // 不经 FeatureGate（落盘语义与独立版一致）。
                LibraryPlusHook().handleLoadPackage(lpparam)
                // 快服务手势改向的侧别采集（v1.11.10 起，
                // v1.11.11 改走广播）：采集底角 DOWN 判定左右
                // 后发模块自有广播给快服务决策点，无自有开关，
                // 见 QuickGestureSideHook。
                QuickGestureSideHook.install(lpparam)
            }
            "com.hihonor.hndockbar" -> {
                // AI 侧边栏调出（v1.11.10）：进程内抓宿主
                // DockBinder + 注册模块广播接收器，等快服务
                // 决策点广播后调宿主自家 connect(侧别)，见
                // DockSidebarHook（接法 B 的 jadx 定案）。
                DockSidebarHook.install(lpparam)
            }
            "com.hihonor.hiboard",
            "com.hihonor.search" -> {
                LibraryPlusHook().handleLoadPackage(lpparam)
                if (lpparam.packageName == "com.hihonor.search") {
                    // 应用别名（SearchAlias 合入，v1.11.7）：只在
                    // 荣耀搜索进程装 ResultData 构造器注入 hook，
                    // 与资源库增强的 SearchHooks 同宿主并行、hook
                    // 点不重叠；配置经工具箱自己的 Provider 直供，
                    // 不经 FeatureGate（独立版无总开关，见
                    // searchalias/SearchAliasHook）。
                    SearchAliasHook.install(lpparam)
                }
            }
            "com.hihonor.servicecenter" -> {
                QuickGestureHook().handleLoadPackage(lpparam)
            }
            "com.tencent.qt.qtl" -> {
                // 掌盟净化（PalmPurify 合入，v1.6.0）：只在主进程
                // 装钩、各功能开关 FilePrefs 现读为门控，口径见
                // 文件头。
                PalmPurifyHook.install(lpparam)
            }
            "com.max.xiaoheihe" -> {
                // 小黑盒增强（BetterHeybox 合入，v1.7.0）：原模块
                // 在小黑盒全部进程装载（与原 Yuki 入口同口径），
                // 开关即门控、配置 Provider 现读，见 BetterHeyboxHook。
                BetterHeyboxHook.install(lpparam)
            }
            "com.shuqi.controller" -> {
                // 书旗净化（ShuqiPure 合入，v1.11.20）：独立版
                // v1.0.2 全部 hook 逐字移植，开关即门控、配置
                // Provider 直供 + 3 秒缓存，见 ShuqiPureHook。
                ShuqiPureHook.install(lpparam)
            }
            "com.tencent.wetype",
            "com.bytedance.android.doubaoime" -> {
                // 输入法玻璃（MOS液态输入合入，v1.8.0）：挂
                // Application.onCreate 后经 Provider 快照做总
                // 开关门控再装 hook，见 WetypeGlassHook。
                WetypeGlassHook.install(lpparam)
                // 内联填充（KeyFill 合入，v1.11.0）：与输入法
                // 玻璃并行，hook 方法不重叠、代码路径不合并，
                // 见 InlineFillHook。
                InlineFillHook.installIme(lpparam)
            }
            "com.xiaomi.type",
            "com.sohu.inputmethod.sogou",
            "com.baidu.input",
            "com.iflytek.inputmethod" -> {
                // 内联填充（KeyFill 合入，v1.11.0）：其余已适配
                // 输入法（超级小爱/搜狗/百度/讯飞）
                InlineFillHook.installIme(lpparam)
            }
        }
        // 激活状态文件（v1.2.3）：分发到功能宿主并跑完该分支
        // 安装后写一次，设置应用据此判定激活——不再依赖用户
        // 在 LSPosed 里勾工具箱自身作用域（自身包名分支已在
        // 上面 return，不会走到这里）。写失败静默，不影响
        // hook 本职；只在进程加载时写这一次。
        ActivationStatus.writeFromHook(lpparam.packageName)
    }

    override fun handleInitPackageResources(
        resparam: XC_InitPackageResources.InitPackageResourcesParam
    ) {
        if (resparam.packageName != "com.android.systemui") return
        if (!FeatureGate.isEnabled(FeatureGate.SHADE_CLOCK, true)) return
        ShadeClockHook().handleInitPackageResources(resparam)
    }
}

/**
 * 模块激活自检标记：本体永远返回 false；LSPosed 已启用本
 * 模块时，[ToolboxHook] 会在工具箱自己的进程里把这个方法
 * hook 成 true。设置应用首页据此显示激活状态（真值，不猜）。
 */
object ModuleActivation {
    fun isActive(): Boolean = false
}
