package io.github.hankaviator.phoset;

import android.app.Application;
import android.content.Context;
import io.github.hankaviator.gappuccino.runtime.*;


/** LSPosed entry point, scoped exclusively to Google Photos. */
public final class PhoSetModule implements FeatureInstaller {
    private static final String PHOTOS_PACKAGE = "com.google.android.apps.photos";

    @Override
    public void install(TargetPackage loadPackageParam) {
        if (!PHOTOS_PACKAGE.equals(loadPackageParam.packageName)) {
            return;
        }

        GeoIntentFix.install();
        OutOfSyncUiReconciler.install();
        if (PHOTOS_PACKAGE.equals(loadPackageParam.processName)) {
            Reflection.findAndHookMethod(Application.class, "attach", Context.class, new Callback() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    Context context = (Context) call.args[0];
                    ReviewAvailability.install(context, context.getClassLoader());
                }
            });
        }
        TrashConfirmationBypass.install(loadPackageParam.classLoader);
    }
}
