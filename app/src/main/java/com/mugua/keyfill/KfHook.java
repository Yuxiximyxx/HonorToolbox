package com.mugua.keyfill;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * libxposed 的 `module.hook(executable).intercept(chain -> ...)`
 * 在传统 Xposed API 上的等价适配（KeyFill 合入荣耀工具箱，
 * v1.11.0）。语义与本仓 YukiHook 适配层 HookChain 的定案一致
 * （见 com.highcapable.yukihookapi.hook.param.HookChain 类头
 * 的 v1.7.1~v1.7.3 记录）：
 *
 * - 方法：拦截体在 beforeHookedMethod 里跑；proceed 走
 *   XposedBridge.invokeOriginalMethod 直通原方法——绝不用
 *   反射 Method.invoke，被 hook 的方法经反射调用会再次进入
 *   hook 分发、无限递归（v1.7.0 小黑盒启动即崩的教训）；
 *   拦截体返回值写 param.result 即最终结果，框架据此跳过
 *   原方法；拦截体抛出的异常经 param.throwable 原样透传
 *   给调用方；proceed 内部把 InvocationTargetException 解包
 *   为原异常，与 libxposed 的 proceed 抛原异常同口径。
 * - 构造器：拦截体改在 afterHookedMethod 里跑——原构造体
 *   已由框架在同一实例上执行完毕，proceed 为空操作（返回
 *   null），拦截体对 thisObject 的读/改即最终状态。KeyFill
 *   的两处构造器拦截（InputMethodInfo 闸门翻转、
 *   RemoteInlineSuggestionUi 呈现记录）都是「proceed 之后
 *   读/改实例」的形态，与 after 语义等价；绝不在 before 里
 *   对构造器调 invokeOriginalMethod 后再让框架重复执行
 *   构造体——字段会被第二次构造覆盖（闸门翻转会被冲掉）。
 *   构造器拦截体抛异常只记日志，不影响已构造的实例。
 */
public final class KfHook {

    public interface Interceptor {
        Object intercept(Chain chain) throws Throwable;
    }

    public static final class Chain {
        private final Member member;
        private final Object thisObject;
        private final List<Object> args;
        private final boolean constructorAlreadyRan;

        Chain(Member member, Object thisObject, Object[] args, boolean constructorAlreadyRan) {
            this.member = member;
            this.thisObject = thisObject;
            this.args = new ArrayList<>(args == null ? List.of() : Arrays.asList(args));
            this.constructorAlreadyRan = constructorAlreadyRan;
        }

        public Object proceed() throws Throwable {
            if (constructorAlreadyRan) {
                return null;
            }
            return invokeOriginal(args.toArray());
        }

        public Object proceed(Object[] newArgs) throws Throwable {
            args.clear();
            args.addAll(Arrays.asList(newArgs));
            if (constructorAlreadyRan) {
                return null;
            }
            return invokeOriginal(newArgs);
        }

        public Object getThisObject() {
            return thisObject;
        }

        public Object getArg(int index) {
            return index >= 0 && index < args.size() ? args.get(index) : null;
        }

        public List<Object> getArgs() {
            return args;
        }

        private Object invokeOriginal(Object[] useArgs) throws Throwable {
            try {
                if (member instanceof Method method) {
                    return XposedBridge.invokeOriginalMethod(method, thisObject, useArgs);
                }
                if (member instanceof Constructor<?> constructor) {
                    // 方法口径外不会走到（构造器拦截在 after 里、
                    // proceed 已短路）；保留分支与 HookChain 一致：
                    // 在同一实例上执行原构造体、返回值无语义。
                    XposedBridge.invokeOriginalMethod(constructor, thisObject, useArgs);
                    return null;
                }
                throw new IllegalStateException("不支持的 Member 类型: " + member);
            } catch (InvocationTargetException e) {
                throw e.getTargetException() != null ? e.getTargetException() : e;
            }
        }
    }

    public static final class HookBuilder {
        private final Executable member;

        private HookBuilder(Executable member) {
            this.member = member;
        }

        public void intercept(Interceptor interceptor) {
            if (member instanceof Constructor) {
                XposedBridge.hookMethod(member, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Chain chain = new Chain(member, param.thisObject, param.args, true);
                        try {
                            interceptor.intercept(chain);
                        } catch (Throwable t) {
                            AutofillModule.log("kfhook constructor intercept failed: " + t);
                        }
                    }
                });
            } else {
                XposedBridge.hookMethod(member, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Chain chain = new Chain(member, param.thisObject, param.args, false);
                        try {
                            param.setResult(interceptor.intercept(chain));
                        } catch (Throwable t) {
                            param.setThrowable(t);
                        }
                    }
                });
            }
        }
    }

    public static HookBuilder hook(Executable member) {
        return new HookBuilder(member);
    }

    private KfHook() {
    }
}
