package com.mugua.keyfill;

import android.content.ComponentName;

/**
 * 已适配输入法登记表（KeyFill 原表，合入荣耀工具箱 v1.11.0 时
 * 只去掉管理端 UI 用到的 labelRes——工具箱设置页另行列名）。
 */
enum KeyboardTarget {
    WETYPE("com.tencent.wetype", ".plugin.hld.WxHldService", ":hld",
            "com.tencent.wetype.plugin.hld.candidate.ImeCandidateView"),
    XIAO_AI("com.xiaomi.type", "com.mi.ime.MiInputMethodService", "",
            "mb.u0"),
    SOGOU("com.sohu.inputmethod.sogou", ".SogouIME", "",
            "com.sohu.inputmethod.main.view.IMEInputCandidateViewContainer"),
    BAIDU("com.baidu.input", ".ImeService", "",
            "com.baidu.input.ime.keymap.CandFrameAgent"),
    IFLYTEK("com.iflytek.inputmethod", ".FlyIME", "",
            "com.iflytek.inputmethod.keyboard.normal.InputView"),
    DOUBAO("com.bytedance.android.doubaoime", ".ImeService", "",
            "com.bytedance.common_biz.tool_bar.view.views.CandidateToolbarHostLayout");

    final String packageName;
    final String serviceId;
    final String processName;
    final String containerClass;

    KeyboardTarget(String packageName, String serviceName, String processSuffix,
            String containerClass) {
        this.packageName = packageName;
        serviceId = ComponentName.createRelative(packageName, serviceName).flattenToShortString();
        processName = packageName + processSuffix;
        this.containerClass = containerClass;
    }
}
