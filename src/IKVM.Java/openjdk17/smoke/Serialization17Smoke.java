import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;

public class Serialization17Smoke {
    private record Selection(String name, int count) implements Serializable {
        private static int constructions;
        private static boolean reject;

        private Selection {
            constructions++;
            if (reject) {
                throw new IllegalArgumentException("rejected by canonical constructor");
            }
        }
    }

    private static class Parent {
        private static int constructions;
        private final int parentState;

        protected Parent() {
            constructions++;
            parentState = 17;
        }
    }

    private static class Intermediate extends Parent implements Serializable {
        private static int constructions;

        private Intermediate() {
            constructions++;
        }
    }

    private static class Entry extends Intermediate {
        private static int constructions;
        private final String label;
        private final int count;

        private Entry(String label, int count) {
            constructions++;
            this.label = label;
            this.count = count;
        }
    }

    private static byte[] encode(Object value) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream stream = new ObjectOutputStream(bytes)) {
            stream.writeObject(value);
        }
        return bytes.toByteArray();
    }

    private static Object decode(byte[] bytes) throws Exception {
        try (ObjectInputStream stream = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return stream.readObject();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Object[] testValues() {
        return new Object[] { new Selection("IKVM", 17), new Entry("OpenJDK", 11) };
    }

    private static void checkDecoded(byte[] bytes) throws Exception {
        int recordConstructions = Selection.constructions;
        int parentConstructions = Parent.constructions;
        int intermediateConstructions = Intermediate.constructions;
        int entryConstructions = Entry.constructions;
        Object[] values = (Object[]) decode(bytes);
        Selection selection = (Selection) values[0];
        check("IKVM".equals(selection.name()) && selection.count() == 17, "record component values");
        check(Selection.constructions == recordConstructions + 1, "record canonical constructor");
        Entry entry = (Entry) values[1];
        check("OpenJDK".equals(entry.label) && entry.count == 11, "ordinary serializable fields");
        check(((Parent) entry).parentState == 17, "non-serializable superclass state");
        check(Parent.constructions == parentConstructions + 1, "non-serializable superclass constructor");
        check(Intermediate.constructions == intermediateConstructions, "serializable superclass constructor ran");
        check(Entry.constructions == entryConstructions, "ordinary serializable subclass constructor ran");
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("write")) {
            Files.write(Path.of(args[1]), encode(testValues()));
        } else if (args.length == 2 && args[0].equals("read")) {
            checkDecoded(Files.readAllBytes(Path.of(args[1])));
        } else {
            byte[] bytes = encode(testValues());
            checkDecoded(bytes);
            Selection.reject = true;
            try {
                decode(bytes);
                throw new AssertionError("invalid record was deserialized");
            } catch (InvalidObjectException exception) {
                check(exception.getCause() instanceof IllegalArgumentException, "record validation exception");
            }
        }
        System.out.println("Java 17 object serialization OK");
    }
}
