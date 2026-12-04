using System;

using IKVM.Runtime;

namespace IKVM.Java.Externs.java.util.zip
{

    static class ZipFile
    {

        public static bool isVirtualArchive(string path)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return JVM.Vfs.IsPath(path);
#endif
        }

    }

}
