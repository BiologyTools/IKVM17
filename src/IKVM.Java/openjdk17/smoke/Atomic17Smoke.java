import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;

public final class Atomic17Smoke {
    private boolean flag;
    private static volatile byte tag;
    private char code = 'x';
    private short count = 17;
    private int index = 1;
    private long epoch = 5;
    private volatile Object payload = new Object();

    private static void check(boolean condition, String operation) {
        if (!condition) {
            throw new AssertionError(operation);
        }
    }

    public static void main(String[] args) throws Exception {
        var test = new Atomic17Smoke();
        var lookup = MethodHandles.lookup();
        var flag = lookup.findVarHandle(Atomic17Smoke.class, "flag", boolean.class);
        var tag = lookup.findStaticVarHandle(Atomic17Smoke.class, "tag", byte.class);
        var code = lookup.findVarHandle(Atomic17Smoke.class, "code", char.class);
        var count = lookup.findVarHandle(Atomic17Smoke.class, "count", short.class);
        var index = lookup.findVarHandle(Atomic17Smoke.class, "index", int.class);
        var epoch = lookup.findVarHandle(Atomic17Smoke.class, "epoch", long.class);
        var payload = lookup.findVarHandle(Atomic17Smoke.class, "payload", Object.class);

        check(flag.compareAndSet(test, false, true), "boolean compare-and-set");
        check(!flag.compareAndSet(test, false, true), "boolean failed compare-and-set");
        check((boolean) flag.compareAndExchange(test, true, false) && !test.flag, "boolean compare-and-exchange");
        check((byte) tag.compareAndExchange((byte) 0, (byte) -12) == 0, "static byte compare-and-exchange");
        check((byte) tag.compareAndExchange((byte) 0, (byte) 7) == -12 && Atomic17Smoke.tag == -12,
            "static byte failed compare-and-exchange");
        check((char) code.compareAndExchange(test, 'x', '\u0153') == 'x', "char compare-and-exchange");
        check(test.code == '\u0153' && test.count == 17, "char field and nearby short");
        check((short) count.compareAndExchange(test, (short) 17, (short) -3) == 17, "short compare-and-exchange");
        check(test.count == -3 && test.code == '\u0153', "short field and nearby char");
        check((int) index.compareAndExchange(test, 1, 4) == 1 && test.index == 4, "int compare-and-exchange");
        check((long) epoch.compareAndExchange(test, 5L, 10L) == 5L && test.epoch == 10, "long compare-and-exchange");

        Object oldPayload = test.payload;
        Object newPayload = new Object();
        check(payload.compareAndExchange(test, oldPayload, newPayload) == oldPayload && test.payload == newPayload,
            "reference compare-and-exchange");
        var updater = AtomicReferenceFieldUpdater.newUpdater(Atomic17Smoke.class, Object.class, "payload");
        check(updater.compareAndSet(test, newPayload, oldPayload) && updater.get(test) == oldPayload,
            "reference field updater compare-and-set");

        VarHandle tags = MethodHandles.arrayElementVarHandle(byte[].class);
        byte[] array = {1, 2, 3};
        check((byte) tags.compareAndExchange(array, 1, (byte) 2, (byte) 7) == 2, "array byte compare-and-exchange");
        check(array[0] == 1 && array[1] == 7 && array[2] == 3, "neighboring array elements");
        System.out.println("Java 17 field and array atomic operations OK");
    }
}
