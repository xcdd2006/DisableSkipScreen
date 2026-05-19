package io.github.lsposed.disableflagsecure;

import android.annotation.SuppressLint;
import android.view.SurfaceControl;

import androidx.annotation.NonNull;

import io.github.libxposed.api.XposedModule;

/**
 * DisableFlagSecure - Xposed模块
 *
 * 简化版本：仅通过Hook SurfaceControl.Transaction.setSkipScreenshot方法
 * 强制允许所有应用的截图和录屏功能。
 */
@SuppressLint({"PrivateApi", "BlockedPrivateApi"})
public class DisableFlagSecure extends XposedModule {

    @Override
    public void onModuleLoaded(@NonNull ModuleLoadedParam param) {
    }

    @Override
    public void onSystemServerStarting(@NonNull SystemServerStartingParam param) {
    }

    /**
     * 应用包加载完成时的回调方法
     * 全局Hook所有应用的setSkipScreenshot方法
     * @param param 包加载参数
     */
    @SuppressLint("PrivateApi")
    @Override
    public void onPackageReady(@NonNull PackageReadyParam param) {
        if (!param.isFirstPackage()) return;

        var classLoader = param.getClassLoader();

        // Hook SurfaceControl.Transaction.setSkipScreenshot方法
        // 强制设置第二个参数为false，允许截图录屏
        try {
            var transactionClazz = classLoader.loadClass("android.view.SurfaceControl$Transaction");
            var surfaceControlClazz = classLoader.loadClass("android.view.SurfaceControl");

            var method = transactionClazz.getDeclaredMethod(
                    "setSkipScreenshot",
                    surfaceControlClazz,
                    boolean.class);

            hook(method).intercept(chain -> {
                var args = chain.getArgs().toArray();
                args[1] = false;  // 强制允许截图
                return chain.proceed(args);
            });
        } catch (Throwable ignored) {
            // 方法不存在时忽略
        }
    }
}