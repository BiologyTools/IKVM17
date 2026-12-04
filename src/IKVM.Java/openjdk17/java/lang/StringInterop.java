package java.lang;

import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnmappableCharacterException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.List;
import java.util.Objects;
import java.util.Spliterator;
import java.util.StringJoiner;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Adapts the OpenJDK 17 byte-array string operations to IKVM's CLR string storage.
 */
final class StringInterop {
    private StringInterop() {
    }

    static String fromBytes(byte[] value, byte coder) {
        return new String(coder == String.LATIN1 ? StringLatin1.toChars(value) : StringUTF16.toChars(value));
    }

    static byte[] value(String value) {
        return StringUTF16.toBytes(value.toCharArray(), 0, value.length());
    }

    static String strip(String value) {
        int start = firstNonWhitespace(value);
        return value.substring(start, afterLastNonWhitespace(value, start));
    }

    static String stripLeading(String value) {
        return value.substring(firstNonWhitespace(value));
    }

    static String stripTrailing(String value) {
        return value.substring(0, afterLastNonWhitespace(value, 0));
    }

    private static int firstNonWhitespace(String value) {
        int index = 0;
        while (index < value.length()) {
            int codePoint = value.codePointAt(index);
            if (!Character.isWhitespace(codePoint)) {
                break;
            }
            index += Character.charCount(codePoint);
        }
        return index;
    }

    private static int afterLastNonWhitespace(String value, int start) {
        int end = value.length();
        while (end > start) {
            int codePoint = value.codePointBefore(end);
            if (!Character.isWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return end;
    }

    static Stream<String> lines(String value) {
        return StreamSupport.stream(new LineSpliterator(value, 0, value.length()), false);
    }

    private static final class LineSpliterator implements Spliterator<String> {
        private final String value;
        private final int end;
        private int index;

        LineSpliterator(String value, int start, int end) {
            this.value = value;
            this.index = start;
            this.end = end;
        }

        private int lineEnd(int start) {
            int position = start;
            while (position < end && !isLineTerminator(value.charAt(position))) {
                position++;
            }
            return position;
        }

        private int nextStart(int lineEnd) {
            if (lineEnd == end) {
                return end;
            }
            int next = lineEnd + 1;
            if (next < end && value.charAt(lineEnd) == '\r' && value.charAt(next) == '\n') {
                next++;
            }
            return next;
        }

        @Override
        public boolean tryAdvance(Consumer<? super String> action) {
            Objects.requireNonNull(action);
            if (index == end) {
                return false;
            }
            int start = index;
            int boundary = lineEnd(start);
            index = nextStart(boundary);
            action.accept(value.substring(start, boundary));
            return true;
        }

        @Override
        public Spliterator<String> trySplit() {
            int split = nextStart(lineEnd(index + (end - index) / 2));
            if (split == end) {
                return null;
            }
            Spliterator<String> prefix = new LineSpliterator(value, index, split);
            index = split;
            return prefix;
        }

        @Override
        public long estimateSize() {
            return end - index;
        }

        @Override
        public int characteristics() {
            return ORDERED | IMMUTABLE | NONNULL;
        }
    }

    private static boolean isLineTerminator(char value) {
        return value == '\r' || value == '\n';
    }

    static String indent(String value, int amount) {
        if (value.isEmpty()) {
            return "";
        }
        Stream<String> lines = lines(value);
        if (amount > 0) {
            String prefix = repeat(" ", amount);
            lines = lines.map(line -> prefix.concat(line));
        } else if (amount < 0) {
            lines = lines.map(line -> line.substring((int)Math.min(-(long)amount, firstNonWhitespace(line))));
        }
        return lines.collect(Collectors.joining("\n", "", "\n"));
    }

    static String stripIndent(String value) {
        if (value.isEmpty()) {
            return "";
        }
        boolean endsWithTerminator = isLineTerminator(value.charAt(value.length() - 1));
        List<String> lines = lines(value).toList();
        int remove = endsWithTerminator ? 0 : minimumIndent(lines);
        StringJoiner result = new StringJoiner("\n", "", endsWithTerminator ? "\n" : "");
        for (String line : lines) {
            int leading = firstNonWhitespace(line);
            if (leading == line.length()) {
                result.add("");
            } else {
                result.add(line.substring(remove, afterLastNonWhitespace(line, leading)));
            }
        }
        return result.toString();
    }

    private static int minimumIndent(List<String> lines) {
        int minimum = firstNonWhitespace(lines.get(lines.size() - 1));
        for (String line : lines) {
            int leading = firstNonWhitespace(line);
            if (leading < line.length()) {
                minimum = Math.min(minimum, leading);
            }
        }
        return minimum;
    }

    static String translateEscapes(String value) {
        int escape = value.indexOf('\\');
        if (escape < 0) {
            return value;
        }
        StringBuilder translated = new StringBuilder(value.length());
        translated.append(value, 0, escape);
        int length = value.length();
        for (int index = escape; index < length; index++) {
            char current = value.charAt(index);
            if (current != '\\') {
                translated.append(current);
                continue;
            }
            char code = ++index < length ? value.charAt(index) : '\0';
            switch (code) {
                case 'b' -> translated.append('\b');
                case 'f' -> translated.append('\f');
                case 'n' -> translated.append('\n');
                case 'r' -> translated.append('\r');
                case 's' -> translated.append(' ');
                case 't' -> translated.append('\t');
                case '\'', '"', '\\' -> translated.append(code);
                case '0', '1', '2', '3', '4', '5', '6', '7' -> {
                    int digitsLeft = code <= '3' ? 2 : 1;
                    int decoded = code - '0';
                    while (digitsLeft > 0 && index < length - 1) {
                        char digit = value.charAt(index + 1);
                        if (digit < '0' || digit > '7') {
                            break;
                        }
                        decoded = 8 * decoded + digit - '0';
                        index++;
                        digitsLeft--;
                    }
                    translated.append((char)decoded);
                }
                case '\n' -> { }
                case '\r' -> {
                    if (index < length - 1 && value.charAt(index + 1) == '\n') {
                        index++;
                    }
                }
                default -> throw new IllegalArgumentException(
                        String.format("Invalid escape sequence: \\%c \\\\u%04X", code, (int)code));
            }
        }
        return translated.toString();
    }

    static <R> R transform(String value, Function<? super String, ? extends R> function) {
        return function.apply(value);
    }

    static String valueOfCodePoint(int codePoint) {
        return new String(Character.toChars(codePoint));
    }

    static int indexOf(byte[] source, byte coder, int count, String target, int fromIndex) {
        int start = Math.max(0, fromIndex);
        int last = count - target.length();
        if (target.isEmpty()) {
            return Math.min(start, count);
        }
        for (int index = start; index <= last; index++) {
            if (matches(source, coder, index, target)) {
                return index;
            }
        }
        return -1;
    }

    static int lastIndexOf(byte[] source, byte coder, int count, String target, int fromIndex) {
        for (int index = Math.min(fromIndex, count - target.length()); index >= 0; index--) {
            if (matches(source, coder, index, target)) {
                return index;
            }
        }
        return -1;
    }

    private static boolean matches(byte[] source, byte coder, int start, String target) {
        for (int index = 0; index < target.length(); index++) {
            int offset = start + index;
            int current = coder == String.LATIN1 ? source[offset] & 0xFF : StringUTF16.getChar(source, offset);
            if (current != target.charAt(index)) {
                return false;
            }
        }
        return true;
    }

    static boolean contentEquals(String value, CharSequence sequence) {
        if (sequence instanceof StringBuffer) {
            synchronized (sequence) {
                return sameCharacters(value, sequence);
            }
        }
        return sequence instanceof String ? value.equals(sequence) : sameCharacters(value, sequence);
    }

    private static boolean sameCharacters(String value, CharSequence sequence) {
        int length = value.length();
        if (length != sequence.length()) {
            return false;
        }
        for (int index = 0; index < length; index++) {
            if (value.charAt(index) != sequence.charAt(index)) {
                return false;
            }
        }
        return true;
    }

    static String repeat(String value, int count) {
        int length = value.length();
        if (count < 0) {
            throw new IllegalArgumentException("count is negative: " + count);
        }
        if (count == 1) {
            return value;
        }
        if (count == 0 || length == 0) {
            return "";
        }
        if (length > Integer.MAX_VALUE / count) {
            throw new OutOfMemoryError("Required length exceeds implementation limit");
        }

        char[] result = new char[length * count];
        value.getChars(0, length, result, 0);
        int copied = length;
        while (copied < result.length - copied) {
            System.arraycopy(result, 0, result, copied, copied);
            copied *= 2;
        }
        System.arraycopy(result, 0, result, copied, result.length - copied);
        return new String(result);
    }

    static String decode(byte[] bytes) {
        return decode(bytes, 0, bytes.length);
    }

    static String decode(byte[] bytes, int offset, int length) {
        return decode(bytes, offset, length, Charset.defaultCharset());
    }

    static String decode(byte[] bytes, String charsetName) throws UnsupportedEncodingException {
        return decode(bytes, 0, bytes.length, charsetName);
    }

    static String decode(byte[] bytes, int offset, int length, String charsetName) throws UnsupportedEncodingException {
        return decode(bytes, offset, length, lookupCharset(charsetName));
    }

    static String decode(byte[] bytes, Charset charset) {
        return decode(bytes, 0, bytes.length, charset);
    }

    static String decode(byte[] bytes, int offset, int length, Charset charset) {
        Objects.requireNonNull(charset);
        checkBoundsOffCount(offset, length, bytes.length);
        return toString(charset.decode(ByteBuffer.wrap(bytes, offset, length)));
    }

    private static String toString(CharBuffer decoded) {
        char[] chars = new char[decoded.remaining()];
        decoded.get(chars);
        return new String(chars);
    }

    static byte[] getBytes(String text) {
        return getBytes(text, Charset.defaultCharset());
    }

    static byte[] getBytes(String text, String charsetName) throws UnsupportedEncodingException {
        return getBytes(text, lookupCharset(charsetName));
    }

    static byte[] getBytes(String text, Charset charset) {
        return toByteArray(charset.encode(CharBuffer.wrap(text)));
    }

    private static byte[] toByteArray(ByteBuffer encoded) {
        byte[] bytes = new byte[encoded.remaining()];
        encoded.get(bytes);
        return bytes;
    }

    static String newStringNoRepl(byte[] bytes, Charset charset) throws CharacterCodingException {
        if (bytes.length == 0) {
            return "";
        }
        return toString(charset.newDecoder().decode(ByteBuffer.wrap(bytes)));
    }

    static String newStringUTF8NoRepl(byte[] bytes, int offset, int length) {
        checkBoundsOffCount(offset, length, bytes.length);
        try {
            return toString(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes, offset, length)));
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException(exception);
        }
    }

    static byte[] getBytesNoRepl(String text, Charset charset) throws CharacterCodingException {
        try {
            return toByteArray(charset.newEncoder().encode(CharBuffer.wrap(text)));
        } catch (MalformedInputException exception) {
            if (charset == StandardCharsets.UTF_8) {
                throw new UnmappableCharacterException(exception.getInputLength());
            }
            throw exception;
        }
    }

    static byte[] getBytesUTF8NoRepl(String text) {
        try {
            return getBytesNoRepl(text, StandardCharsets.UTF_8);
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException(exception);
        }
    }

    static int decodeASCII(byte[] source, int sourceOffset, char[] destination, int destinationOffset, int length) {
        int index = 0;
        while (index < length && source[sourceOffset + index] >= 0) {
            destination[destinationOffset + index] = (char) source[sourceOffset + index];
            index++;
        }
        return index;
    }

    private static Charset lookupCharset(String name) throws UnsupportedEncodingException {
        Objects.requireNonNull(name);
        try {
            return Charset.forName(name);
        } catch (IllegalCharsetNameException | UnsupportedCharsetException exception) {
            throw new UnsupportedEncodingException(name);
        }
    }

    static void getBytes(String value, byte[] destination, int offset, byte coder) {
        getBytes(value, destination, 0, offset, coder, value.length());
    }

    static void getBytes(String value, byte[] destination, int sourceOffset, int offset, byte coder, int length) {
        if (coder != String.UTF16) {
            throw new IllegalArgumentException("Expected a UTF-16 destination");
        }

        for (int index = 0; index < length; index++) {
            StringUTF16.putChar(destination, offset + index, value.charAt(sourceOffset + index));
        }
    }

    static void checkIndex(int index, int length) {
        if (index < 0 || index >= length) {
            throw new StringIndexOutOfBoundsException(index);
        }
    }

    static void checkOffset(int offset, int length) {
        if (offset < 0 || offset > length) {
            throw new StringIndexOutOfBoundsException(offset);
        }
    }

    static void checkBoundsOffCount(int offset, int count, int length) {
        if (offset < 0 || count < 0 || offset > length - count) {
            throw new StringIndexOutOfBoundsException();
        }
    }

    static void checkBoundsBeginEnd(int begin, int end, int length) {
        if (begin < 0 || begin > end || end > length) {
            throw new StringIndexOutOfBoundsException();
        }
    }

    static String join(String prefix, String suffix, String delimiter, String[] elements, int size) {
        StringBuilder builder = new StringBuilder(prefix);
        for (int index = 0; index < size; index++) {
            if (index != 0) {
                builder.append(delimiter);
            }
            builder.append(elements[index]);
        }
        return builder.append(suffix).toString();
    }

    static boolean isBlank(String value) {
        return firstNonWhitespace(value) == value.length();
    }
}
