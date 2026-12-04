import java.util.HexFormat;

public final class BootModule17Smoke {
    public static void main(String[] args) {
        Module base = ModuleLayer.boot().findModule("java.base").orElseThrow();
        if (base != String.class.getModule() || base != int[][].class.getModule()
                || base.getClassLoader() != null || BootModule17Smoke.class.getModule().isNamed()) {
            throw new AssertionError("Unexpected bootstrap module identity");
        }

        Runtime.Version version = Runtime.version();
        String openjdkVersion = System.getProperty("openjdk.version");
        if (version.feature() != 17 || !"17".equals(System.getProperty("java.vm.specification.version"))
                || !"61.0".equals(System.getProperty("java.class.version"))
                || (openjdkVersion != null && !version.toString().equals(openjdkVersion))) {
            throw new AssertionError("Unexpected Java runtime version properties");
        }

        byte[] bytes = {0, 0x17, (byte) 0xff};
        if (!"0017ff".equals(HexFormat.of().formatHex(bytes))) {
            throw new AssertionError("Unexpected HexFormat result");
        }

        if (String.CASE_INSENSITIVE_ORDER.compare("Example.JAR", "example.jar") != 0
                || String.CASE_INSENSITIVE_ORDER.compare("\uD801\uDC00", "\uD801\uDC28") != 0
                || String.CASE_INSENSITIVE_ORDER.compare("a", "B") >= 0) {
            throw new AssertionError("Unexpected case-insensitive ordering");
        }

        String text = "\u03B2\uD83D\uDE42";
        if (!"[[[".equals("[".repeat(3)) || text.repeat(1) != text || !text.repeat(0).isEmpty()
                || !"".repeat(Integer.MAX_VALUE).isEmpty() || !text.concat(text).equals(text.repeat(2))) {
            throw new AssertionError("Unexpected String.repeat result");
        }
        try {
            text.repeat(-1);
            throw new AssertionError("Accepted a negative repeat count");
        } catch (IllegalArgumentException expected) { }
        try {
            text.repeat(Integer.MAX_VALUE);
            throw new AssertionError("Accepted an unrepresentable result length");
        } catch (OutOfMemoryError expected) { }

        System.out.println("Java 17 java.base and HexFormat OK");
    }
}
