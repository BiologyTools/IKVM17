using System.Collections.Generic;
using System.Globalization;
using System.Threading;

namespace IKVM.Runtime
{

    /// <summary>
    /// Holds the JVM identity and class data for a class defined by a Lookup.
    /// </summary>
    sealed class RuntimeHiddenClass
    {

        static long nextId;
        readonly Dictionary<int, RuntimeArrayJavaType> arrays = new();

        internal RuntimeHiddenClass(string binaryName, RuntimeJavaType lookupClass, RuntimeJavaType nestHost, object classData)
        {
            Name = binaryName + "/0x" + Interlocked.Increment(ref nextId).ToString("x16", CultureInfo.InvariantCulture);
            LookupClass = lookupClass;
            NestHost = nestHost;
            ClassData = classData;
        }

        internal string Name { get; }

        internal RuntimeJavaType LookupClass { get; }

        internal RuntimeJavaType NestHost { get; }

        internal object ClassData { get; }

        internal RuntimeArrayJavaType GetArrayType(RuntimeJavaType element, int rank)
        {
            lock (arrays)
            {
                if (!arrays.TryGetValue(rank, out var array))
                    arrays.Add(rank, array = new RuntimeArrayJavaType(element.Context, element, new string('[', rank) + "L" + Name + ";"));

                return array;
            }
        }

    }

}
