import java.sql.DriverManager;

// Run in a fresh JVM with only the packaged plugin on its classpath.
class CheckPackagedSqlite {
    public static void main(String[] args) throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            if (!connection.isValid(1)) {
                throw new IllegalStateException("Packaged SQLite driver could not open a database");
            }
        }
    }
}
