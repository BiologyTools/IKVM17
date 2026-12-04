/*
  Copyright (C) 2007-2015 Jeroen Frijters
  Copyright (C) 2009 Volker Berlin (i-net software)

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

using IKVM.Runtime;

namespace IKVM.Java.Externs.java.lang.@ref
{

    static class Reference
    {

        public static bool noclassgc()
        {
            return true;
        }

        public static object createReferenceHandle(object reference, object referent, bool phantom, bool soft, bool registered)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return RuntimeJavaReferences.Create(reference, referent, phantom, soft, registered);
#endif
        }

        public static object getReferenceTarget(object handle, bool refreshSoftReference)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return RuntimeJavaReferences.Get(handle, refreshSoftReference);
#endif
        }

        public static void clearReferenceTarget(object handle)
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            RuntimeJavaReferences.Clear(handle);
#endif
        }

        public static void waitForReferencePendingList()
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            RuntimeJavaReferences.WaitForPending();
#endif
        }

        public static bool hasReferencePendingList()
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return RuntimeJavaReferences.HasPending();
#endif
        }

        public static object[] getAndClearReferencePendingList()
        {
#if FIRST_PASS
            throw new NotImplementedException();
#else
            return RuntimeJavaReferences.TakePending();
#endif
        }

        public static void reachabilityFence(object reference) => GC.KeepAlive(reference);

        public static void waitForManagedFinalizers() => GC.WaitForPendingFinalizers();

    }

}
