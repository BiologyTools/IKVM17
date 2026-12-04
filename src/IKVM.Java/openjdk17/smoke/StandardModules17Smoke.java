import java.io.StringReader;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Types;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import javax.transaction.xa.XAException;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;

public final class StandardModules17Smoke {
    private static Module checkModule(Class<?> type, String name, ClassLoader loader) throws Exception {
        Module boot = ModuleLayer.boot().findModule(name).orElseThrow();
        if (type.getModule() != boot || boot.getClassLoader() != loader || type.getClassLoader() != loader) {
            throw new AssertionError("Unexpected module or defining loader for " + type.getName());
        }
        if (Class.forName(boot, type.getName()) != type || Class.forName(type.getName(), false, loader) != type) {
            throw new AssertionError("Module lookup returned a different class for " + type.getName());
        }
        return boot;
    }

    private static void checkBootstrapCannotLoad(String name) throws Exception {
        try {
            Class.forName(name, false, null);
            throw new AssertionError("Bootstrap loader loaded " + name);
        } catch (ClassNotFoundException expected) {
            // These types are defined by the platform loader.
        }
    }

    public static void main(String[] args) throws Exception {
        ClassLoader platform = ClassLoader.getPlatformClassLoader();
        Module logging = checkModule(Logger.class, "java.logging", null);
        Module xml = checkModule(DocumentBuilderFactory.class, "java.xml", null);
        Module sql = checkModule(Types.class, "java.sql", platform);
        Module xa = checkModule(XAException.class, "java.transaction.xa", platform);
        if (!sql.canRead(logging) || !sql.canRead(xml) || !sql.canRead(xa)) {
            throw new AssertionError("JDBC module dependencies are unreadable");
        }
        checkBootstrapCannotLoad(Types.class.getName());
        checkBootstrapCannotLoad(Types[].class.getName());

        AtomicReference<String> message = new AtomicReference<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                message.set(record.getMessage());
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        });
        logger.info("IKVM logging");
        if (!"IKVM logging".equals(message.get())) {
            throw new AssertionError("Logging handler did not run");
        }

        var source = new InputSource(new StringReader("<entry level='17'>IKVM</entry>"));
        var entry = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(source).getDocumentElement();
        if (!"17".equals(entry.getAttribute("level")) || !"IKVM".equals(entry.getTextContent())) {
            throw new AssertionError("Unexpected XML content");
        }

        try {
            DriverManager.getConnection("jdbc:ikvm-smoke:missing");
            throw new AssertionError("Unexpected JDBC driver");
        } catch (SQLException expected) {
            if (!"08001".equals(expected.getSQLState())) {
                throw expected;
            }
        }

        System.out.println("Java 17 standard modules OK");
    }
}
