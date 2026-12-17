package io.github.hankaviator.phoset;

import android.content.Context;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import io.github.hankaviator.gappuccino.runtime.Callback;
import io.github.hankaviator.gappuccino.runtime.HookRuntime;

/** Photos 8.4 uses the same collections for its suggestion and its account-menu
 * availability check. Only the suggestion applies a last-shown/dismissed cooldown. */
final class ReviewAvailability {
    private static final String VERSION = "8.4.0.1038368332";
    private static final int AVAILABILITY_LOADER = 12;
    private static final int SHOW_CHIP = 1;
    private static final int HIDE_CHIP = 2;

    static void install(Context context, ClassLoader loader) {
        try {
            var info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (!VERSION.equals(info.versionName) || info.getLongVersionCode() != 52841733L) return;
            Class<?> task = loader.loadClass("aiuq");
            Class<?> chipArgs = loader.loadClass("aubu");
            var account = chipArgs.getDeclaredField("a");
            account.setAccessible(true);
            Method collections = loader.loadClass("b").getDeclaredMethod("aa", int.class);
            collections.setAccessible(true);
            Constructor<?> args = constructor(loader.loadClass("aubi"), int.class, collections.getReturnType());
            Constructor<?> result = constructor(loader.loadClass("aubv"), int.class, int.class);
            Constructor<?> worker = constructor(task, int.class);
            Method load = task.getDeclaredMethod("a", Context.class, Object.class);
            load.setAccessible(true);
            HookRuntime.hookMethod(load, new Callback() {
                @Override protected void beforeHookedMethod(MethodHookParam call) throws Throwable {
                    if (!chipArgs.isInstance(call.args[1])
                            || !FeatureFlags.isEnabled(FeatureFlags.RECONCILE_CHANGES)) return;
                    int id = account.getInt(call.args[1]);
                    if (id < 0) return;
                    // Reuse the existing worker thread and refresh events. No polling,
                    // database writes, or second query when the native result is recognized.
                    Object query = args.newInstance(id, collections.invoke(null, id));
                    Object availability = HookRuntime.invokeOriginalMethod(load,
                            worker.newInstance(AVAILABILITY_LOADER), new Object[]{call.args[0], query});
                    int visibility = chipVisibility(id, String.valueOf(availability));
                    if (visibility == 0) return;
                    call.setResult(result.newInstance(id, visibility));
                    OutOfSyncUiReconciler.log("native pending changes: " + (visibility == SHOW_CHIP));
                }
            });
            OutOfSyncUiReconciler.log("native review availability installed");
        } catch (Exception | LinkageError error) {
            HookRuntime.log(error);
        }
    }

    static int chipVisibility(int id, String result) {
        if (id < 0) return 0;
        String prefix = "LoaderResult{accountId=" + id + ", availability=";
        if ((prefix + "YES}").equals(result)) return SHOW_CHIP;
        if ((prefix + "NO}").equals(result)) return HIDE_CHIP;
        return 0;
    }

    private static Constructor<?> constructor(Class<?> owner, Class<?>... types)
            throws NoSuchMethodException {
        Constructor<?> ctor = owner.getDeclaredConstructor(types);
        ctor.setAccessible(true);
        return ctor;
    }
}
