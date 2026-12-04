using System;

using IKVM.Runtime;

namespace IKVM.Java.Externs.jdk.@internal.module
{

    static class ModuleBootstrap
    {

        public static void registerSystemModuleLoader(global::java.lang.ClassLoader loader, string[] packages)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            var factory = JVM.Context.ClassLoaderFactory;
            ((BootstrapClassLoader)factory.GetBootstrapClassLoader()).RegisterSystemModuleLoader(factory.GetClassLoaderWrapper(loader), packages);
#endif
        }

    }

}
