package ikvm17.example;

import java.util.HexFormat;

public record Greeting(String name) {
    public String render() {
        return "Hello, " + name.strip() + "!";
    }

    public static String hexByte(int value) {
        return HexFormat.of().toHexDigits((byte) value);
    }
}
