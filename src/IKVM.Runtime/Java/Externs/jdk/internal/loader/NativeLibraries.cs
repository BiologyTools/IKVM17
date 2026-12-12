using System;

using IKVM.Runtime;
using IKVM.Runtime.JNI;

namespace IKVM.Java.Externs.jdk.@internal.loader
{

    static class NativeLibraries
    {

        public static string findBuiltinLib(string name) => IKVM.Java.Externs.java.lang.ClassLoader.findBuiltinLib(name);

        public static long load0(string name, global::java.lang.Class fromClass, bool isJni, bool throwExceptionIfFail)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            if (isJni)
            {
                var caller = fromClass is null ? JVM.Context.JavaBase.TypeOfJavaLangObject : RuntimeJavaType.FromClass(fromClass);
                return JNINativeLoader.LoadLibrary(name, caller, throwExceptionIfFail);
            }

            try
            {
                return (long)LibJvm.Instance.JVM_LoadLibrary(name);
            }
            catch (global::java.lang.UnsatisfiedLinkError) when (!throwExceptionIfFail)
            {
                return 0;
            }
#endif
        }

        public static void unload(string name, bool isBuiltin, bool isJni, long handle)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            if (isBuiltin || handle == 0)
                return;

            if (isJni)
                JNINativeLoader.UnloadLibrary(handle);
            else
                LibJvm.Instance.JVM_UnloadLibrary((nint)handle);
#endif
        }

        public static long findEntry0(long handle, string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            lock (JNINativeLoader.SyncRoot)
                return handle == 0 ? 0 : (long)LibJvm.Instance.JVM_FindLibraryEntry((nint)handle, name);
#endif
        }

    }

}
