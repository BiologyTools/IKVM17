using System;

using IKVM.Runtime;

namespace IKVM.Attributes
{

    [AttributeUsage(AttributeTargets.Class | AttributeTargets.Interface)]
    public sealed class JavaPermittedSubclassesAttribute : Attribute
    {

        public JavaPermittedSubclassesAttribute(string[] names)
        {
            Names = UnicodeUtil.UnescapeInvalidSurrogates(names);
        }

        public string[] Names { get; }

    }

}
