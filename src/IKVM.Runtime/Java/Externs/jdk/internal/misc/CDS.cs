namespace IKVM.Java.Externs.jdk.@internal.misc
{

    static class CDS
    {

        // IKVM initializes classes and the module graph without a HotSpot archive.
        public static bool isDumpingClassList0() => false;

        public static bool isDumpingArchive0() => false;

        public static bool isSharingEnabled0() => false;

        // Zero tells OpenJDK to select its ordinary per-process seed.
        public static long getRandomSeedForDumping() => 0;

        public static void initializeFromArchive(global::java.lang.Class type)
        {
        }

    }

}
