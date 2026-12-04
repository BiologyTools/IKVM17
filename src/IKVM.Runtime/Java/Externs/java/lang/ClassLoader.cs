/*
  Copyright (C) 2007-2014 Jeroen Frijters

  This software is provided 'as-is', without any express or implied
  warranty.  In no event will the authors be held liable for any damages
  arising from the use of this software.

  Permission is granted to anyone to use this software for any purpose,
  including commercial applications, and to alter it and redistribute it
  freely, subject to the following restrictions:

  1. The origin of this software must not be misrepresented; you must not
     claim that you wrote the original software. If you use this software
     in a product, an acknowledgment in the product documentation would be
     appreciated but is not required.
  2. Altered source versions must be plainly marked as such, and must not be
     misrepresented as being the original software.
  3. This notice may not be removed or altered from any source distribution.

  Jeroen Frijters
  jeroen@frijters.net
  
*/
using System;
using System.Buffers;
using System.Linq;
using System.Runtime.InteropServices;

using IKVM.ByteCode;
using IKVM.ByteCode.Encoding;
using IKVM.Runtime;

using sun.nio.ch;

namespace IKVM.Java.Externs.java.lang
{

    static partial class ClassLoader
    {

        /// <summary>
        /// Implements the native method 'registerNatives'.
        /// </summary>
        public static void registerNatives()
        {

        }

        /// <summary>
        /// Implements the native method 'defineClass0'.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="name"></param>
        /// <param name="b"></param>
        /// <param name="off"></param>
        /// <param name="len"></param>
        /// <param name="pd"></param>
        /// <returns></returns>
        public static global::java.lang.Class defineClass0(global::java.lang.ClassLoader self, string name, byte[] b, int off, int len, global::java.security.ProtectionDomain pd)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            var buf = new byte[len];
            Array.Copy(b, off, buf, 0, len);
            return DefineClass(self, name, ReadClass(buf), pd, null);
#endif
        }

        public static global::java.lang.Class defineClass0(global::java.lang.ClassLoader loader, global::java.lang.Class lookup, string name,
            byte[] bytes, int offset, int length, global::java.security.ProtectionDomain protectionDomain, bool initialize, int flags, object classData)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            const int nestmate = 1;
            const int hidden = 2;
            const int strong = 4;
            const int accessVmAnnotations = 8;

            if (lookup == null || bytes == null)
                throw new global::java.lang.NullPointerException();

            var lookupType = RuntimeJavaType.FromClass(lookup);
            var definingLoader = lookupType.ClassLoader;
            if (lookupType.IsArray || lookupType.IsPrimitive || definingLoader.GetJavaClassLoader() != loader)
                throw new global::java.lang.IllegalArgumentException("Invalid lookup class for class definition.");

            var isHidden = (flags & hidden) != 0;
            if ((flags & ~(nestmate | hidden | strong | accessVmAnnotations)) != 0 || (!isHidden && flags != strong))
                throw new global::java.lang.IllegalArgumentException("Invalid Lookup class definition flags.");

            var buffer = new byte[length];
            Array.Copy(bytes, offset, buffer, 0, length);
            try
            {
                var binaryName = name?.Replace('/', '.');
                var file = new IKVM.Runtime.ClassFile(JVM.Context, definingLoader.Diagnostics, ReadClass(buffer), binaryName, definingLoader.ClassFileParseOptions, null);
                if (!isHidden && binaryName != null && !string.Equals(binaryName, file.Name, StringComparison.Ordinal))
                    throw new global::java.lang.NoClassDefFoundError(binaryName + " (wrong name: " + file.Name + ")");
                if (file.IKVMAssemblyAttribute != null)
                    throw new global::java.lang.ClassFormatError("Lookup class definition requires class bytecode: " + file.Name);

                // OpenJDK supplies a separate name for hidden classes made from internal bytecode templates.
                var definitionName = binaryName ?? file.Name;
                var packageSeparator = definitionName.LastIndexOf('.');
                var lookupName = lookupType.Name;
                if (packageSeparator != lookupName.LastIndexOf('.') || string.CompareOrdinal(definitionName, 0, lookupName, 0, packageSeparator + 1) != 0)
                    throw new global::java.lang.IllegalArgumentException(definitionName + " is in a different package than the lookup class.");

                RuntimeJavaType type;
                if (isHidden)
                {
                    if (file.SuperClass?.Name == file.Name || file.Interfaces.Any(entry => entry.Name == file.Name))
                        throw new global::java.lang.ClassCircularityError(file.Name);

                    var nestHost = (flags & nestmate) != 0 ? lookupType.GetNestHost() : null;
                    var definition = new RuntimeHiddenClass(definitionName, lookupType, nestHost, classData);
                    type = DynamicClassLoader.DefineHiddenClass(file, definingLoader, protectionDomain, definition);
                }
                else
                {
                    type = definingLoader.DefineClass(file, protectionDomain);
                }

                type.Finish();
                if (type.HasVerifyError)
                    throw new global::java.lang.VerifyError(file.Name);
                if (type.HasClassFormatError)
                    throw new global::java.lang.ClassFormatError(file.Name);

                if (isHidden && (flags & strong) != 0)
                    definingLoader.RetainHiddenClass(type);
                if (initialize)
                    type.RunClassInit();

                return type.ClassObject;
            }
            catch (RetargetableJavaException exception)
            {
                throw exception.ToJava();
            }
#endif
        }

        /// <summary>
        /// Implements the native method 'defineClass1'.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="name"></param>
        /// <param name="b"></param>
        /// <param name="off"></param>
        /// <param name="len"></param>
        /// <param name="pd"></param>
        /// <param name="source"></param>
        /// <returns></returns>
        /// <exception cref="global::java.lang.NoClassDefFoundError"></exception>
        public static global::java.lang.Class defineClass1(global::java.lang.ClassLoader self, string name, byte[] b, int off, int len, global::java.security.ProtectionDomain pd, string source)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            var buf = new byte[len];
            Array.Copy(b, off, buf, 0, len);
            return DefineClass(self, name, ReadClass(buf), pd, source);
#endif
        }

        /// <summary>
        /// Implements the native method 'defineClass2'.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="name"></param>
        /// <param name="bb"></param>
        /// <param name="off"></param>
        /// <param name="len"></param>
        /// <param name="pd"></param>
        /// <param name="source"></param>
        /// <returns></returns>
        public static unsafe global::java.lang.Class defineClass2(global::java.lang.ClassLoader self, string name, global::java.nio.ByteBuffer bb, int off, int len, global::java.security.ProtectionDomain pd, string source)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            var buf = new byte[bb.remaining()];
            bb.get(buf);
            return DefineClass(self, name, ReadClass(buf), pd, source);
#endif
        }

#if FIRST_PASS == false

        /// <summary>
        /// Attempts to read the class, handling exceptions.
        /// </summary>
        /// <param name="buffer"></param>
        /// <returns></returns>
        static IKVM.ByteCode.Decoding.ClassFile ReadClass(byte[] buffer)
        {
            try
            {
                return IKVM.ByteCode.Decoding.ClassFile.Read(buffer);
            }
            catch (InvalidClassMagicException)
            {
                throw new global::java.lang.ClassFormatError("Incompatible magic value");
            }
            catch (ByteCodeException e)
            {
                throw new global::java.lang.ClassFormatError(e.Message);
            }
        }

        /// <summary>
        /// Defines a new class with the specified information.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="name"></param>
        /// <param name="clazz"></param>
        /// <param name="pd"></param>
        /// <param name="source"></param>
        /// <returns></returns>
        static global::java.lang.Class DefineClass(global::java.lang.ClassLoader self, string name, IKVM.ByteCode.Decoding.ClassFile clazz, global::java.security.ProtectionDomain pd, string source)
        {
            try
            {
                var runtimeClassLoader = JVM.Context.ClassLoaderFactory.GetClassLoaderWrapper(self);
                var classFile = new IKVM.Runtime.ClassFile(JVM.Context, JVM.Context.Diagnostics, clazz, name, runtimeClassLoader.ClassFileParseOptions, null);
                if (name != null && classFile.Name != name)
                    throw new global::java.lang.NoClassDefFoundError(name + " (wrong name: " + classFile.Name + ")");

                var type = runtimeClassLoader.DefineClass(classFile, pd);
                if (type == null)
                    throw new InternalException();

                return type.ClassObject;
            }
            catch (RetargetableJavaException x)
            {
                throw x.ToJava();
            }
        }

#endif

        /// <summary>
        /// Implements the native method 'resolveClass0'.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="clazz"></param>
        public static void resolveClass0(global::java.lang.ClassLoader self, global::java.lang.Class clazz)
        {

        }

        public static global::java.lang.Class findBootstrapClass(string name) => findBootstrapClass(null, name);

        /// <summary>
        /// Implements the instance native method 'findBootstrapClass' used by OpenJDK 11.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="name"></param>
        /// <returns></returns>
        public static global::java.lang.Class findBootstrapClass(global::java.lang.ClassLoader self, string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            try
            {
                var bootstrap = (BootstrapClassLoader)JVM.Context.ClassLoaderFactory.GetBootstrapClassLoader();
                return bootstrap.FindSystemModuleLoader(name) == null ? bootstrap.TryLoadClassByName(name)?.ClassObject : null;
            }
            catch (RetargetableJavaException x)
            {
                throw x.ToJava();
            }
#endif
        }

        /// <summary>
        /// Implements the native method 'findLoadedClass0'.
        /// </summary>
        /// <param name="self"></param>
        /// <param name="name"></param>
        /// <returns></returns>
        public static global::java.lang.Class findLoadedClass0(global::java.lang.ClassLoader self, string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return name != null ? (JVM.Context.ClassLoaderFactory.GetClassLoaderWrapper(self).FindLoadedClass(name)?.ClassObject) : null;
#endif
        }

        /// <summary>
        /// Implements the native method 'getBootstrapResource'.
        /// </summary>
        /// <param name="name"></param>
        /// <returns></returns>
        public static global::java.net.URL getBootstrapResource(string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return JVM.Context.ClassLoaderFactory.GetBootstrapClassLoader().GetResources(name).FirstOrDefault();
#endif
        }

        /// <summary>
        /// Implements the native method 'getBootstrapResources'.
        /// </summary>
        /// <param name="name"></param>
        /// <returns></returns>
        public static global::java.util.Enumeration getBootstrapResources(string name)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return new global::ikvm.runtime.EnumerationWrapper(JVM.Context.ClassLoaderFactory.GetBootstrapClassLoader().GetResources(name));
#endif
        }

        /// <summary>
        /// Implements the native method 'retrieveDirectives'.
        /// </summary>
        /// <returns></returns>
        public static object retrieveDirectives()
        {
            return IKVM.Runtime.Assertions.RetrieveDirectives();
        }

    }

}
