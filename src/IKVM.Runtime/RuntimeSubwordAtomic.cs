using System;
using System.Runtime.CompilerServices;
using System.Threading;

namespace IKVM.Runtime
{

#if !FIRST_PASS && !IMPORTER && !EXPORTER

    static class RuntimeSubwordAtomic
    {

        internal static unsafe T CompareExchange<T>(ref T location, T expected, T value) where T : unmanaged
        {
            ref var bytes = ref Unsafe.As<T, byte>(ref location);
            if (sizeof(T) == sizeof(byte))
            {
                var previous = (byte)CompareExchangeWord(ref bytes, sizeof(byte),
                    Unsafe.As<T, byte>(ref expected), Unsafe.As<T, byte>(ref value));
                return Unsafe.As<byte, T>(ref previous);
            }

            var old = (ushort)CompareExchangeWord(ref bytes, sizeof(ushort),
                Unsafe.As<T, ushort>(ref expected), Unsafe.As<T, ushort>(ref value));
            return Unsafe.As<ushort, T>(ref old);
        }

        static unsafe int CompareExchangeWord(ref byte location, int size, int expected, int value)
        {
            // The GC preserves word alignment and tracks the aligned interior reference during the update.
            var displacement = (int)((nuint)Unsafe.AsPointer(ref location) % sizeof(int));
            if (displacement + size > sizeof(int))
                throw new global::java.lang.IllegalArgumentException("The update spans two words.");

            ref var word = ref Unsafe.As<byte, int>(ref Unsafe.Subtract(ref location, displacement));
            var shift = (BitConverter.IsLittleEndian ? displacement : sizeof(int) - displacement - size) * 8;
            var mask = size == sizeof(byte) ? byte.MaxValue : ushort.MaxValue;
            var wordMask = mask << shift;
            var current = Volatile.Read(ref word);
            while (true)
            {
                var previous = (current >> shift) & mask;
                if (previous != expected)
                    return previous;

                var replacement = (current & ~wordMask) | (value << shift);
                var observed = Interlocked.CompareExchange(ref word, replacement, current);
                if (observed == current)
                    return previous;

                current = observed;
            }
        }

    }

#endif

}
