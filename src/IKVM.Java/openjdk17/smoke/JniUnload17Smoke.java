import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

public class JniUnload17Smoke {
    public static void main(String[] args) throws Exception {
        NativeUnload17Victim.load(args[0]);
        long handle = NativeUnload17Victim.handle();
        if (handle == 0) throw new AssertionError("JNI library was not loaded");
        Class<?> nativeLibraries = Class.forName("jdk.internal.loader.NativeLibraries");
        Method unload = nativeLibraries.getDeclaredMethod("unload", String.class, boolean.class, boolean.class, long.class);
        unload.setAccessible(true);
        unload.invoke(null, args[0], false, true, handle);
        if (!Files.exists(Path.of(args[1]))) throw new AssertionError("JNI_OnUnload was not called");
        System.out.println("Java 17 JNI_OnUnload OK");
    }
}
