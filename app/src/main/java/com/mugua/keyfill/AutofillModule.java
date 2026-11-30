package com.mugua.keyfill;

import android.inputmethodservice.InputMethodService;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InlineSuggestionsRequest;
import android.view.inputmethod.InlineSuggestionsResponse;
import android.view.inputmethod.InputMethodInfo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * KeyFill 入口（原 AutofillModule，作者 木瓜_/zrmugua，
 * Apache-2.0）：给登记的第三方输入法接入原生内联自动填充。
 *
 * 合入荣耀工具箱（v1.11.0）的适配（逻辑本体零改，只动
 * 入口/hook 注册/门控三处，与本仓 MOS液态输入合入口径
 * 一致）：
 * - 原 libxposed XposedModule 入口（onModuleLoaded /
 *   onSystemServerStarting / onPackageReady）改由工具箱
 *   inlinefill 包的 InlineFillHook 按宿主分发调用：
 *   installSystemServer 对应 onSystemServerStarting、
 *   claimProcess 对应 onModuleLoaded 的进程认领、
 *   installInIme 对应 onPackageReady 的目标分支；
 * - hook 注册经 KfHook 落到传统 Xposed API（见其类头）；
 * - 总开关门控：闸门翻转的拦截体内经 gate 现读（工具箱
 *   配置 Provider 直供，读不到按默认开）——装机时若已明确
 *   读到「关」，InlineFillHook 根本不会调 installSystemServer；
 *   输入法侧由 InlineFillHook 在 Application.onCreate 后拉
 *   快照门控通过才调 installInIme；
 * - HyperPasskey（小米 HyperOS 专用线）与诊断版
 *   InlineTraceHooks 不随合入带入（同路线 A 合并版口径）。
 */
public final class AutofillModule {
    private static final String TAG = "KeyFill";

    private KeyboardTarget target;
    private Class<?> keyboardLifecycleType;
    private KeyboardInlineUi keyboardUi;
    private BooleanSupplier gate = () -> true;

    /** libxposed 的 hook 入口在传统 API 上的等价物（见 KfHook）。 */
    public KfHook.HookBuilder hook(Executable member) {
        return KfHook.hook(member);
    }

    /** 总开关（工具箱侧注入；默认开）。 */
    public void setGate(BooleanSupplier gate) {
        this.gate = gate;
    }

    private boolean enabled() {
        try {
            return gate.getAsBoolean();
        } catch (Throwable t) {
            return true;
        }
    }

    /** 系统框架侧安装（原 onSystemServerStarting）。 */
    public void installSystemServer(ClassLoader systemLoader) {
        try {
            Field inlineEnabled = accessibleField(InputMethodInfo.class, "mInlineSuggestionsEnabled");
            for (Constructor<?> constructor : InputMethodInfo.class.getDeclaredConstructors()) {
                hook(constructor).intercept(chain -> {
                    Object result = chain.proceed();
                    if (enabled()) {
                        InputMethodInfo ime = (InputMethodInfo) chain.getThisObject();
                        for (KeyboardTarget keyboard : KeyboardTarget.values()) {
                            if (keyboard.serviceId.equals(ime.getId())) {
                                inlineEnabled.setBoolean(ime, true);
                                break;
                            }
                        }
                    }
                    return result;
                });
            }
            log("Keyboard capability hook ready");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            log("Inline capability hook unavailable: " + failure.getClass().getSimpleName());
        }
        try {
            InlineThemeRenderer.install(this, systemLoader);
            log("Inline theme hook ready");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            log("Inline theme hook unavailable: " + failure.getClass().getSimpleName());
        }
        // MagicOS 渲染层（路线 A）：系统共享服务包缺
        // InlineSuggestionRenderService 时把组件解析重定向
        // 到工具箱自带的渲染服务（原合并版的
        // RenderServiceRedirect，目标组件已换工具箱包名）。
        RenderServiceRedirect.install(this, systemLoader);
        // HyperPasskeyHooks.installSystemServer：小米专用线，不带入。
    }

    /** 按进程名认领目标输入法（原 onModuleLoaded）；认领不到返回 false。 */
    public boolean claimProcess(String processName) {
        for (KeyboardTarget keyboard : KeyboardTarget.values()) {
            if (keyboard.processName.equals(processName)) {
                target = keyboard;
                break;
            }
        }
        return target != null;
    }

    /** 输入法进程侧安装（原 onPackageReady 的目标分支）。 */
    public void installInIme(ClassLoader loader) {
        if (target == null) {
            return;
        }
        try {
            hookKeyboard();
            if (target == KeyboardTarget.BAIDU) {
                BaiduToolbar.installHooks(this, loader);
            } else if (target == KeyboardTarget.IFLYTEK) {
                IflytekToolbar.installHooks(this, loader);
            }
            log("Keyboard inline hooks ready for " + target.packageName);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            log("Keyboard hooks unavailable: " + failure.getClass().getSimpleName());
        }
    }

    private void hookKeyboard() throws ReflectiveOperationException {
        Field sessionController = accessibleField(InputMethodService.class,
                "mInlineSuggestionSessionController");
        Class<?> controllerType = sessionController.getType();
        Field requestSupplier = accessibleField(controllerType, "mRequestSupplier");
        Field responseConsumer = accessibleField(controllerType, "mResponseConsumer");
        Class<?> activityThread = Class.forName("android.app.ActivityThread");
        Class<?> serviceData = Class.forName("android.app.ActivityThread$CreateServiceData");
        Field serviceToken = accessibleField(serviceData, "token");
        Field services = accessibleField(activityThread, "mServices");
        hook(activityThread.getDeclaredMethod("handleCreateService", serviceData))
                .intercept(chain -> {
                    Object result = chain.proceed();
                    try {
                        Map<?, ?> liveServices = (Map<?, ?>) services.get(chain.getThisObject());
                        Object created = liveServices.get(serviceToken.get(chain.getArg(0)));
                        if (created instanceof InputMethodService service) {
                            Object controller = sessionController.get(service);
                            KeyboardInlineUi ui = new KeyboardInlineUi(service, target);
                            Function<Bundle, InlineSuggestionsRequest> request = extras -> ui.createRequest();
                            Consumer<InlineSuggestionsResponse> response = ui::receive;
                            requestSupplier.set(controller, request);
                            responseConsumer.set(controller, response);
                            keyboardUi = ui;
                            log("Inline callbacks registered for " + service.getClass().getName());
                            if (keyboardLifecycleType != service.getClass()) {
                                hookLifecycle(service.getClass());
                                keyboardLifecycleType = service.getClass();
                            }
                        }
                    } catch (ReflectiveOperationException | RuntimeException failure) {
                        log("Keyboard service initialization failed: " + failure.getClass().getSimpleName());
                    }
                    return result;
                });
    }

    private void hookLifecycle(Class<?> serviceClass) throws NoSuchMethodException {
        hook(serviceClass.getMethod("onStartInput", EditorInfo.class, boolean.class))
                .intercept(chain -> {
                    if (keyboardUi != null) {
                        keyboardUi.clear();
                    }
                    return chain.proceed();
                });
        hook(serviceClass.getMethod("onStartInputView", EditorInfo.class, boolean.class))
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (keyboardUi != null) {
                        keyboardUi.onKeyboardShown();
                    }
                    return result;
                });
        hook(serviceClass.getMethod("setInputView", View.class))
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (keyboardUi != null) {
                        keyboardUi.onInputViewReplaced();
                    }
                    return result;
                });
        hook(serviceClass.getMethod("onFinishInputView", boolean.class))
                .intercept(chain -> {
                    if (keyboardUi != null) {
                        keyboardUi.onKeyboardHidden();
                    }
                    return chain.proceed();
                });
        hook(serviceClass.getMethod("onDestroy")).intercept(chain -> {
            if (keyboardUi != null) {
                keyboardUi.onKeyboardHidden();
                keyboardUi = null;
            }
            return chain.proceed();
        });
    }

    static Field accessibleField(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    static void log(String event) {
        Log.i(TAG, event);
    }
}
