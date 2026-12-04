import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class Jdbc17Smoke {
    private static void insert(PreparedStatement insert, int id, String label) throws SQLException {
        insert.setInt(1, id);
        insert.setString(2, label);
        if (insert.executeUpdate() != 1) {
            throw new AssertionError("Expected one inserted row");
        }
    }

    private static void checkRows(Connection connection) throws SQLException {
        try (var query = connection.createStatement();
             ResultSet rows = query.executeQuery("SELECT id, label FROM entries ORDER BY id")) {
            if (!rows.next() || rows.getInt("id") != 17 || !"IKVM λ".equals(rows.getString("label")) || rows.next()) {
                throw new AssertionError("Expected only the committed row");
            }
        }
    }

    public static void main(String[] args) throws Exception {
        String url = args.length == 0 ? "jdbc:h2:mem:ikvm17" : "jdbc:h2:file:" + args[0];
        var loader = Thread.currentThread().getContextClassLoader();
        if (loader.getResource("META-INF/services/java.sql.Driver") == null) {
            throw new AssertionError("JDBC service descriptor was not visible to the application loader");
        }
        if (!"org.h2.Driver".equals(DriverManager.getDriver(url).getClass().getName())) {
            throw new AssertionError("H2 driver was not discovered through JDBC");
        }
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE entries (id INTEGER PRIMARY KEY, label VARCHAR(40))");
            }
            connection.setAutoCommit(false);
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO entries VALUES (?, ?)")) {
                insert(insert, 17, "IKVM λ");
                connection.commit();
                insert(insert, 18, "rolled back");
                connection.rollback();
            }
            try (Connection reader = DriverManager.getConnection(url, "sa", "")) {
                checkRows(reader);
            }
        }
        if (args.length != 0) {
            try (Connection reopened = DriverManager.getConnection(url, "sa", "")) {
                checkRows(reopened);
            }
        }
        System.out.println("Java 17 H2 JDBC transactions OK");
    }
}
