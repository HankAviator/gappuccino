package io.github.hankaviator.gappuccino;
import java.util.*;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.instruction.*;
import org.jf.dexlib2.immutable.reference.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChromeInsecureDownloadDiscoveryTest {
    private static ImmutableMethod method(String owner,String name,List<String> params,List<org.jf.dexlib2.iface.instruction.Instruction> body){
        return new ImmutableMethod(owner,name,params.stream().map(p->new ImmutableMethodParameter(p,Set.of(),null)).toList(),"V",1,Set.of(),Set.of(),new ImmutableMethodImplementation(16,body,List.of(),List.of()));
    }
    private static Map<String,ClassDef> fixture(boolean booleanValue,boolean ambiguous){
        String bridge=ChromeInsecureDownloadDiscovery.BRIDGE,adapter="Lrenamed/Adapter;";
        var show=method(bridge,"showDialog",List.of("Lorg/chromium/ui/base/WindowAndroid;","Ljava/lang/String;","J","J"),
                List.of(new ImmutableInstruction21c(Opcode.NEW_INSTANCE,0,new ImmutableTypeReference(adapter))));
        var nativeCall=new ImmutableInstruction3rc(Opcode.INVOKE_STATIC_RANGE,0,6,new ImmutableMethodReference("LJ/N;","VJJZ",List.of("I","J","J","Z"),"V"));
        var unbox=new ImmutableInstruction35c(Opcode.INVOKE_VIRTUAL,1,0,0,0,0,0,new ImmutableMethodReference("Ljava/lang/Boolean;",booleanValue?"booleanValue":"toString",List.of(),booleanValue?"Z":"Ljava/lang/String;"));
        var result=method(adapter,"renamedResult",List.of("Ljava/lang/Object;"),List.of(unbox,nativeCall));
        List<ImmutableMethod> results=new ArrayList<>(List.of(result));
        if(ambiguous)results.add(method(adapter,"otherResult",List.of("Ljava/lang/Object;"),List.of(unbox,nativeCall)));
        var fields=List.of(new ImmutableField(adapter,"owner",bridge,1,null,Set.of(),Set.of()),new ImmutableField(adapter,"token","J",1,null,Set.of(),Set.of()));
        return Map.of(bridge,new ImmutableClassDef(bridge,1,"Ljava/lang/Object;",List.of(),null,Set.of(),List.of(),List.of(show)),
                adapter,new ImmutableClassDef(adapter,1,"Ljava/lang/Object;",List.of(ChromeDownloadDiscovery.CALLBACK),null,Set.of(),fields,results));
    }
    @Test public void resolvesBooleanAdapterWithoutHardcodedJniSelector(){
        var result=ChromeInsecureDownloadDiscovery.resolve(fixture(true,false));
        assertEquals("Lrenamed/Adapter;",result.adapter());assertEquals("owner",result.bridgeField());
        assertEquals("token",result.callbackField());assertEquals("renamedResult",result.resultMethod());assertEquals(3,result.callbackArgument());
    }
    @Test public void rejectsNonBooleanOrAmbiguousAdapters(){
        assertThrows(IllegalStateException.class,()->ChromeInsecureDownloadDiscovery.resolve(fixture(false,false)));
        assertThrows(IllegalStateException.class,()->ChromeInsecureDownloadDiscovery.resolve(fixture(true,true)));
    }
    @Test public void duplicateAndLocationBridgesAreNotTargets(){
        assertThrows(IllegalStateException.class,()->ChromeInsecureDownloadDiscovery.resolve(Map.of()));
        assertTrue(ChromeInsecureDownloadDiscovery.BRIDGE.endsWith("/InsecureDownloadDialogBridge;"));
    }
}
