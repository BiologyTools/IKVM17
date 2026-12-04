using System;
using System.Collections.Generic;
using System.Threading;

namespace IKVM.Runtime
{

#if !FIRST_PASS && !IMPORTER && !EXPORTER

    static class RuntimeJavaReferences
    {

        static readonly object sync = new();
        static readonly List<Registration> active = new();
        static readonly List<object> pending = new();
        static bool notificationScheduled;
        static bool collectionObserved;

        internal static object Create(object reference, object referent, bool phantom, bool soft, bool registered)
        {
            var handle = new Handle(referent, phantom, soft);
            if (registered)
            {
                lock (sync)
                {
                    active.Add(new Registration(new WeakReference<object>(reference), handle));
                    ScheduleNotification();
                }
            }

            GC.KeepAlive(referent);
            return handle;
        }

        internal static object Get(object handle, bool refreshSoftReference) =>
            ((Handle)handle).Get(refreshSoftReference);

        internal static void Clear(object handle) => ((Handle)handle).Clear();

        internal static void WaitForPending()
        {
            lock (sync)
            {
                while (true)
                {
                    DiscoverReferences();
                    if (pending.Count != 0)
                        return;

                    Monitor.Wait(sync);
                }
            }
        }

        internal static bool HasPending()
        {
            lock (sync)
            {
                DiscoverReferences();
                return pending.Count != 0;
            }
        }

        internal static object[] TakePending()
        {
            lock (sync)
            {
                var result = pending.ToArray();
                pending.Clear();
                return result;
            }
        }

        static void ScheduleNotification()
        {
            if (!notificationScheduled)
            {
                _ = new CollectionNotification();
                notificationScheduled = true;
            }
        }

        static void DiscoverReferences()
        {
            if (!collectionObserved)
                return;

            collectionObserved = false;
            var retained = 0;
            for (var index = 0; index < active.Count; index++)
            {
                var registration = active[index];
                if (!registration.Reference.TryGetTarget(out var reference))
                    continue;

                if (registration.Handle.TryDiscover(out var discovered))
                    active[retained++] = registration;
                else if (discovered)
                    pending.Add(reference);
            }

            active.RemoveRange(retained, active.Count - retained);
            if (active.Count != 0)
                ScheduleNotification();
        }

        // The CLR finalizer only signals the Java reference-handler thread.
        sealed class CollectionNotification
        {

            ~CollectionNotification()
            {
                lock (sync)
                {
                    notificationScheduled = false;
                    collectionObserved = true;
                    Monitor.Pulse(sync);
                }
            }

        }

        readonly record struct Registration(WeakReference<object> Reference, Handle Handle);

        sealed class Handle
        {

            readonly object sync = new();
            readonly bool soft;
            WeakReference<object> target;
            object retainedTarget;

            internal Handle(object referent, bool phantom, bool soft)
            {
                this.soft = soft;
                target = new WeakReference<object>(referent, trackResurrection: phantom);
                if (soft)
                    lock (sync)
                        RetainUntilCollection(referent);
            }

            internal object Get(bool refreshSoftReference)
            {
                lock (sync)
                {
                    if (target == null || !target.TryGetTarget(out var value))
                        return null;

                    if (soft && refreshSoftReference && retainedTarget == null)
                        RetainUntilCollection(value);

                    return value;
                }
            }

            internal void Clear()
            {
                lock (sync)
                {
                    target = null;
                    retainedTarget = null;
                }
            }

            internal bool TryDiscover(out bool discovered)
            {
                lock (sync)
                {
                    discovered = false;
                    if (target == null)
                        return false;
                    if (target.TryGetTarget(out _))
                        return true;

                    target = null;
                    discovered = true;
                    return false;
                }
            }

            void RetainUntilCollection(object referent)
            {
                _ = new SoftRetention(this);
                retainedTarget = referent;
            }

            sealed class SoftRetention
            {

                readonly Handle handle;

                internal SoftRetention(Handle handle) => this.handle = handle;

                ~SoftRetention()
                {
                    lock (handle.sync)
                        handle.retainedTarget = null;
                }

            }

        }

    }

#endif

}
