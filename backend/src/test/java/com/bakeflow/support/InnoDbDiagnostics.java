package com.bakeflow.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestWatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Test utility: when a test fails, logs InnoDB's latest detected deadlock ({@code SHOW ENGINE INNODB STATUS}). The
 * application user lacks the PROCESS privilege, so it connects as root (Testcontainers gives root the same password).
 * Prints nothing for passing tests.
 */
public class InnoDbDiagnostics implements TestWatcher {

    private static final Logger log = LoggerFactory.getLogger(InnoDbDiagnostics.class);

    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        try {
            MySQLContainer mysql =
                    SpringExtension.getApplicationContext(context).getBean(MySQLContainer.class);
            log.error("{} failed; InnoDB latest deadlock:\n{}", context.getDisplayName(), latestDeadlock(mysql));
        } catch (RuntimeException e) {
            log.error("InnoDB diagnostics unavailable: {}", e.getMessage());
        }
    }

    /** The "LATEST DETECTED DEADLOCK" section, or a note that there is none. */
    public static String latestDeadlock(MySQLContainer mysql) {
        String status = innodbStatus(mysql);
        int start = status.indexOf("LATEST DETECTED DEADLOCK");
        if (start < 0) {
            return "(no deadlock recorded)";
        }
        int end = status.indexOf("\nTRANSACTIONS\n", start);
        return status.substring(start, end < 0 ? status.length() : end);
    }

    static String innodbStatus(MySQLContainer mysql) {
        try (Connection root = DriverManager.getConnection(mysql.getJdbcUrl(), "root", mysql.getPassword());
                Statement statement = root.createStatement();
                ResultSet rs = statement.executeQuery("SHOW ENGINE INNODB STATUS")) {
            return Optional.ofNullable(rs.next() ? rs.getString("Status") : null)
                    .orElse("");
        } catch (SQLException e) {
            return "unavailable: " + e.getMessage();
        }
    }
}
