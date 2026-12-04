using System;

namespace IKVM.Attributes
{

    [AttributeUsage(AttributeTargets.Class)]
    public sealed class JavaRecordAttribute : Attribute
    {

        public JavaRecordAttribute(byte[] data)
        {
            Data = data;
        }

        public byte[] Data { get; }

    }

}
