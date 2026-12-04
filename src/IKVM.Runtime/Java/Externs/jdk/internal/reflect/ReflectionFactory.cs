using System;

using LegacyReflectionFactory = IKVM.Java.Externs.sun.reflect.ReflectionFactory;

namespace IKVM.Java.Externs.jdk.@internal.reflect
{

    static class ReflectionFactory
    {

        public static object newSerializationConstructorAccessor(global::java.lang.Class type, global::java.lang.reflect.Constructor constructor)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return LegacyReflectionFactory.CreateSerializationConstructorInvoker(type, constructor);
#endif
        }

        public static object invokeSerializationConstructor(object accessor, object[] arguments) =>
            ((Func<object[], object>)accessor)(arguments);

    }

}
