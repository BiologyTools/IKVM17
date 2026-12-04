using System;

namespace IKVM.Runtime.Accessors.Java.Lang.Reflect
{

#if !FIRST_PASS && !IMPORTER && !EXPORTER

    internal sealed class RecordComponentAccessor : Accessor<object>
    {

        MethodAccessor<Func<object>> constructor;
        FieldAccessor<object, java.lang.Class> clazz;
        FieldAccessor<object, string> name;
        FieldAccessor<object, java.lang.Class> type;
        FieldAccessor<object, java.lang.reflect.Method> accessor;
        FieldAccessor<object, string> signature;
        FieldAccessor<object, byte[]> annotations;
        FieldAccessor<object, byte[]> typeAnnotations;

        public RecordComponentAccessor(AccessorTypeResolver resolver) : base(resolver, "java.lang.reflect.RecordComponent")
        {

        }

        public object Create(java.lang.Class declaringClass, string componentName, java.lang.Class componentType,
            java.lang.reflect.Method componentAccessor, string genericSignature, byte[] declarationAnnotations, byte[] useAnnotations)
        {
            var component = GetConstructor(ref constructor).Invoker();
            GetField(ref clazz, nameof(clazz)).SetValue(component, declaringClass);
            GetField(ref name, nameof(name)).SetValue(component, componentName);
            GetField(ref type, nameof(type)).SetValue(component, componentType);
            GetField(ref accessor, nameof(accessor)).SetValue(component, componentAccessor);
            GetField(ref signature, nameof(signature)).SetValue(component, genericSignature);
            GetField(ref annotations, nameof(annotations)).SetValue(component, declarationAnnotations);
            GetField(ref typeAnnotations, nameof(typeAnnotations)).SetValue(component, useAnnotations);
            return component;
        }

    }

#endif

}
