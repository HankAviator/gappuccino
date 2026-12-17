package io.github.hankaviator.gappuccino;

import android.app.Application;
import android.content.Context;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import io.github.hankaviator.gappuccino.runtime.*;

final class ChromeDownloadHook {
    private static final String BRIDGE = "org.chromium.chrome.browser.download.DangerousDownloadDialogBridge";
    private static boolean attempted;
    private static boolean insecureAttempted;
    private static ChromeInsecureDownloadDiscovery.Mapping insecureMapping;
    static void install() {
        Reflection.findAndHookMethod(Application.class, "attach", Context.class, new Callback() {
            @Override protected void afterHookedMethod(MethodHookParam call) {
                Context context = (Context) call.args[0];
                try {
                    ClassLoader loader = context.getClassLoader();
                    Class<?> bridge = Reflection.findClassIfExists(BRIDGE, loader);
                    if (bridge == null) {
                        loader = context.createContextForSplit("chrome").getClassLoader();
                        bridge = Class.forName(BRIDGE, false, loader);
                    }
                    ClassLoader chromeLoader = loader;
                    HookRuntime.hookAllMethods(bridge, "showDialog", new Callback() {
                        @Override protected void beforeHookedMethod(MethodHookParam call) {
                            prepare(context, chromeLoader);
                        }
                    });
                    HookRuntime.log("Gappuccino: Chrome download confirmation trigger installed");
                    installInsecure(context, chromeLoader);
                } catch (Throwable error) { HookRuntime.log("Gappuccino: Chrome download confirmation unavailable: " + error); }
            }
        });
    }
    private static boolean enabled(){
        return new HookPreferences(BuildConfig.APPLICATION_ID,FeatureSettings.FILE).getBoolean("chrome_skip_download_confirmation",true);
    }
    private static List<File> apks(Context context){
        var info=context.getApplicationInfo();List<File> files=new ArrayList<>();files.add(new File(info.sourceDir));
        if(info.splitSourceDirs!=null)for(String path:info.splitSourceDirs)files.add(new File(path));return files;
    }
    private static void installInsecure(Context context,ClassLoader loader){
        Class<?> bridge=Reflection.findClassIfExists(className(ChromeInsecureDownloadDiscovery.BRIDGE),loader);
        if(bridge==null)return;
        HookRuntime.hookAllMethods(bridge,"showDialog",new Callback(){
            @Override protected void beforeHookedMethod(MethodHookParam call)throws Throwable{
                if(!enabled())return;
                synchronized(ChromeDownloadHook.class){
                    if(!insecureAttempted){insecureAttempted=true;
                        try{insecureMapping=ChromeInsecureDownloadDiscovery.resolve(ChromeDownloadDiscovery.loadClasses(apks(context)));}
                        catch(Throwable error){HookRuntime.log("Gappuccino: insecure download adapter unavailable: "+error);}
                    }
                }
                var map=insecureMapping;if(map==null)return;
                Class<?> adapter=Class.forName(className(map.adapter()),false,loader);
                Constructor<?> constructor=adapter.getDeclaredConstructor();constructor.setAccessible(true);
                Object callback=constructor.newInstance();
                Field owner=adapter.getDeclaredField(map.bridgeField());owner.setAccessible(true);owner.set(callback,call.thisObject);
                Field token=adapter.getDeclaredField(map.callbackField());token.setAccessible(true);token.setLong(callback,(Long)call.args[map.callbackArgument()]);
                Method result=adapter.getDeclaredMethod(map.resultMethod(),Object.class);result.setAccessible(true);
                call.setResult(null);
                try{result.invoke(callback,Boolean.TRUE);}catch(InvocationTargetException error){HookRuntime.log(error.getCause());}
                HookRuntime.log("Gappuccino: accepted Chrome insecure-site download confirmation");
            }
        });
    }
    private static synchronized void prepare(Context context, ClassLoader loader) {
        if (attempted) return;
        attempted = true;
        try {
            List<File> apks = new ArrayList<>();
            var info = context.getApplicationInfo();
            apks.add(new File(info.sourceDir));
            if (info.splitSourceDirs != null) for (String split : info.splitSourceDirs) apks.add(new File(split));
            var mapping = ChromeDownloadDiscovery.resolve(apks);
            Class<?> owner = Class.forName(className(mapping.owner()), false, loader);
            Class<?>[] params = new Class<?>[mapping.parameters().size()];
            for (int i = 0; i < params.length; i++) {
                String p = mapping.parameters().get(i);
                params[i] = switch (p) { case "I" -> int.class; case "J" -> long.class; case "Z" -> boolean.class;
                    default -> Class.forName(className(p), false, loader); };
            }
            Method show = owner.getDeclaredMethod(mapping.method(), params);
            Method result = params[mapping.callback()].getMethod(mapping.callbackMethod(), Object.class);
            HookRuntime.hookMethod(show, new Callback() {
                @Override protected void beforeHookedMethod(MethodHookParam call) throws Throwable {
                    if (!new HookPreferences(BuildConfig.APPLICATION_ID, FeatureSettings.FILE).getBoolean("chrome_skip_download_confirmation", true)) return;
                    Object callback = call.args[mapping.callback()];
                    if (callback == null) return;
                    // Mark handled before delivering Chrome's callback: never invoke it twice
                    // if its own completion code throws after accepting the download.
                    call.setResult(null);
                    try { result.invoke(callback, ChromeDownloadDiscovery.accepted(mapping.result())); }
                    catch (InvocationTargetException error) { HookRuntime.log(error.getCause()); }
                    HookRuntime.log("Gappuccino: accepted Chrome file/site download confirmation");
                }
            });
            HookRuntime.log("Gappuccino: Chrome download confirmation discovered (" + mapping.result() + ")");
        } catch (Throwable error) { HookRuntime.log("Gappuccino: Chrome download discovery unavailable; original confirmation retained: " + error); }
    }
    private static String className(String descriptor) { return descriptor.substring(1, descriptor.length()-1).replace('/', '.'); }
    private ChromeDownloadHook() {}
}
