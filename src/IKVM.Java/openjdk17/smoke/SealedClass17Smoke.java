import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class SealedClass17Smoke {
    public static sealed class PublicBase permits PublicLeaf { }

    public static final class PublicLeaf extends PublicBase { }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            require(BaseShape17.class.isSealed(), "sealed class with unresolved subclass");
            require(BaseShape17.class.getPermittedSubclasses().length == 0, "unresolved subclass omitted");
            System.out.println("Java 17 sealed class with missing subclass OK");
            return;
        }

        require(Shape17.class.isSealed(), "sealed interface");
        require(BaseShape17.class.isSealed(), "sealed class");
        require(Arrays.equals(Shape17.class.getPermittedSubclasses(),
                new Class<?>[] { BaseShape17.class, PlainShape17.class }), "permitted implementations");
        require(Arrays.equals(BaseShape17.class.getPermittedSubclasses(),
                new Class<?>[] { LeafShape17.class }), "permitted subclasses");
        require(PlainShape17.class.getPermittedSubclasses() == null, "non-sealed implementation");
        require(!LeafShape17.class.isSealed() && !Shape17[].class.isSealed() && !int.class.isSealed(),
                "ordinary, array, and primitive classes");
        require(new LeafShape17() instanceof Shape17, "permitted constructor");

        rejectsRenamedDefinition("LeafShape17", "FakeShape17");
        rejectsRenamedDefinition("PlainShape17", "OtherShape17");
        rejectsDifferentLoader();
        System.out.println("Java 17 sealed classes OK");
    }

    private static void rejectsRenamedDefinition(String source, String target) throws Exception {
        byte[] code = readPayload(source);

        // Change just the class name so its previously valid direct superclass or interface remains.
        byte[] from = source.getBytes(StandardCharsets.US_ASCII);
        byte[] to = target.getBytes(StandardCharsets.US_ASCII);
        require(from.length == to.length, "same-length class names");
        boolean replaced = false;
        for (int i = 0; i <= code.length - from.length; i++) {
            if (Arrays.equals(code, i, i + from.length, from, 0, from.length)) {
                System.arraycopy(to, 0, code, i, to.length);
                replaced = true;
                i += from.length - 1;
            }
        }
        require(replaced, "class name found");

        try {
            MethodHandles.lookup().defineClass(code);
            throw new AssertionError("Defined unauthorized subclass " + target);
        } catch (IncompatibleClassChangeError expected) {
            require(expected.getMessage().contains(target), "sealed-type linkage diagnostic");
        }
    }

    private static void rejectsDifferentLoader() throws Exception {
        byte[] code = readPayload("SealedClass17Smoke$PublicLeaf");
        class ChildLoader extends ClassLoader {
            Class<?> define() {
                return defineClass(PublicLeaf.class.getName(), code, 0, code.length);
            }
        }
        try {
            new ChildLoader().define();
            throw new AssertionError("Defined permitted subclass in a different loader");
        } catch (IncompatibleClassChangeError expected) {
            require(expected.getMessage().contains(PublicBase.class.getName()), "sealed-type loader diagnostic");
        }
    }

    private static byte[] readPayload(String source) throws Exception {
        try (InputStream stream = SealedClass17Smoke.class.getResourceAsStream("/" + source + ".bin")) {
            return stream.readAllBytes();
        }
    }

    private static void require(boolean condition, String detail) {
        if (!condition)
            throw new AssertionError(detail);
    }
}

sealed interface Shape17 permits BaseShape17, PlainShape17 { }

sealed class BaseShape17 implements Shape17 permits LeafShape17 { }

final class LeafShape17 extends BaseShape17 { }

non-sealed class PlainShape17 implements Shape17 { }
