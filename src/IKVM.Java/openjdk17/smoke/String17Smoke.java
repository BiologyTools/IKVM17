import java.lang.constant.Constable;
import java.lang.constant.ConstantDesc;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import java.util.IllegalFormatConversionException;
import java.util.List;
import java.util.Locale;

public final class String17Smoke {
    public static void main(String[] args) throws ReflectiveOperationException {
        checkWhitespace();
        checkLines();
        checkEscapes();
        checkFormattingAndTransformation();
        checkConstants();
        checkCodePointsAndBuilders();
        System.out.println("Java 17 string methods OK");
    }

    private static void checkWhitespace() {
        String text = "\t\u2002\uD83D\uDE42\u2003\n";
        equal("\uD83D\uDE42", text.strip());
        equal("\uD83D\uDE42\u2003\n", text.stripLeading());
        equal("\t\u2002\uD83D\uDE42", text.stripTrailing());
        equal("", " \u2002\t".strip());
        equal("\u00A0\uD800\u00A0", " \u00A0\uD800\u00A0 ".strip());
        equal(true, "\t\u2003".isBlank());
        equal(false, "\u00A0".isBlank());
    }

    private static void checkLines() {
        String text = "first\r\n\rsecond\nthird\u2028still third\r\n";
        List<String> expected = List.of("first", "", "second", "third\u2028still third");
        equal(expected, text.lines().toList());
        equal(expected, text.lines().parallel().toList());
        String mixed = "\r\na\nb\r".repeat(200);
        equal(mixed.lines().toList(), mixed.lines().parallel().toList());
        equal(List.of(), "".lines().toList());
        equal(List.of(""), "\r\n".lines().toList());
        equal("tail", "a\r\ntail".lines().skip(1).findFirst().orElseThrow());

        equal("  a\n  \tb\n", "a\r\n\tb".indent(2));
        equal("a\n b\n", "\ta\r\n\u2002 b".indent(-1));
        equal("a\nb\n", " \ta\r\n\u2002 b".indent(Integer.MIN_VALUE));
        equal("a\n", "a\r".indent(0));
        equal("", "".indent(20));
        equal("  a\n    b\n", "  a \r\n    b\t\r".stripIndent());
        equal("a\n  b\n", "  a \r\n    b\t\r  ".stripIndent());
        equal("  a\n\n  b", "   a\n\t\r   b".indent(-1).stripTrailing());
        equal("\n", "  \r\t".stripIndent());
    }

    private static void checkEscapes() {
        equal("\b\f\n\r \t\"'\\", "\\b\\f\\n\\r\\s\\t\\\"\\'\\\\".translateEscapes());
        equal("A\u00FF 0\0x", "\\101\\377\\400\\0x".translateEscapes());
        equal("abcd", "a\\\r\nb\\\rc\\\nd".translateEscapes());
        equal("literal\r\n", "literal\r\n".translateEscapes());
        throwsType(IllegalArgumentException.class, () -> "\\9".translateEscapes());
        throwsType(IllegalArgumentException.class, () -> "\\u0041".translateEscapes());
        throwsType(IllegalArgumentException.class, () -> "end\\".translateEscapes());
    }

    private static void checkFormattingAndTransformation() throws ReflectiveOperationException {
        Locale previous = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            equal("value=1,234.5", "value=%,.1f".formatted(1234.5));
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previous);
        }
        equal("null", "%s".formatted((Object[])null));
        throwsType(IllegalFormatConversionException.class, () -> "%d".formatted("text"));
        equal(true, String.class.getMethod("formatted", Object[].class).isVarArgs());

        equal(4, "text".transform(String::length));
        equal(null, "text".transform(text -> null));
        throwsType(NullPointerException.class, () -> "text".transform(null));
        throwsType(NullPointerException.class, () -> ((String)null).transform(text -> "ignored"));
        equal("R", String.class.getMethod("transform", java.util.function.Function.class).getGenericReturnType().getTypeName());
        ParameterizedType lines = (ParameterizedType)String.class.getMethod("lines").getGenericReturnType();
        equal(String.class, lines.getActualTypeArguments()[0]);
    }

    private static void checkConstants() throws ReflectiveOperationException {
        Object value = new String(new char[] {'t', 'e', 'x', 't'});
        equal(List.of(Constable.class, ConstantDesc.class), Arrays.stream(String.class.getInterfaces())
                .filter(type -> type == Constable.class || type == ConstantDesc.class).toList());
        equal(true, ConstantDesc.class.isSealed());
        equal(true, Arrays.asList(ConstantDesc.class.getPermittedSubclasses()).contains(String.class));
        equal(true, ((Constable)value).describeConstable().orElseThrow() == value);
        ConstantDesc[] descriptors = {(ConstantDesc)value, Integer.valueOf(42)};
        equal(true, descriptors[0].resolveConstantDesc(null) == value);
        equal(42, descriptors[1].resolveConstantDesc(null));
        equal(true, ((String)value).resolveConstantDesc(null) == value);
        Object[] erased = descriptors;
        ConstantDesc[] copy = (ConstantDesc[])erased.clone();
        equal(ConstantDesc[].class, copy.getClass());
        equal(true, copy != descriptors && copy[0] == value);
    }

    private static void checkCodePointsAndBuilders() {
        equal("A", Character.toString('A'));
        equal("\uD83D\uDE42", Character.toString(0x1F642));
        equal("\uD800", Character.toString(0xD800));
        throwsType(IllegalArgumentException.class, () -> Character.toString(0x110000));

        String text = "a\uD83D\uDE42-a\uD83D\uDE42";
        String target = "a\uD83D\uDE42";
        StringBuilder builder = new StringBuilder(80).append(text);
        StringBuffer buffer = new StringBuffer(80).append(text);
        equal(0, builder.indexOf(target, -5));
        equal(4, builder.indexOf(target, 1));
        equal(4, builder.lastIndexOf(target, Integer.MAX_VALUE));
        equal(0, buffer.lastIndexOf(target, 3));
        equal(-1, buffer.lastIndexOf("", -1));
        equal(-1, buffer.indexOf("\0"));
        equal(text.length(), builder.indexOf("", Integer.MAX_VALUE));
        equal(true, text.contentEquals(builder));
        equal(true, text.contentEquals((CharSequence)buffer));
        equal(false, text.contentEquals(builder.append('!')));
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void throwsType(Class<? extends RuntimeException> expected, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            if (expected.isInstance(failure)) {
                return;
            }
            throw failure;
        }
        throw new AssertionError("Expected " + expected.getName());
    }
}
