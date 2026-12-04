# 魔方 MagicCube

> 原名「荣耀工具箱（HonorToolbox）」，因与他人项目重名，自 v1.11.7 起更名为
> 「魔方 MagicCube」，仓库同步改名。仅更名：包名、配置与数据全部不变。

为荣耀 MagicOS 做的 LSPosed 功能合集模块：把原先分散的十几个小模块合成一个，
设置按**使用场景**分组——底栏四栏「首页 / 系统 / 应用 / 设置」，荣耀自家功能进
系统页、第三方应用增强进应用页，每个功能只出现一次、可以单独开关，关掉后对应
宿主行为与没装模块完全一致。全套 MIUIX 风格。

- 包名：`io.github.yuxiximyxx.honortoolbox`
- Xposed 底座：传统 Xposed API，单一入口按宿主包名分发，功能未启用不装任何 hook
- 配置通道：各功能自带 Provider 直供（设置侧写、hook 侧现读 + 3 秒缓存），
  改开关免强停宿主

## 功能一览

| 分组 | 功能 | 宿主 |
|---|---|---|
| 系统 | 快服务手势改向（底角斜滑改开自选应用/活动） | com.hihonor.servicecenter |
| 系统 | 长按导航条唤醒 | com.android.systemui 等 |
| 系统 | 通知中心主题（锁屏主题时钟渲染、运营商隐藏等） | com.android.systemui |
| 系统 | 图标日夜切换（主题图标随深浅色切换版本） | com.hihonor.android.launcher |
| 系统 | 资源库增强（文件夹排序、顶部下滑开面板等） | com.hihonor.hiboard |
| 系统 | 荣耀搜索应用别名（SearchAlias） | com.hihonor.search |
| 系统 | 设备中心退出返回控制中心 | com.hihonor.controlcenter |
| 系统 | 锁屏快捷面板（LockPanel） | com.android.systemui |
| 系统 | OPPO Enco Free4 设备中心（球位/卡片切降噪、看电量） | 荣耀设备中心 |
| 系统 | 索尼 WH-1000XM4 设备中心 | 荣耀设备中心 |
| 应用 | 掌盟净化（PalmPurify） | 掌上英雄联盟 |
| 应用 | 小黑盒增强（BetterHeybox） | 小黑盒 |
| 应用 | 书旗净化（ShuqiPure）：去广告、界面精简、启动页自定义、夜间可自定义颜色 | com.shuqi.controller |
| 应用 | 输入法玻璃（MOS 液态输入） | 微信输入法 / 豆包输入法 |
| 应用 | 内联填充（KeyFill / WeTypeInline） | 微信输入法等 |

## 安装注意

装本模块后，请在 LSPosed 里**停用或卸载旧的独立版同名模块**（含独立版
ShuqiPure、BetterHeybox、LibraryPlus 等），避免双重 hook；作用域只勾本模块
需要的宿主。独立版的配置不会自动迁移，需在魔方里重新设置。

## 来源

本模块由作者本人的几个独立模块合并而来，原仓库保持不动：

- [HonorShadeClock](https://github.com/Yuxiximyxx/HonorShadeClock) —— 通知中心主题
- [QuickGesture](https://github.com/Yuxiximyxx/QuickGesture) —— 快服务手势改向
- [NavWake](https://github.com/Yuxiximyxx/NavWake) —— 长按导航条唤醒
- [NightIcon](https://github.com/Yuxiximyxx/NightIcon) —— 图标日夜切换
- [LibraryPlus](https://github.com/Yuxiximyxx/LibraryPlus) —— 资源库增强
- [MagicPods](https://github.com/Yuxiximyxx/MagicPods) —— OPPO Enco Free4 设备中心
- [MagicXM4](https://github.com/Yuxiximyxx/MagicXM4) —— 索尼 WH-1000XM4 设备中心
- [PalmPurify](https://github.com/Yuxiximyxx/PalmPurify) —— 掌盟净化
- [ShuqiPure](https://github.com/Yuxiximyxx/ShuqiPure) —— 书旗净化
- [WeTypeInline](https://github.com/Yuxiximyxx/WeTypeInline) —— 内联填充 · 渲染服务层

并合入以下第三方模块（原作者与许可见应用内「关于」页与 NOTICE）：

- [BetterHeybox](https://github.com/Mrmiaomrzh/BetterHeybox) —— 小黑盒增强
- [mos-input-glass](https://github.com/superboyyy/mos-input-glass) —— 输入法玻璃
- [KeyFill](https://github.com/zrmugua/keyfill) —— 内联填充
- LockPanel —— 锁屏快捷面板（作者 chaosz，由 APK 反编译移植，原项目无公开仓库）

## 致谢

- UI 框架：[Miuix](https://github.com/compose-miuix-ui/miuix)（compose-miuix-ui）
- 液态玻璃：[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Kyant0）
- 耳机协议参考：[MagicOriG](https://github.com/yingjfd/MagicOriG)（yingjfd）、
  [QuickBuds](https://github.com/spizganed/QuickBuds)（spizganed）、
  [SonyHeadphonesClient](https://github.com/Plutoberth/SonyHeadphonesClient)（Plutoberth）
