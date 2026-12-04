import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.util.List;

public class Record17Smoke {
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.RECORD_COMPONENT)
    public @interface ComponentLabel {
        int value();
        int rank() default 1;
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE_USE)
    public @interface TypeLabel {
        String value();
    }

    public record Row(@ComponentLabel(17) @TypeLabel("names") List<String> names, int count) {
        private static final long VERSION = 17;
    }
    public record Empty() { }
    public record Primitives(boolean z, byte b, short s, char c, int i, long j, float f, double d) { }

    public static void main(String[] args) throws Exception {
        Row row = new Row(List.of("IKVM"), 3);
        Row same = new Row(List.of("IKVM"), 3);
        require(row.equals(same) && row.hashCode() == same.hashCode(), "record equality and hash code");
        require(!row.equals(new Row(List.of("IKVM"), 7)), "different component");
        require(row.toString().equals("Row[names=[IKVM], count=3]"), "record string");
        Primitives primitives = new Primitives(true, (byte) 2, (short) 3, 'x', 4, 5L, 6.5f, 7.5);
        Primitives equalPrimitives = new Primitives(true, (byte) 2, (short) 3, 'x', 4, 5L, 6.5f, 7.5);
        require(primitives.equals(equalPrimitives) && primitives.hashCode() == equalPrimitives.hashCode(),
                "all primitive component getters");
        require(primitives.toString().equals("Primitives[z=true, b=2, s=3, c=x, i=4, j=5, f=6.5, d=7.5]"),
                "primitive record string");
        record Local$Record(int id) { }
        require(Local$Record.class.isLocalClass(), "local record");
        require(new Local$Record(3).toString().equals("Local$Record[id=3]"), "local record simple name");
        Class<?> anonymous = new Object() { }.getClass();
        require(anonymous.isAnonymousClass() && anonymous.getSimpleName().isEmpty(), "anonymous class simple name");
        require(!Record.class.isRecord() && !Row[].class.isRecord() && !int.class.isRecord(), "non-records");
        require(Record.class.getRecordComponents() == null, "base record class");
        require(Empty.class.isRecord() && Empty.class.getRecordComponents().length == 0, "empty record");
        require(Row.class.isRecord(), "record identity");
        RecordComponent[] components = Row.class.getRecordComponents();
        require(components.length == 2, "component count");
        RecordComponent names = components[0];
        require(names.getName().equals("names") && names.getType() == List.class, "reference component");
        require(names.getDeclaringRecord() == Row.class, "declaring record");
        require(names.getAccessor().invoke(row).equals(row.names()), "component accessor");
        require(names.getGenericType() instanceof ParameterizedType type
                && type.getActualTypeArguments()[0] == String.class, "parameterized component type");
        ComponentLabel componentLabel = names.getAnnotation(ComponentLabel.class);
        require(componentLabel.value() == 17 && componentLabel.rank() == 1, "component declaration annotation");
        require(names.getAnnotatedType().getAnnotation(TypeLabel.class).value().equals("names"),
                "component type annotation");
        RecordComponent count = components[1];
        require(count.getName().equals("count") && count.getType() == int.class, "primitive component");
        require(count.getAccessor().invoke(row).equals(3), "primitive accessor");
        Field field = Row.class.getDeclaredField("count");
        require(field.trySetAccessible() && field.getInt(row) == 3, "record field read");
        try {
            field.setInt(row, 7);
            throw new AssertionError("Replaced a record's final field");
        } catch (IllegalAccessException expected) { }

        Field version = Row.class.getDeclaredField("VERSION");
        require(version.trySetAccessible() && version.getLong(null) == 17, "static constant field read");
        System.out.println("Java 17 records OK");
    }

    private static void require(boolean condition, String detail) {
        if (!condition)
            throw new AssertionError(detail);
    }
}
