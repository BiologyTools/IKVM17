using System;

using IKVM.Runtime;

namespace IKVM.Attributes
{

    [AttributeUsage(AttributeTargets.Class | AttributeTargets.Interface)]
    public sealed class JavaNestAttribute : Attribute
    {

        public JavaNestAttribute(string host, string[] members)
        {
            Host = UnicodeUtil.UnescapeInvalidSurrogates(host);
            Members = UnicodeUtil.UnescapeInvalidSurrogates(members);
        }

        public string Host { get; }

        public string[] Members { get; }

    }

}
