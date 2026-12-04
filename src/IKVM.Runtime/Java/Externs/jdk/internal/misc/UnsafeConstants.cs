namespace IKVM.Java.Externs.jdk.@internal.misc
{

    static class UnsafeConstants
    {

        public static int addressSize() => Unsafe.addressSize0(null);

        public static int pageSize() => Unsafe.pageSize(null);

        public static bool isBigEndian() => Unsafe.isBigEndian0(null);

        public static bool unalignedAccess() => Unsafe.unalignedAccess0(null);

    }

}
