using System;
using System.Runtime.InteropServices;

using IKVM.Runtime;

using LegacyUnsafe = IKVM.Java.Externs.sun.misc.Unsafe;
using ManagedUnsafe = System.Runtime.CompilerServices.Unsafe;

namespace IKVM.Java.Externs.jdk.@internal.misc
{

    /// <summary>
    /// Bridges OpenJDK Unsafe operations to IKVM's object and machine layout.
    /// </summary>
    static class Unsafe
    {

        public static void registerNatives() => LegacyUnsafe.registerNatives();

        public static long objectFieldOffset0(object self, global::java.lang.reflect.Field field) =>
            LegacyUnsafe.objectFieldOffset(self, field);

        public static long staticFieldOffset0(object self, global::java.lang.reflect.Field field) =>
            LegacyUnsafe.staticFieldOffset(self, field);

        public static object staticFieldBase0(object self, global::java.lang.reflect.Field field) =>
            LegacyUnsafe.staticFieldBase(self, field);

        public static long objectFieldOffset1(object self, global::java.lang.Class declaringClass, string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            foreach (var field in RuntimeJavaType.FromClass(declaringClass).GetFields())
                if (field.Name == name)
                    return (long)field.Cookie;

            throw new global::java.lang.InternalError();
#endif
        }

        public static int arrayBaseOffset0(object self, global::java.lang.Class arrayClass) =>
            LegacyUnsafe.arrayBaseOffset(self, arrayClass);

        public static int arrayIndexScale0(object self, global::java.lang.Class arrayClass) =>
            LegacyUnsafe.arrayIndexScale(self, arrayClass);

        public static int addressSize0(object self) => LegacyUnsafe.addressSize(self);

        public static int pageSize(object self) => LegacyUnsafe.pageSize(self);

        public static long allocateMemory0(object self, long bytes) => LegacyUnsafe.allocateMemory(self, bytes);

        public static long reallocateMemory0(object self, long address, long bytes) =>
            LegacyUnsafe.reallocateMemory(self, address, bytes);

        public static void freeMemory0(object self, long address) => LegacyUnsafe.freeMemory(self, address);

        public static void copyMemory0(object self, object source, long sourceOffset, object destination, long destinationOffset, long bytes) =>
            LegacyUnsafe.copyMemory(self, source, sourceOffset, destination, destinationOffset, bytes);

        public static void copySwapMemory0(object self, object source, long sourceOffset,
            object destination, long destinationOffset, long bytes, long elementSize)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            LibJvm.CopySwapMemory((Array)source, sourceOffset, (Array)destination, destinationOffset, bytes, elementSize);
#endif
        }

        public static void setMemory0(object self, object target, long offset, long bytes, byte value) =>
            LegacyUnsafe.setMemory(self, target, offset, bytes, value);

        public static void ensureClassInitialized0(object self, global::java.lang.Class type) =>
            LegacyUnsafe.ensureClassInitialized(self, type);

        public static bool shouldBeInitialized0(object self, global::java.lang.Class type) =>
            LegacyUnsafe.shouldBeInitialized(self, type);

        public static global::java.lang.Class defineClass0(object self, string name, byte[] bytes, int offset,
            int length, global::java.lang.ClassLoader loader, global::java.security.ProtectionDomain protectionDomain) =>
            IKVM.Java.Externs.java.lang.ClassLoader.defineClass1(loader, name?.Replace('/', '.'), bytes, offset, length, protectionDomain, null);

        public static global::java.lang.Class defineAnonymousClass0(object self, global::java.lang.Class host, byte[] bytes, object[] patches) =>
            LegacyUnsafe.defineAnonymousClass(self, host, bytes, patches);

        public static object allocateInstance(object self, global::java.lang.Class type) =>
            LegacyUnsafe.allocateInstance(self, type);

        public static bool isBigEndian0(object self) => !BitConverter.IsLittleEndian;

        public static bool unalignedAccess0(object self) =>
            RuntimeInformation.ProcessArchitecture is Architecture.X86 or Architecture.X64;

        public static void loadFence(object self) => LegacyUnsafe.loadFence(self);

        public static void storeFence(object self) => LegacyUnsafe.storeFence(self);

        public static void fullFence(object self) => LegacyUnsafe.fullFence(self);

        public static void park(object self, bool isAbsolute, long time) => LegacyUnsafe.park(self, isAbsolute, time);

        public static void unpark(object self, object thread)
        {
            if (thread != null)
                LegacyUnsafe.unpark(self, thread);
        }

        public static bool compareAndSetInt(object self, object target, long offset, int expected, int value) =>
            LegacyUnsafe.compareAndSwapInt(self, target, offset, expected, value);

        public static bool compareAndSetLong(object self, object target, long offset, long expected, long value) =>
            LegacyUnsafe.compareAndSwapLong(self, target, offset, expected, value);

        public static bool compareAndSetObject(object self, object target, long offset, object expected, object value) =>
            LegacyUnsafe.compareAndSwapObject(self, target, offset, expected, value);

        public static bool compareAndSetReference(object self, object target, long offset, object expected, object value) =>
            compareAndSetObject(self, target, offset, expected, value);

        public static bool compareAndExchangeBoolean(object self, object target, long offset, bool expected, bool value) =>
            CompareExchangeSubword(target, offset, expected, value);

        public static byte compareAndExchangeByte(object self, object target, long offset, byte expected, byte value) =>
            CompareExchangeSubword(target, offset, expected, value);

        public static short compareAndExchangeShort(object self, object target, long offset, short expected, short value) =>
            CompareExchangeSubword(target, offset, expected, value);

        static unsafe T CompareExchangeSubword<T>(object target, long offset, T expected, T value) where T : unmanaged
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            if (target == null)
                return RuntimeSubwordAtomic.CompareExchange(ref ManagedUnsafe.AsRef<T>((void*)(nint)offset), expected, value);

            if (target is Array array)
            {
                if (array is T[] elements && offset % sizeof(T) == 0)
                    return RuntimeSubwordAtomic.CompareExchange(ref elements[offset / sizeof(T)], expected, value);

                var pin = GCHandle.Alloc(array, GCHandleType.Pinned);
                try
                {
                    var address = (byte*)pin.AddrOfPinnedObject() + offset;
                    return RuntimeSubwordAtomic.CompareExchange(ref ManagedUnsafe.AsRef<T>(address), expected, value);
                }
                finally
                {
                    pin.Free();
                }
            }

            var field = RuntimeJavaField.FromCookie((nint)offset);
            var storageType = field.FieldTypeWrapper.TypeAsSignatureType;
            if (typeof(T) == storageType)
                return field.UnsafeCompareExchangeSubword(target, expected, value);

            // OpenJDK implements the char operations in terms of short operations.
            if (typeof(T) == typeof(short) && storageType == typeof(char))
            {
                var previous = field.UnsafeCompareExchangeSubword(target,
                    ManagedUnsafe.As<T, char>(ref expected), ManagedUnsafe.As<T, char>(ref value));
                return ManagedUnsafe.As<char, T>(ref previous);
            }

            throw new global::java.lang.IllegalArgumentException("Invalid field type for the atomic operation.");
#endif
        }

        public static int getIntVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getIntVolatile(self, target, offset);

        public static void putIntVolatile(object self, object target, long offset, int value) =>
            LegacyUnsafe.putIntVolatile(self, target, offset, value);

        public static long getLongVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getLongVolatile(self, target, offset);

        public static void putLongVolatile(object self, object target, long offset, long value) =>
            LegacyUnsafe.putLongVolatile(self, target, offset, value);

        public static bool getBooleanVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getBooleanVolatile(self, target, offset);

        public static void putBooleanVolatile(object self, object target, long offset, bool value) =>
            LegacyUnsafe.putBooleanVolatile(self, target, offset, value);

        public static byte getByteVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getByteVolatile(self, target, offset);

        public static void putByteVolatile(object self, object target, long offset, byte value) =>
            LegacyUnsafe.putByteVolatile(self, target, offset, value);

        public static short getShortVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getShortVolatile(self, target, offset);

        public static void putShortVolatile(object self, object target, long offset, short value) =>
            LegacyUnsafe.putShortVolatile(self, target, offset, value);

        public static char getCharVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getCharVolatile(self, target, offset);

        public static void putCharVolatile(object self, object target, long offset, char value) =>
            LegacyUnsafe.putCharVolatile(self, target, offset, value);

        public static float getFloatVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getFloatVolatile(self, target, offset);

        public static void putFloatVolatile(object self, object target, long offset, float value) =>
            LegacyUnsafe.putFloatVolatile(self, target, offset, value);

        public static double getDoubleVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getDoubleVolatile(self, target, offset);

        public static void putDoubleVolatile(object self, object target, long offset, double value) =>
            LegacyUnsafe.putDoubleVolatile(self, target, offset, value);

        public static byte getByte(object self, object target, long offset) => LegacyUnsafe.getByte(self, target, offset);

        public static void putByte(object self, object target, long offset, byte value) =>
            LegacyUnsafe.putByte(self, target, offset, value);

        public static bool getBoolean(object self, object target, long offset) => LegacyUnsafe.getBoolean(self, target, offset);

        public static void putBoolean(object self, object target, long offset, bool value) =>
            LegacyUnsafe.putBoolean(self, target, offset, value);

        public static short getShort(object self, object target, long offset) => LegacyUnsafe.getShort(self, target, offset);

        public static void putShort(object self, object target, long offset, short value) =>
            LegacyUnsafe.putShort(self, target, offset, value);

        public static char getChar(object self, object target, long offset) => LegacyUnsafe.getChar(self, target, offset);

        public static int getInt(object self, object target, long offset) => LegacyUnsafe.getInt(self, target, offset);

        public static void putInt(object self, object target, long offset, int value) =>
            LegacyUnsafe.putInt(self, target, offset, value);

        public static long getLong(object self, object target, long offset) => LegacyUnsafe.getLong(self, target, offset);
        public static float getFloat(object self, object target, long offset) => LegacyUnsafe.getFloat(self, target, offset);

        public static void putFloat(object self, object target, long offset, float value) =>
            LegacyUnsafe.putFloat(self, target, offset, value);

        public static double getDouble(object self, object target, long offset) => LegacyUnsafe.getDouble(self, target, offset);

        public static void putDouble(object self, object target, long offset, double value) =>
            LegacyUnsafe.putDouble(self, target, offset, value);

        public static void putLong(object self, object target, long offset, long value) =>
            LegacyUnsafe.putLong(self, target, offset, value);

        public static void putChar(object self, object target, long offset, char value) =>
            LegacyUnsafe.putChar(self, target, offset, value);

        public static object getObject(object self, object target, long offset) =>
            LegacyUnsafe.getObject(self, target, offset);

        public static void putObject(object self, object target, long offset, object value) =>
            LegacyUnsafe.putObject(self, target, offset, value);

        public static object getObjectVolatile(object self, object target, long offset) =>
            LegacyUnsafe.getObjectVolatile(self, target, offset);

        public static void putObjectVolatile(object self, object target, long offset, object value) =>
            LegacyUnsafe.putObjectVolatile(self, target, offset, value);

        public static object getReference(object self, object target, long offset) => getObject(self, target, offset);

        public static void putReference(object self, object target, long offset, object value) =>
            putObject(self, target, offset, value);

        public static object getReferenceVolatile(object self, object target, long offset) =>
            getObjectVolatile(self, target, offset);

        public static void putReferenceVolatile(object self, object target, long offset, object value) =>
            putObjectVolatile(self, target, offset, value);

    }

}
