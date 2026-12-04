package mrfixture;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class MultiRelease17Smoke {
    public static void main(String[] args) throws Exception {
        int expected = Integer.parseInt(args[0]);
        int fallback = expected < 11 ? 8 : 11;
        if (Variant.release() != expected || !Integer.toString(expected).equals(read("value.txt"))) {
            throw new AssertionError("Java version selection for the class and resource");
        }
        if (Fallback.release() != fallback || !Integer.toString(fallback).equals(read("fallback.txt"))) {
            throw new AssertionError("Java version selection when a higher version is absent");
        }
        if (!"base metadata".equals(read("/META-INF/value.txt"))) {
            throw new AssertionError("META-INF must use the base entry");
        }
        try {
            Class.forName("mrfixture.VersionOnly");
            if (expected != 17) {
                throw new AssertionError("Loaded a class outside the selected Java version");
            }
        } catch (ClassNotFoundException exception) {
            if (expected == 17) {
                throw exception;
            }
        }

        if (expected >= 11) {
            try (DataInputStream input = new DataInputStream(open("Variant.class"))) {
                if (input.readInt() != 0xcafebabe) {
                    throw new AssertionError("Missing selected class bytes");
                }
                input.readUnsignedShort();
                if (input.readUnsignedShort() != expected + 44) {
                    throw new AssertionError("Class resource has the wrong Java version");
                }
            }
        }
        System.out.println("Multi-release JAR selected Java " + expected);
    }

    private static InputStream open(String name) {
        InputStream input = MultiRelease17Smoke.class.getResourceAsStream(name);
        if (input == null) {
            throw new AssertionError("Missing resource " + name);
        }
        return input;
    }

    private static String read(String name) throws Exception {
        try (InputStream input = open(name)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[128];
            for (int count; (count = input.read(buffer)) != -1;) {
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
