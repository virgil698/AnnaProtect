package net.coreprotect.database.lookup;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.coreprotect.config.ConfigHandler;

/** Performs paged last-login aggregation without loading every player into memory. */
public final class LastLoginLookup {

    private LastLoginLookup() {
        throw new IllegalStateException("Database class");
    }

    public static LastLoginPage lookup(Connection connection, List<String> users, long cutoffTime, int limit, int offset) throws SQLException {
        if (limit < 1 || offset < 0) {
            throw new IllegalArgumentException("Invalid last-login page bounds");
        }
        List<String> safeUsers = users == null ? Collections.emptyList() : users;
        String baseQuery = buildBaseQuery(safeUsers);
        long totalRows;
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM (" + baseQuery + ") last_login_rows")) {
            bindParameters(statement, safeUsers, cutoffTime);
            try (ResultSet results = statement.executeQuery()) {
                results.next();
                totalRows = results.getLong(1);
            }
        }

        List<LastLoginRow> rows = new ArrayList<>();
        String query = baseQuery + " ORDER BY last_login ASC, username ASC LIMIT " + limit + " OFFSET " + offset;
        try (PreparedStatement statement = connection.prepareStatement(query)) {
            bindParameters(statement, safeUsers, cutoffTime);
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) {
                    rows.add(new LastLoginRow(results.getString("username"), results.getLong("last_login")));
                }
            }
        }
        return new LastLoginPage(totalRows, rows);
    }

    static String buildBaseQuery(List<String> users) {
        String userColumn = "u." + ConfigHandler.databaseType.getUserColumn();
        String sessionUserColumn = "s." + ConfigHandler.databaseType.getUserColumn();
        StringBuilder query = new StringBuilder();
        query.append("SELECT u.rowid AS user_id,").append(userColumn).append(" AS username,COALESCE(MAX(s.time),0) AS last_login ");
        query.append("FROM ").append(ConfigHandler.prefix).append("user u ");
        query.append("LEFT JOIN ").append(ConfigHandler.prefix).append("session s ON ").append(sessionUserColumn).append("=u.rowid AND s.action=1 ");
        query.append("WHERE ").append(userColumn).append(" NOT LIKE '#%'");
        if (!users.isEmpty()) {
            query.append(" AND (");
            for (int index = 0; index < users.size(); index++) {
                if (index > 0) {
                    query.append(" OR ");
                }
                query.append("LOWER(").append(userColumn).append(")=LOWER(?)");
            }
            query.append(")");
        }
        query.append(" GROUP BY u.rowid,").append(userColumn);
        query.append(" HAVING MAX(s.time) IS NULL OR MAX(s.time) < ?");
        return query.toString();
    }

    private static void bindParameters(PreparedStatement statement, List<String> users, long cutoffTime) throws SQLException {
        int parameter = 1;
        for (String user : users) {
            statement.setString(parameter++, user);
        }
        statement.setLong(parameter, cutoffTime);
    }

    public static final class LastLoginPage {

        private final long totalRows;
        private final List<LastLoginRow> rows;

        private LastLoginPage(long totalRows, List<LastLoginRow> rows) {
            this.totalRows = totalRows;
            this.rows = Collections.unmodifiableList(rows);
        }

        public long getTotalRows() {
            return totalRows;
        }

        public List<LastLoginRow> getRows() {
            return rows;
        }
    }

    public static final class LastLoginRow {

        private final String username;
        private final long lastLogin;

        private LastLoginRow(String username, long lastLogin) {
            this.username = username;
            this.lastLogin = lastLogin;
        }

        public String getUsername() {
            return username;
        }

        public long getLastLogin() {
            return lastLogin;
        }
    }
}
