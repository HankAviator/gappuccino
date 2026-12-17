package io.github.hankaviator.gappuccino;

import java.util.*;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.iface.reference.*;

/** Find Chrome's own boolean completion adapter, not a version-specific JNI index. */
final class ChromeInsecureDownloadDiscovery {
    static final String BRIDGE="Lorg/chromium/chrome/browser/download/InsecureDownloadDialogBridge;";
    record Mapping(String adapter,String bridgeField,String callbackField,String resultMethod,int callbackArgument) {}
    static Mapping resolve(Map<String,? extends ClassDef> classes){
        ClassDef bridge=classes.get(BRIDGE);
        if(bridge==null)throw new IllegalStateException("Insecure download bridge missing");
        List<Mapping> candidates=new ArrayList<>();
        for(Method show:bridge.getMethods()){
            if(!show.getName().equals("showDialog") || !show.getReturnType().equals("V") || show.getImplementation()==null)continue;
            List<String> params=new ArrayList<>();
            for(CharSequence parameter:show.getParameterTypes())params.add(parameter.toString());
            if(!params.equals(List.of("Lorg/chromium/ui/base/WindowAndroid;","Ljava/lang/String;","J","J")))continue;
            for(var ins:show.getImplementation().getInstructions()){
                if(ins.getOpcode()!=Opcode.NEW_INSTANCE || !(ins instanceof ReferenceInstruction r) || !(r.getReference() instanceof TypeReference ref))continue;
                ClassDef adapter=classes.get(ref.getType());
                if(adapter==null || !adapter.getInterfaces().contains(ChromeDownloadDiscovery.CALLBACK))continue;
                List<Field> fields=new ArrayList<>();adapter.getInstanceFields().forEach(fields::add);
                if(fields.size()!=2)continue;
                Field owner=null,callback=null;
                for(Field field:fields){if(field.getType().equals(BRIDGE))owner=field;else if(field.getType().equals("J"))callback=field;}
                if(owner==null || callback==null)continue;
                List<Method> results=new ArrayList<>();
                for(Method method:adapter.getMethods()){
                    if(!method.getParameterTypes().equals(List.of("Ljava/lang/Object;")) || !method.getReturnType().equals("V") || method.getImplementation()==null)continue;
                    boolean booleanResult=false,nativeCompletion=false;
                    for(var op:method.getImplementation().getInstructions())if(op instanceof ReferenceInstruction rr && rr.getReference() instanceof MethodReference m){
                        if(m.getDefiningClass().equals("Ljava/lang/Boolean;") && m.getName().equals("booleanValue") && m.getParameterTypes().isEmpty())booleanResult=true;
                        if(m.getDefiningClass().equals("LJ/N;") && m.getReturnType().equals("V"))nativeCompletion=true;
                    }
                    if(booleanResult && nativeCompletion)results.add(method);
                }
                if(results.size()==1)candidates.add(new Mapping(adapter.getType(),owner.getName(),callback.getName(),results.get(0).getName(),3));
            }
        }
        if(candidates.size()!=1)throw new IllegalStateException("Ambiguous insecure download adapter: "+candidates.size());
        return candidates.get(0);
    }
    private ChromeInsecureDownloadDiscovery(){}
}
