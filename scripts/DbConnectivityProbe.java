import java.sql.DriverManager;
import java.sql.SQLException;

/** Host-side connectivity test using the same JDBC configuration as Spring Boot. */
public class DbConnectivityProbe {
    public static void main(String[] args) {
        DriverManager.setLoginTimeout(8);
        try (var connection = DriverManager.getConnection(
                System.getenv("SPRING_DATASOURCE_URL"),
                System.getenv("SPRING_DATASOURCE_USERNAME"),
                System.getenv("SPRING_DATASOURCE_PASSWORD"));
             var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT 1")) {
            if (!result.next() || result.getInt(1) != 1) {
                throw new SQLException("Unexpected connectivity probe result");
            }
            System.out.println("[PASS] Windows host JDBC authentication (same URL and credentials as Spring Boot).");
        } catch (SQLException ex) {
            System.err.println("[FAILED] Windows host JDBC connection; SQLState=" + ex.getSQLState());
            System.err.println("Check Docker port binding and database credentials. Do not delete the volume.");
            System.exit(1);
        }
    }
}
