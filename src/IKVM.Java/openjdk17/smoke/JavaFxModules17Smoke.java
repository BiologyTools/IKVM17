public class JavaFxModules17Smoke {
    public static void main(String[] args) throws Exception {
        check("jdk.xml.dom", "org.w3c.dom.html.HTMLDocument");
        check("jdk.jsobject", "netscape.javascript.JSObject");
        check("jdk.unsupported.desktop", "jdk.swing.interop.SwingInterOpUtils");
        System.out.println("JavaFX interoperability modules OK");
    }

    private static void check(String moduleName, String className) throws Exception {
        var module = ModuleLayer.boot().findModule(moduleName).orElseThrow();
        if (Class.forName(module, className) == null)
            throw new AssertionError(className + " is missing from " + moduleName);
    }
}
