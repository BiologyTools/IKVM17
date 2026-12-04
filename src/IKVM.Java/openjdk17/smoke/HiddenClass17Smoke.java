import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.util.Arrays;

import static java.lang.invoke.MethodHandles.Lookup.ClassOption.NESTMATE;
import static java.lang.invoke.MethodHandles.Lookup.ClassOption.STRONG;

public final class HiddenClass17Smoke {
    private static final String INITIALIZED = "ikvm.smoke.hidden.initialized";
    private static int secret = 19;

    private static int readSecret() {
        return 23;
    }

    public static void main(String[] args) throws Throwable {
        var host = HiddenClass17Smoke.class;
        check(Payload.class.getNestHost() == host, "named nest member");
        check(Arrays.asList(host.getNestMembers()).contains(Payload.class), "named nest listing");

        var lookup = MethodHandles.lookup();
        var bytes = resource("hidden-payload.bin");
        var separate = lookup.defineHiddenClass(bytes, false);
        var data = new Object();
        var nestmate = lookup.defineHiddenClassWithClassData(bytes, data, false, NESTMATE, STRONG);
        var separateClass = separate.lookupClass();
        var hiddenClass = nestmate.lookupClass();
        check(separateClass.isHidden() && hiddenClass.isHidden(), "hidden flag");
        check(hiddenClass != separateClass && !hiddenClass.getName().equals(separateClass.getName()), "unique hidden identity");
        check(hiddenClass.getName().startsWith(Payload.class.getName() + "/"), "hidden class name");
        check(hiddenClass.describeConstable().isEmpty() && hiddenClass.getCanonicalName() == null, "non-nominal hidden class");
        check(hiddenClass.getClassLoader() == host.getClassLoader() && hiddenClass.getModule() == host.getModule(), "defining loader and module");
        check(hiddenClass.getNestHost() == host && hiddenClass.isNestmateOf(Payload.class), "hidden nestmate");
        check(separateClass.getNestHost() == separateClass && !separateClass.isNestmateOf(host), "independent hidden nest");
        check(Arrays.equals(separateClass.getNestMembers(), new Class<?>[] { separateClass }), "independent hidden nest listing");
        check(!Arrays.asList(host.getNestMembers()).contains(hiddenClass), "hidden nestmate is absent from the declared list");
        check(System.getProperty(INITIALIZED) == null, "lazy initialization");

        try {
            Class.forName(hiddenClass.getName(), false, host.getClassLoader());
            throw new AssertionError("hidden name was discoverable");
        } catch (ClassNotFoundException expected) {
        }

        var array = Array.newInstance(hiddenClass, 1, 1).getClass();
        check(array.getComponentType().getComponentType() == hiddenClass && !array.isHidden(), "hidden component type");
        check(array == Array.newInstance(hiddenClass, 2, 2).getClass(), "array identity");

        var classResult = MethodType.methodType(Class.class);
        check((Class<?>) nestmate.findStatic(hiddenClass, "self", classResult).invokeExact() == hiddenClass, "self class constant");
        check((Class<?>) nestmate.findStatic(hiddenClass, "caller", classResult).invokeExact() == hiddenClass, "caller-sensitive lookup");
        check("yes".equals(System.getProperty(INITIALIZED)), "initialization on invocation");
        check(MethodHandles.classData(nestmate, "_", Object.class) == data, "class data");
        check(MethodHandles.classData(separate, "_", Object.class) == null, "absent class data");
        var intResult = MethodType.methodType(int.class);
        check((int) nestmate.findStatic(hiddenClass, "readHost", intResult).invokeExact() == 42, "private nestmate access");
        try {
            int unused = (int) separate.findStatic(separateClass, "readHost", intResult).invokeExact();
            throw new AssertionError("private access outside the nest returned " + unused);
        } catch (IllegalAccessError expected) {
        }

        System.clearProperty(INITIALIZED);
        lookup.defineHiddenClass(bytes, true);
        check("yes".equals(System.getProperty(INITIALIZED)), "eager initialization");

        var namedBytes = resource("lookup-payload.bin");
        var named = lookup.defineClass(namedBytes);
        check(!named.isHidden() && Class.forName(named.getName(), false, host.getClassLoader()) == named, "named Lookup class");
        try {
            lookup.defineClass(namedBytes);
            throw new AssertionError("duplicate named definition was accepted");
        } catch (LinkageError expected) {
        }

        System.out.println("Java 17 hidden classes and Lookup.defineClass OK");
    }

    private static byte[] resource(String name) throws IOException {
        try (var stream = HiddenClass17Smoke.class.getResourceAsStream("/" + name)) {
            if (stream == null) {
                throw new AssertionError("Missing fixture resource " + name);
            }
            return stream.readAllBytes();
        }
    }

    private static void check(boolean condition, String operation) {
        if (!condition) {
            throw new AssertionError(operation);
        }
    }

    public static final class Payload {
        static {
            System.setProperty(INITIALIZED, "yes");
        }

        public static Class<?> self() {
            return Payload.class;
        }

        public static Class<?> caller() {
            return MethodHandles.lookup().lookupClass();
        }

        public static int readHost() {
            return secret + readSecret();
        }
    }
}

final class LookupPayload17 {
}
