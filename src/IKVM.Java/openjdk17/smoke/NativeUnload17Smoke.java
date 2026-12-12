import java.io.File;
import jdk.internal.loader.NativeLibraries;
import jdk.internal.loader.NativeLibrary;

public class NativeUnload17Smoke {
    public static void main(String[] args) throws Exception {
        NativeLibraries libraries = NativeLibraries.rawNativeLibraries(Object.class, false);
        for (int i = 0; i < 2; i++) {
            NativeLibrary library = libraries.loadLibrary(Object.class, new File(args[0]));
            if (library == null || library.find("fixture_value") == 0)
                throw new AssertionError("native library load or symbol lookup failed");
            libraries.unload(library);
            if (libraries.find("fixture_value") != 0)
                throw new AssertionError("native library remained registered");
        }
        System.out.println("Java 17 raw native load/unload/reload OK");
    }
}
