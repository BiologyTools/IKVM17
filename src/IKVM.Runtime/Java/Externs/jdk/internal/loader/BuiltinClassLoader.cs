using System;

using IKVM.Runtime;

namespace IKVM.Java.Externs.jdk.@internal.loader
{

    static class BuiltinClassLoader
    {

        public static global::java.lang.Class findCompiledModuleClass(global::java.lang.ClassLoader loader, string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            var factory = JVM.Context.ClassLoaderFactory;
            var bootstrap = (BootstrapClassLoader)factory.GetBootstrapClassLoader();
            var definingLoader = bootstrap.FindSystemModuleLoader(name);
            if (definingLoader == null || definingLoader.GetJavaClassLoader() != loader)
                return null;

            var type = bootstrap.TryLoadClassByName(name);
            return type != null && type.ClassLoader == definingLoader ? definingLoader.RegisterInitiatingLoader(type).ClassObject : null;
#endif
        }

    }

}
