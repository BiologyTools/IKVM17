import java.lang.ref.Cleaner;
import java.lang.ref.PhantomReference;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;

public class ReferenceProcessing17Smoke {
    private static volatile Object resurrected;
    private static volatile int finalizations;

    private static final class ResurrectingTarget {
        @Override
        protected void finalize() {
            resurrected = this;
            finalizations++;
        }
    }

    public static void main(String[] args) throws Exception {
        checkExplicitReferences();
        checkWeakReferences();
        checkPhantomReference();
        checkCleaner();
        System.out.println("Java 17 reference processing OK");
    }

    private static void checkExplicitReferences() throws Exception {
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        Object target = new Object();
        WeakReference<Object> cleared = new WeakReference<>(target, queue);
        SoftReference<Object> soft = new SoftReference<>(target, queue);
        PhantomReference<Object> phantom = new PhantomReference<>(target, queue);

        collect();
        require(cleared.get() != null && cleared.refersTo(target), "strongly reachable weak target");
        require(soft.get() == target && soft.refersTo(target), "live soft target");
        require(phantom.get() == null && phantom.refersTo(target), "inaccessible live phantom target");
        require(queue.poll() == null, "live references stayed out of the queue");

        cleared.clear();
        require(cleared.refersTo(null) && !cleared.isEnqueued(), "explicit clear");
        require(soft.enqueue() && soft.refersTo(null), "manual enqueue clears the target");
        require(soft.isEnqueued() && queue.poll() == soft && !soft.isEnqueued() && !soft.enqueue(),
                "enqueue and dequeue each happen once");
        require(queue.poll() == null, "clear does not enqueue a reference");
        Reference.reachabilityFence(target);
    }

    @SuppressWarnings("unchecked")
    private static WeakReference<Object>[] weakPair(ReferenceQueue<Object> first, ReferenceQueue<Object> second) {
        Object target = new Object();
        return new WeakReference[] { new WeakReference<>(target, first), new WeakReference<>(target, second) };
    }

    private static void checkWeakReferences() throws Exception {
        ReferenceQueue<Object> first = new ReferenceQueue<>();
        ReferenceQueue<Object> second = new ReferenceQueue<>();
        WeakReference<Object>[] refs = weakPair(first, second);
        require(awaitReference(first) == refs[0], "GC enqueued the first weak reference");
        require(refs[0].refersTo(null) && refs[1].refersTo(null), "GC cleared both weak references");
        require(awaitReference(second) == refs[1], "GC enqueued the second weak reference");
    }

    private static PhantomReference<Object> makePhantom(ReferenceQueue<Object> queue) {
        return new PhantomReference<>(new ResurrectingTarget(), queue);
    }

    private static void checkPhantomReference() throws Exception {
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        PhantomReference<Object> phantom = makePhantom(queue);
        for (int attempt = 0; finalizations == 0 && attempt < 40; attempt++) {
            collect();
            Thread.sleep(25);
        }
        checkResurrectedTarget(phantom);
        collect();
        require(queue.poll() == null, "phantom target was still strongly reachable");
        resurrected = null;
        require(awaitReference(queue) == phantom && phantom.refersTo(null) && finalizations == 1,
                "GC cleared and enqueued the finalized phantom target");
    }

    private static void checkResurrectedTarget(PhantomReference<Object> phantom) {
        require(finalizations == 1, "expected one finalization, got " + finalizations);
        Object target = resurrected;
        require(target != null, "the finalizer resurrected the target");
        require(phantom.refersTo(target), "the phantom reference still refers to the resurrected target");
    }

    private static void registerUnreachable(Cleaner cleaner, AtomicInteger cleaned) {
        cleaner.register(new Object(), cleaned::incrementAndGet);
    }

    private static void checkCleaner() throws Exception {
        Cleaner cleaner = Cleaner.create();
        AtomicInteger cleaned = new AtomicInteger();
        Object target = new Object();
        Cleaner.Cleanable explicit = cleaner.register(target, cleaned::incrementAndGet);
        explicit.clean();
        explicit.clean();
        require(cleaned.get() == 1, "explicit cleaning ran once");
        registerUnreachable(cleaner, cleaned);
        for (int attempt = 0; cleaned.get() < 2 && attempt < 40; attempt++) {
            collect();
            Thread.sleep(25);
        }
        require(cleaned.get() == 2, "phantom reachability triggered cleaning");
        Reference.reachabilityFence(target);
        Reference.reachabilityFence(cleaner);
    }

    private static Reference<?> awaitReference(ReferenceQueue<Object> queue) throws InterruptedException {
        for (int attempt = 0; attempt < 40; attempt++) {
            collect();
            Reference<?> ref = queue.remove(50);
            if (ref != null)
                return ref;
        }
        throw new AssertionError("Timed out waiting for a reference");
    }

    private static void collect() {
        System.gc();
        System.runFinalization();
    }

    private static void require(boolean condition, String detail) {
        if (!condition)
            throw new AssertionError(detail);
    }
}
