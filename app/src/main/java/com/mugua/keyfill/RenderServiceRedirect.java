package com.mugua.keyfill;

import android.content.ComponentName;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 渲染服务重定向（移植自 WeTypeInline v1.1.0 的 installRenderServiceRedirect）。
 *
 * MagicOS 的「系统共享服务包」没有提供 InlineSuggestionRenderService，
 * 框架每次解析组件都返回 null，会话以「渲染服务不可用」中止内联。
 * 这里 hook RemoteInlineSuggestionRenderService.getServiceComponentName：
 * 原解析为 null 时才换成本模块自带的 InlineRenderService；系统自带
 * 服务的机器（原解析非 null）原样放行、不抢。
 *
 * 合入荣耀工具箱（v1.11.0）：重定向目标改为工具箱自己的
 * InlineRenderService（包名随工具箱），其余逻辑与合并版一致。
 */
final class RenderServiceRedirect {
    private static final ComponentName OURS = new ComponentName(
            "io.github.yuxiximyxx.honortoolbox",
            "io.github.yuxiximyxx.honortoolbox.inlinefill.InlineRenderService");

    private RenderServiceRedirect() {
    }

    static void install(AutofillModule module, ClassLoader systemLoader) {
        try {
            Class<?> renderService = Class.forName(
                    "com.android.server.autofill.RemoteInlineSuggestionRenderService",
                    false, systemLoader);
            List<Method> methods = methodsNamed(renderService, "getServiceComponentName");
            if (methods.isEmpty()) {
                AutofillModule.log("render: getServiceComponentName NOT FOUND");
                return;
            }
            for (Method method : methods) {
                module.hook(method).intercept(chain -> {
                    Object result = chain.proceed();
                    if (result == null) {
                        AutofillModule.log("render: component substituted -> "
                                + OURS.flattenToShortString());
                        return OURS;
                    }
                    return result;
                });
            }
            AutofillModule.log("render: redirect hook ready (" + methods.size() + ")");
        } catch (Throwable failure) {
            AutofillModule.log("render: redirect hook unavailable: " + failure);
        }
    }

    /** 类及父类链上全部同名声明方法（绕开 exact 名称解析）。 */
    static List<Method> methodsNamed(Class<?> type, String name) {
        List<Method> out = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name)) {
                    out.add(m);
                }
            }
        }
        return out;
    }
}
