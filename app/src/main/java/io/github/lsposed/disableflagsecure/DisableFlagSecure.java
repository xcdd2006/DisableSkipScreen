package io.github.lsposed.disableflagsecure;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.Log;
import android.view.SurfaceControl;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import io.github.libxposed.api.XposedModule;

/**
 * DisableFlagSecure - Xposed模块
 * 
 * 该模块用于禁用Android系统的FLAG_SECURE标志，允许对受保护的屏幕内容进行截图和录屏。
 * 支持多种Android版本(S~Baklava)和多个厂商定制系统(MIUI/HyperOS、OneUI、Flyme、OPlus)。
 * 
 * 核心原理：通过Hook系统服务的关键方法，绕过安全屏幕保护机制。
 */
@SuppressLint({"PrivateApi", "BlockedPrivateApi"})
public class DisableFlagSecure extends XposedModule {
    // 日志标签
    private static final String TAG = "DisableFlagSecure";
    
    // 目标包名常量
    private static final String SYSTEMUI = "com.android.systemui";           // Android系统UI
    private static final String OPLUS_APPPLATFORM = "com.oplus.appplatform"; // OPPO应用平台
    private static final String OPLUS_SCREENSHOT = "com.oplus.screenshot";   // OPPO截图应用
    private static final String FLYME_SYSTEMUIEX = "com.flyme.systemuiex";   // Flyme系统UI扩展
    private static final String MIUI_SCREENSHOT = "com.miui.screenshot";     // MIUI截图应用

    // 模块实例引用，用于在Hook回调中访问模块功能
    private static XposedModule module;

    /**
     * 模块加载时的回调方法
     * @param param 模块加载参数
     */
    @Override
    public void onModuleLoaded(@NonNull ModuleLoadedParam param) {
        module = this;  // 保存模块实例引用
    }

    /**
     * 系统服务启动时的回调方法
     * 在此方法中Hook各种系统服务，实现禁用FLAG_SECURE的核心功能
     * @param param 系统服务启动参数
     */
    @Override
    public void onSystemServerStarting(@NonNull SystemServerStartingParam param) {
        var classLoader = param.getClassLoader();

        // 1. 优化系统服务方法（避免内联导致Hook失效）
        try {
            deoptimizeSystemServer(classLoader);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "deoptimize system server failed", t);
        }

        // 2. Hook WindowManagerService - 屏幕录制检测 (Android V~Baklava)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                hookWindowManagerService(classLoader);
            } catch (Throwable t) {
                log(Log.ERROR, TAG, "hook WindowManagerService failed", t);
            }
        }

        // 3. Hook ActivityTaskManagerService - 截图检测 (Android U~Baklava)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                hookActivityTaskManagerService(classLoader);
            } catch (Throwable t) {
                log(Log.ERROR, TAG, "hook ActivityTaskManagerService failed", t);
            }

            // 4. Hook 小米HyperOS专属检测 (Android U~Baklava)
            try {
                hookHyperOS(classLoader);
            } catch (ClassNotFoundException ignored) {
            } catch (Throwable t) {
                log(Log.ERROR, TAG, "hook HyperOS failed", t);
            }
        }

        // 5. Hook ScreenCapture - 核心截图功能 (Android S~Baklava)
        try {
            hookScreenCapture(classLoader);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook ScreenCapture failed", t);
        }

        // 6. Hook ActivityManagerService - Blackout权限检查 (Android S~T)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                hookActivityManagerService(classLoader);
            } catch (Throwable t) {
                log(Log.ERROR, TAG, "hook ActivityManagerService failed", t);
            }
        }

        // 7. Hook DisplayControl - WifiDisplay/OverlayDisplay/VirtualDisplay (Android S~Baklava)
        try {
            hookDisplayControl(classLoader);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook DisplayControl failed", t);
        }

        // 8. Hook VirtualDisplayAdapter - MediaProjection虚拟显示 (Android S~Baklava)
        try {
            hookVirtualDisplayAdapter(classLoader);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook VirtualDisplayAdapter failed", t);
        }

        // 9. Hook ScreenshotHardwareBuffer - OneUI截图支持
        try {
            hookScreenshotHardwareBuffer(classLoader);
        } catch (Throwable t) {
            if (!(t instanceof ClassNotFoundException)) {
                log(Log.ERROR, TAG, "hook ScreenshotHardwareBuffer failed", t);
            }
        }

        // 10. Hook OneUI专属检测
        try {
            hookOneUI(classLoader);
        } catch (Throwable t) {
            if (!(t instanceof ClassNotFoundException)) {
                log(Log.ERROR, TAG, "hook OneUI failed", t);
            }
        }

        // 11. Hook WindowState - secureLocked标志（截图核心）
        try {
            hookWindowState(classLoader);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook WindowState failed", t);
        }

        // 12. Hook OPlus专属dumpsys截图
        try {
            hookOplus(classLoader);
        } catch (Throwable t) {
            if (!(t instanceof ClassNotFoundException)) {
                log(Log.ERROR, TAG, "hook Oplus failed", t);
            }
        }
    }

    /**
     * 应用包加载完成时的回调方法
     * 根据不同的目标应用包进行针对性Hook
     * @param param 包加载参数
     */
    @SuppressLint("PrivateApi")
    @Override
    public void onPackageReady(@NonNull PackageReadyParam param) {
        if (!param.isFirstPackage()) return;  // 只处理首个加载的包

        var classLoader = param.getClassLoader();
        var pn = param.getPackageName();
        
        switch (pn) {
            case OPLUS_SCREENSHOT:
                // OPPO截图应用 15.0.0+ (Android V+)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    try {
                        hookOplusScreenCapture(classLoader);
                    } catch (Throwable t) {
                        if (!(t instanceof ClassNotFoundException)) {
                            log(Log.ERROR, TAG, "hook OplusScreenCapture failed", t);
                        }
                    }
                }
                // 注意：此处没有break，会继续执行下面的case
            case FLYME_SYSTEMUIEX:
            case OPLUS_APPPLATFORM:
                // Flyme系统UI扩展 10.3.0+ / OPlus应用平台 13.1.0+/14.0.0+
                try {
                    hookScreenshotHardwareBuffer(classLoader);
                } catch (Throwable t) {
                    if (!(t instanceof ClassNotFoundException)) {
                        log(Log.ERROR, TAG, "hook ScreenshotHardwareBuffer failed", t);
                    }
                }
                // 注意：此处没有break，会继续执行下面的case
            case SYSTEMUI:
            case MIUI_SCREENSHOT:
                // SystemUI和MIUI截图应用
                if (OPLUS_APPPLATFORM.equals(pn) || OPLUS_SCREENSHOT.equals(pn) ||
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    // 应用层ScreenCapture Hook (Android S~T, OPlus S~V)
                    try {
                        hookScreenCapture(classLoader);
                    } catch (Throwable t) {
                        log(Log.ERROR, TAG, "hook ScreenCapture failed", t);
                    }
                }
                break;
            default:
                // 其他应用：显示错误提示，提醒用户错误配置
                try {
                    hookOnResume();
                } catch (Throwable ignored) {
                }
        }
    }

    /**
     * 对系统服务的关键方法进行去优化（禁用JIT内联）
     * 防止Hook被内联优化破坏
     * @param classLoader 系统服务类加载器
     */
    private void deoptimizeSystemServer(ClassLoader classLoader) throws ClassNotFoundException {
        // 去优化WindowStateAnimator.createSurfaceLocked
        deoptimizeMethods(
                classLoader.loadClass("com.android.server.wm.WindowStateAnimator"),
                "createSurfaceLocked");

        // 去优化WindowManagerService.relayoutWindow
        deoptimizeMethods(
                classLoader.loadClass("com.android.server.wm.WindowManagerService"),
                "relayoutWindow");

        // 遍历可能存在的Lambda类，去优化它们的accept/test方法
        for (int i = 0; i < 20; i++) {
            try {
                var clazz = classLoader.loadClass("com.android.server.wm.RootWindowContainer$ExternalSyntheticLambda" + i);
                if (BiConsumer.class.isAssignableFrom(clazz)) {
                    deoptimizeMethods(clazz, "accept");
                }
            } catch (ClassNotFoundException ignored) {
            }
            try {
                var clazz = classLoader.loadClass("com.android.server.wm.DisplayContent$" + i);
                if (BiPredicate.class.isAssignableFrom(clazz)) {
                    deoptimizeMethods(clazz, "test");
                }
            } catch (ClassNotFoundException ignored) {
            }
        }
    }

    /**
     * 对指定类的指定方法进行去优化
     * @param clazz 目标类
     * @param names 方法名列表
     */
    private void deoptimizeMethods(Class<?> clazz, String... names) {
        var list = Arrays.asList(names);
        Arrays.stream(clazz.getDeclaredMethods())
                .filter(method -> list.contains(method.getName()))
                .forEach(this::deoptimize);
    }

    /**
     * Hook WindowState.isSecureLocked方法
     * 核心功能：使isSecureLocked返回false，允许截图
     * 
     * 特殊处理：在Surface创建阶段需要保留原始行为，否则可能导致系统问题
     * @param classLoader 类加载器
     */
    private void hookWindowState(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        var windowStateClazz = classLoader.loadClass("com.android.server.wm.WindowState");
        var systemServerCl = windowStateClazz.getClassLoader();
        var isSecureLockedMethod = windowStateClazz.getDeclaredMethod("isSecureLocked");
        
        hook(isSecureLockedMethod).intercept(chain -> {
            // 检查调用栈：如果是Surface创建相关方法调用，则保留原始行为
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android U+ 使用StackWalker API
                var walker = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
                var match = walker.walk(frames -> frames
                        .anyMatch(frame -> frame.getDeclaringClass() != null &&
                                frame.getDeclaringClass().getClassLoader() == systemServerCl &&
                                (frame.getMethodName().equals("setInitialSurfaceControlProperties") ||
                                        frame.getMethodName().equals("createSurfaceLocked"))));
                if (match) return chain.proceed();
            } else {
                // Android S~T 使用传统StackTrace
                var stackTrace = new Throwable().getStackTrace();
                for (var frame : stackTrace) {
                    var name = frame.getMethodName();
                    try {
                        if ((name.equals("setInitialSurfaceControlProperties") ||
                                name.equals("createSurfaceLocked")) &&
                                classLoader.loadClass(frame.getClassName()).getClassLoader() == systemServerCl) {
                            return chain.proceed();
                        }
                    } catch (ClassNotFoundException ignored) {
                    }
                }
            }
            // 其他情况返回false，允许截图
            return false;
        });
    }

    /**
     * Hook ScreenCapture相关方法
     * 功能：修改CaptureArgs参数，允许捕获安全层内容
     * 
     * 适配不同Android版本：
     * - Baklava 1+: android.window.ScreenCaptureInternal
     * - U~Baklava: android.window.ScreenCapture
     * - S~T: android.view.SurfaceControl
     * 
     * @param classLoader 类加载器
     */
    private void hookScreenCapture(ClassLoader classLoader) throws ClassNotFoundException, NoSuchFieldException {
        Class<?> screenCaptureClazz;
        Class<?> captureArgsClazz;
        
        // 根据Android版本选择对应的类
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && 
                Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
            screenCaptureClazz = classLoader.loadClass("android.window.ScreenCaptureInternal");
            captureArgsClazz = classLoader.loadClass("android.window.ScreenCaptureInternal$CaptureArgs");
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            screenCaptureClazz = classLoader.loadClass("android.window.ScreenCapture");
            captureArgsClazz = classLoader.loadClass("android.window.ScreenCapture$CaptureArgs");
        } else {
            screenCaptureClazz = SurfaceControl.class;
            captureArgsClazz = classLoader.loadClass("android.view.SurfaceControl$CaptureArgs");
        }
        
        // 获取安全层捕获字段（不同版本字段名不同）
        var captureSecureLayersField = captureArgsClazz.getDeclaredField(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1 ? 
                        "mSecureContentPolicy" : "mCaptureSecureLayers");
        captureSecureLayersField.setAccessible(true);
        
        // Hook逻辑：设置允许捕获安全层
        Hooker hooker = chain -> {
            var captureArgs = chain.getArg(0);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
                    captureSecureLayersField.set(captureArgs, 1);  // 1 = ALLOW_SECURE_CONTENT
                } else {
                    captureSecureLayersField.set(captureArgs, true);  // 允许捕获安全层
                }
            } catch (IllegalAccessException t) {
                module.log(Log.ERROR, TAG, "ScreenCaptureHooker failed", t);
            }
            return chain.proceed();
        };
        
        hookMethods(screenCaptureClazz, hooker, "nativeCaptureDisplay");
        hookMethods(screenCaptureClazz, hooker, "nativeCaptureLayers");
    }

    /**
     * Hook DisplayControl创建显示的方法
     * 功能：强制设置第二个参数为true，允许创建安全显示
     * 
     * 支持：WifiDisplay、OverlayDisplay、VirtualDisplay
     * @param classLoader 类加载器
     */
    private void hookDisplayControl(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        // 根据Android版本选择类
        var displayControlClazz = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ?
                classLoader.loadClass("com.android.server.display.DisplayControl") :
                SurfaceControl.class;
        var systemServerCl = displayControlClazz.getClassLoader();
        
        // 根据Android版本选择方法名
        var method = displayControlClazz.getDeclaredMethod(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ?
                        "createVirtualDisplay" : "createDisplay", 
                String.class, boolean.class);
        
        hook(method).intercept(chain -> {
            // Android S~T版本：检查调用栈，避免影响系统内部调用
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                var stackTrace = new Throwable().getStackTrace();
                for (var frame : stackTrace) {
                    var name = frame.getMethodName();
                    try {
                        if (name.equals("createVirtualDisplayLocked") &&
                                classLoader.loadClass(frame.getClassName()).getClassLoader() == systemServerCl) {
                            return chain.proceed();
                        }
                    } catch (ClassNotFoundException ignored) {
                    }
                }
            }
            // 修改第二个参数为true（允许安全显示）
            var args = chain.getArgs().toArray();
            args[1] = true;
            return chain.proceed(args);
        });
    }

    /**
     * Hook VirtualDisplayAdapter.createVirtualDisplayLocked方法
     * 功能：为MediaProjection创建的虚拟显示添加SECURE标志
     * 
     * 条件判断：
     * - caller < 10000：系统应用调用，跳过
     * - arg[1] != null：有MediaProjection，需要处理
     * @param classLoader 类加载器
     */
    private void hookVirtualDisplayAdapter(ClassLoader classLoader) throws ClassNotFoundException {
        var displayControlClazz = classLoader.loadClass("com.android.server.display.VirtualDisplayAdapter");
        
        hookMethods(displayControlClazz, chain -> {
            var caller = (int) chain.getArg(2);
            // caller >= 10000 且 arg[1] == null 表示非系统应用且非MediaProjection调用
            if (caller >= 10000 && chain.getArg(1) == null) {
                return chain.proceed();
            }
            
            // 查找flags参数并添加SECURE标志
            for (int i = 3; i < chain.getArgs().size(); i++) {
                var arg = chain.getArg(i);
                if (arg instanceof Integer flags) {
                    flags |= DisplayManager.VIRTUAL_DISPLAY_FLAG_SECURE;
                    var args = chain.getArgs().toArray();
                    args[i] = flags;
                    return chain.proceed(args);
                }
            }
            module.log(Log.WARN, TAG, "flag not found in CreateVirtualDisplayLockedHooker");
            return chain.proceed();
        }, "createVirtualDisplayLocked");
    }

    /**
     * Hook ActivityTaskManagerService.registerScreenCaptureObserver方法 (Android U+)
     * 功能：拦截截图观察者注册，使应用无法检测到截图行为
     * @param classLoader 类加载器
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private void hookActivityTaskManagerService(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        var activityTaskManagerServiceClazz = classLoader.loadClass("com.android.server.wm.ActivityTaskManagerService");
        var iBinderClazz = classLoader.loadClass("android.os.IBinder");
        var iScreenCaptureObserverClazz = classLoader.loadClass("android.app.IScreenCaptureObserver");
        var method = activityTaskManagerServiceClazz.getDeclaredMethod(
                "registerScreenCaptureObserver", iBinderClazz, iScreenCaptureObserverClazz);
        hook(method).intercept(chain -> null);  // 直接返回null，阻止注册
    }

    /**
     * Hook WindowManagerService.registerScreenRecordingCallback方法 (Android V+)
     * 功能：拦截录屏回调注册，使应用无法检测到录屏行为
     * @param classLoader 类加载器
     */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private void hookWindowManagerService(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        var windowManagerServiceClazz = classLoader.loadClass("com.android.server.wm.WindowManagerService");
        var iScreenRecordingCallbackClazz = classLoader.loadClass("android.window.IScreenRecordingCallback");
        var method = windowManagerServiceClazz.getDeclaredMethod(
                "registerScreenRecordingCallback", iScreenRecordingCallbackClazz);
        hook(method).intercept(chain -> false);  // 返回false，阻止注册
    }

    /**
     * Hook ActivityManagerService.checkPermission方法 (Android S~T)
     * 功能：将CAPTURE_BLACKOUT_CONTENT权限检查转换为READ_FRAME_BUFFER
     * @param classLoader 类加载器
     */
    private void hookActivityManagerService(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        var activityTaskManagerServiceClazz = classLoader.loadClass("com.android.server.am.ActivityManagerService");
        var method = activityTaskManagerServiceClazz.getDeclaredMethod(
                "checkPermission", String.class, int.class, int.class);
        
        hook(method).intercept(chain -> {
            var permission = chain.getArg(0);
            // 将CAPTURE_BLACKOUT_CONTENT权限检查替换为READ_FRAME_BUFFER
            if ("android.permission.CAPTURE_BLACKOUT_CONTENT".equals(permission)) {
                var args = chain.getArgs().toArray();
                args[0] = "android.permission.READ_FRAME_BUFFER";
                return chain.proceed(args);
            }
            return chain.proceed();
        });
    }

    /**
     * Hook 小米HyperOS专属检测方法 (Android U+)
     * 功能：使notAllowCaptureDisplay返回false，允许截图
     * @param classLoader 类加载器
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private void hookHyperOS(ClassLoader classLoader) throws ClassNotFoundException {
        var windowManagerServiceImplClazz = classLoader.loadClass("com.android.server.wm.WindowManagerServiceImpl");
        hookMethods(windowManagerServiceImplClazz, chain -> false, "notAllowCaptureDisplay");
    }

    /**
     * Hook ScreenshotHardwareBuffer.containsSecureLayers方法
     * 功能：强制返回false，使系统认为截图不包含安全层
     * @param classLoader 类加载器
     */
    private void hookScreenshotHardwareBuffer(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        var screenshotHardwareBufferClazz = classLoader.loadClass(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ?
                        "android.window.ScreenCapture$ScreenshotHardwareBuffer" :
                        "android.view.SurfaceControl$ScreenshotHardwareBuffer");
        var method = screenshotHardwareBufferClazz.getDeclaredMethod("containsSecureLayers");
        hook(method).intercept(chain -> false);  // 返回false，允许截图
    }

    /**
     * Hook OPPO截图CaptureArgs.Builder.setUid方法 (Android V+)
     * 功能：设置uid为-1，绕过OPPO的截图限制
     * @param classLoader 类加载器
     */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private void hookOplusScreenCapture(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        var oplusScreenCaptureClazz = classLoader.loadClass("com.oplus.screenshot.OplusScreenCapture$CaptureArgs$Builder");
        var method = oplusScreenCaptureClazz.getDeclaredMethod("setUid", long.class);
        hook(method).intercept(chain -> {
            var args = chain.getArgs().toArray();
            args[0] = -1;  // 设置uid为-1绕过限制
            return chain.proceed(args);
        });
    }

    /**
     * Hook OPPO Longshot截图检测方法
     * 功能：使hasSecure返回false，允许长截图
     * @param classLoader 类加载器
     */
    private void hookOplus(ClassLoader classLoader) throws ClassNotFoundException {
        // 调用者: com.android.server.wm.OplusLongshotWindowDump#dumpWindows
        var longshotMainClazz = classLoader.loadClass("com.android.server.wm.OplusLongshotMainWindow");
        hookMethods(longshotMainClazz, chain -> false, "hasSecure");
    }

    /**
     * Hook Samsung OneUI截图控制器
     * 功能：使canBeScreenshotTarget返回true，允许截图
     * @param classLoader 类加载器
     */
    private void hookOneUI(ClassLoader classLoader) throws ClassNotFoundException {
        var wmScreenshotControllerClazz = classLoader.loadClass("com.android.server.wm.WmScreenshotController");
        hookMethods(wmScreenshotControllerClazz, chain -> true, "canBeScreenshotTarget");
    }

    /**
     * 批量Hook指定类的多个方法
     * @param clazz 目标类
     * @param hooker Hook回调
     * @param names 方法名列表
     */
    private void hookMethods(Class<?> clazz, Hooker hooker, String... names) {
        var list = Arrays.asList(names);
        Arrays.stream(clazz.getDeclaredMethods())
                .filter(method -> list.contains(method.getName()))
                .forEach(method -> hook(method).intercept(hooker));
    }

    /**
     * Hook Activity.onResume方法（用于错误配置提示）
     * 当模块错误地应用到非系统应用时，显示警告对话框
     */
    private void hookOnResume() throws NoSuchMethodException {
        var method = Activity.class.getDeclaredMethod("onResume");
        hook(method).intercept(chain -> {
            var activity = (Activity) chain.getThisObject();
            new AlertDialog.Builder(activity)
                    .setTitle("Enable Screenshot")
                    .setMessage("Incorrect module usage, remove this app from scope.")
                    .setCancelable(false)
                    .setPositiveButton("OK", (dialog, which) -> System.exit(0))
                    .show();
            return chain.proceed();
        });
    }
}