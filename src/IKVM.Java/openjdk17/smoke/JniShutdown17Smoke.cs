using System;
using System.IO;

internal static class JniShutdown17Smoke
{
    private static void Main(string[] args)
    {
        java.lang.System.load(args[0]);
        string name = Path.GetFileName(args[0]);
        if (!IKVM.Runtime.JVM.TryUnloadNativeLibraryForShutdown(name))
            throw new Exception("JNI library was not registered");
        if (!File.Exists(args[1]))
            throw new Exception("JNI_OnUnload was not called");
        if (IKVM.Runtime.JVM.TryUnloadNativeLibraryForShutdown(name))
            throw new Exception("JNI library was unloaded twice");
        try
        {
            IKVM.Runtime.JVM.TryUnloadNativeLibraryForShutdown(args[0]);
            throw new Exception("A path was accepted instead of a file name");
        }
        catch (ArgumentException) { }
        Console.WriteLine("Shutdown JNI unload API OK");
    }
}
