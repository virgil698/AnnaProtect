package net.coreprotect.database;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Blob;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;

import net.coreprotect.CoreProtect;
import net.coreprotect.config.Config;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.config.DatabaseConfigWriter;
import net.coreprotect.consumer.Consumer;
import net.coreprotect.database.DuckDBSpatialIndex.Builder;
import net.coreprotect.thread.Scheduler;
import net.coreprotect.utility.Chat;
import net.coreprotect.utility.Color;
import net.coreprotect.utility.EntitySpawnTracking;
import net.coreprotect.utility.ErrorReporter;

/**
 * Community migration path for moving the active legacy SQLite dataset into a
 * new embedded DuckDB database.
 */
public final class SQLiteToDuckDBMigration {

    private static final int COPY_BATCH_SIZE = 1_000;
    private static final long CONNECTION_DRAIN_TIMEOUT_MILLIS = 60_000L;
    private static final String DUCKDB_ARGUMENT = "duckdb";
    private static final List<String> SPATIAL_TABLES = Arrays.asList("block", "chat", "command", "container",
            "entity_container", "entity_interaction", "item", "session", "sign");

    private SQLiteToDuckDBMigration() {
        throw new IllegalStateException("Utility class");
    }

    public static boolean isSupportedRequest(String[] arguments) {
        return ConfigHandler.databaseType.isSQLite() && arguments.length == 2 && DUCKDB_ARGUMENT.equalsIgnoreCase(arguments[1]);
    }

    public static void runCommand(CommandSender sender, String[] arguments) {
        if (!isSupportedRequest(arguments)) {
            return;
        }
        if (!(sender instanceof ConsoleCommandSender)) {
            send(sender, "This migration must be run from the server console.");
            return;
        }
        if (!Config.getGlobal().DATABASE_LOCK) {
            send(sender, "SQLite to DuckDB migration requires database-lock: true.");
            return;
        }
        synchronized (SQLiteToDuckDBMigration.class) {
            if (ConfigHandler.migrationRunning) {
                send(sender, "A database migration is already in progress.");
                return;
            }
            ConfigHandler.migrationRunning = true;
        }
        Scheduler.runTaskAsynchronously(CoreProtect.getInstance(), () -> migrateAndActivate(sender));
    }

    static MigrationResult migrate(Path source, Path target, String prefix, ProgressListener progress) throws Exception {
        validatePaths(source, target);
        Path staging = target.resolveSibling(target.getFileName().toString() + ".migrating");
        if (Files.exists(staging)) {
            throw new IOException("Migration staging file already exists: " + staging);
        }

        Class.forName("org.sqlite.JDBC");
        try (Connection sourceConnection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + source.toAbsolutePath());
                Connection targetConnection = DuckDBDatabase.openConnection(staging.toFile())) {
            Database.configureSQLiteConnection(sourceConnection);
            try (Statement statement = sourceConnection.createStatement()) {
                statement.execute("PRAGMA query_only=ON");
                Database.verifySQLiteIntegrity(statement);
            }

            Map<String, Long> sequenceStarts = sourceSequenceStarts(sourceConnection, prefix);
            DuckDBDatabase.createTables(prefix, targetConnection, false, sequenceStarts);
            targetConnection.setAutoCommit(false);
            long copiedRows = 0L;
            for (String table : Database.DATABASE_TABLES) {
                if ("database_lock".equals(table)) {
                    continue;
                }
                long rows = copyTable(sourceConnection, targetConnection, prefix, table);
                verifyTable(sourceConnection, targetConnection, prefix, table);
                copiedRows += rows;
                progress.copied(table, rows, copiedRows);
            }
            rebuildSpatialIndex(targetConnection, prefix, progress);
            targetConnection.commit();
            targetConnection.setAutoCommit(true);
        }
        catch (Exception exception) {
            throw exception;
        }

        moveStagingFile(staging, target);
        return new MigrationResult(source, target);
    }

    private static void migrateAndActivate(CommandSender sender) {
        boolean resumePersistence = !Consumer.isDatabaseReloadPaused();
        boolean targetSelected = false;
        boolean sourceRestored = false;
        Consumer.OperationStartResult startResult = Consumer.beginDatabaseReload();
        if (startResult != Consumer.OperationStartResult.STARTED) {
            synchronized (SQLiteToDuckDBMigration.class) {
                ConfigHandler.migrationRunning = false;
            }
            send(sender, operationFailureMessage(startResult));
            return;
        }

        long deadline = System.nanoTime() + CONNECTION_DRAIN_TIMEOUT_MILLIS * 1_000_000L;
        try {
            send(sender, "Preparing SQLite to DuckDB migration. Persistence is temporarily paused.");
            if (!Consumer.lockDatabaseReload(remainingMillis(deadline))) {
                throw new IllegalStateException("Timed out waiting for database maintenance access");
            }
            if (!Database.awaitConnectionDrain(remainingMillis(deadline))) {
                throw new IllegalStateException("Timed out waiting for active database operations");
            }
            resumePersistence = false;

            Path source = new File(ConfigHandler.path, ConfigHandler.sqlite).toPath();
            Path target = new File(ConfigHandler.path, ConfigHandler.duckdb).toPath();
            MigrationResult result = migrate(source, target, ConfigHandler.prefix, new ConsoleProgress(sender));
            send(sender, "Verified " + result.getTarget().getFileName() + ". Switching AnnaProtect to DuckDB.");

            DatabaseConfigWriter.persistDatabaseType(DatabaseType.DUCKDB);
            targetSelected = true;
            if (!ConfigHandler.performInitialization(false)) {
                throw new IllegalStateException("DuckDB initialized but AnnaProtect could not activate it");
            }
            EntitySpawnTracking.invalidateDatabaseVerification();
            resumePersistence = true;
            send(sender, "SQLite to DuckDB migration completed successfully.");
        }
        catch (Exception exception) {
            ErrorReporter.report(exception);
            if (targetSelected) {
                try {
                    DatabaseConfigWriter.persistDatabaseType(DatabaseType.SQLITE);
                    sourceRestored = ConfigHandler.performInitialization(false);
                }
                catch (Exception restoreFailure) {
                    exception.addSuppressed(restoreFailure);
                    ErrorReporter.report(restoreFailure);
                }
            }
            else {
                sourceRestored = true;
            }
            if (sourceRestored) {
                resumePersistence = true;
                send(sender, "SQLite to DuckDB migration failed. The SQLite source remains active; see the server log.");
            }
            else {
                Consumer.haltPersistence();
                send(sender, "SQLite to DuckDB migration failed and the SQLite source could not be restored. Persistence was halted.");
            }
        }
        finally {
            synchronized (SQLiteToDuckDBMigration.class) {
                ConfigHandler.migrationRunning = false;
            }
            Consumer.endDatabaseReload(resumePersistence);
        }
    }

    private static void validatePaths(Path source, Path target) throws IOException {
        if (!Files.isRegularFile(source)) {
            throw new IOException("SQLite source database is not a regular file: " + source);
        }
        if (Files.exists(target)) {
            throw new IOException("DuckDB target already exists and will not be replaced: " + target);
        }
    }

    private static long copyTable(Connection source, Connection target, String prefix, String table) throws SQLException {
        String tableName = prefix + table;
        if (!sqliteTableExists(source, tableName)) {
            return 0L;
        }
        TableLayout layout = tableLayout(source, target, tableName);
        long copied = 0L;
        try (Statement sourceStatement = source.createStatement(); ResultSet sourceRows = sourceStatement.executeQuery(layout.sourceQuery);
                PreparedStatement insert = target.prepareStatement(layout.insertQuery)) {
            while (sourceRows.next()) {
                for (int index = 1; index <= layout.columns.size(); index++) {
                    bind(insert, index, sourceRows, layout.columns.get(index - 1).jdbcType);
                }
                insert.addBatch();
                copied++;
                if (copied % COPY_BATCH_SIZE == 0) {
                    insert.executeBatch();
                }
            }
            if (copied % COPY_BATCH_SIZE != 0) {
                insert.executeBatch();
            }
        }
        target.commit();
        return copied;
    }

    private static void verifyTable(Connection source, Connection target, String prefix, String table) throws SQLException {
        String tableName = prefix + table;
        if (!sqliteTableExists(source, tableName)) {
            return;
        }
        TableLayout layout = tableLayout(source, target, tableName);
        try (Statement sourceStatement = source.createStatement(); ResultSet sourceRows = sourceStatement.executeQuery(layout.sourceQuery);
                Statement targetStatement = target.createStatement(); ResultSet targetRows = targetStatement.executeQuery(layout.targetQuery)) {
            long row = 0L;
            while (sourceRows.next()) {
                row++;
                if (!targetRows.next()) {
                    throw new SQLException("DuckDB verification found too few rows in " + tableName);
                }
                for (int index = 1; index <= layout.columns.size(); index++) {
                    Object sourceValue = sourceRows.getObject(index);
                    Object targetValue = targetRows.getObject(index);
                    if (!valuesMatch(sourceValue, targetValue, layout.columns.get(index - 1).jdbcType)) {
                        throw new SQLException("DuckDB verification mismatch in " + tableName + " row " + row + " column "
                                + layout.columns.get(index - 1).name);
                    }
                }
            }
            if (targetRows.next()) {
                throw new SQLException("DuckDB verification found too many rows in " + tableName);
            }
        }
    }

    private static TableLayout tableLayout(Connection source, Connection target, String tableName) throws SQLException {
        Map<String, String> sourceColumns = sqliteColumns(source, tableName);
        List<Column> targetColumns = duckDBColumns(target, tableName);
        List<String> projection = new ArrayList<>(targetColumns.size());
        List<String> insertColumns = new ArrayList<>(targetColumns.size());
        for (Column column : targetColumns) {
            insertColumns.add(quote(column.name));
            if ("rowid".equalsIgnoreCase(column.name)) {
                projection.add("rowid AS " + quote("annaprotect_migration_rowid"));
                continue;
            }
            String sourceColumn = sourceColumns.get(column.name.toLowerCase(Locale.ROOT));
            if (sourceColumn == null) {
                if (column.required) {
                    throw new SQLException("SQLite source table " + tableName + " is missing required column " + column.name);
                }
                projection.add("NULL AS " + quote(column.name));
            }
            else {
                projection.add(quote(sourceColumn));
            }
        }
        String columns = String.join(",", insertColumns);
        String placeholders = String.join(",", java.util.Collections.nCopies(targetColumns.size(), "?"));
        String sourceQuery = "SELECT " + String.join(",", projection) + " FROM " + quote(tableName) + " ORDER BY rowid";
        String targetQuery = "SELECT " + columns + " FROM " + quote(tableName) + " ORDER BY rowid";
        String insertQuery = "INSERT INTO " + quote(tableName) + " (" + columns + ") VALUES (" + placeholders + ")";
        return new TableLayout(targetColumns, sourceQuery, targetQuery, insertQuery);
    }

    private static Map<String, String> sqliteColumns(Connection connection, String table) throws SQLException {
        Map<String, String> columns = new HashMap<>();
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery("PRAGMA table_info(" + quote(table) + ")")) {
            while (resultSet.next()) {
                String name = resultSet.getString("name");
                columns.put(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return columns;
    }

    private static List<Column> duckDBColumns(Connection connection, String table) throws SQLException {
        List<Column> columns = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery("SELECT * FROM " + quote(table) + " WHERE 1=0")) {
            ResultSetMetaData metadata = resultSet.getMetaData();
            for (int index = 1; index <= metadata.getColumnCount(); index++) {
                columns.add(new Column(metadata.getColumnLabel(index), metadata.getColumnType(index),
                        metadata.isNullable(index) == ResultSetMetaData.columnNoNulls));
            }
        }
        return columns;
    }

    private static boolean sqliteTableExists(Connection connection, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?")) {
            statement.setString(1, table);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static Map<String, Long> sourceSequenceStarts(Connection connection, String prefix) throws SQLException {
        Map<String, Long> starts = new HashMap<>();
        for (String table : Database.DATABASE_TABLES) {
            if ("database_lock".equals(table) || !sqliteTableExists(connection, prefix + table)) {
                continue;
            }
            long maximumRowId = sourceMaximumRowId(connection, prefix + table);
            if (!"block".equals(table) && maximumRowId >= Integer.MAX_VALUE) {
                throw new SQLException("SQLite row IDs for " + prefix + table + " exceed DuckDB INTEGER row ID capacity");
            }
            starts.put(table, Math.addExact(maximumRowId, 1L));
        }
        return starts;
    }

    private static long sourceMaximumRowId(Connection connection, String table) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery("SELECT COALESCE(MAX(rowid),0) FROM " + quote(table))) {
            if (!resultSet.next()) {
                throw new SQLException("SQLite did not return a row ID maximum for " + table);
            }
            return resultSet.getLong(1);
        }
    }

    private static void rebuildSpatialIndex(Connection connection, String prefix, ProgressListener progress) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM " + quote(prefix + "duckdb_spatial_index"));
        }
        Builder builder = DuckDBSpatialIndex.builder(prefix);
        for (String table : SPATIAL_TABLES) {
            boolean entityRows = "entity_container".equals(table) || "entity_interaction".equals(table);
            String columns = entityRows ? "rowid,wid,x,z,entity_spawn_rowid" : "rowid,wid,x,z";
            long rows = 0L;
            try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery(
                    "SELECT " + columns + " FROM " + quote(prefix + table) + " ORDER BY rowid")) {
                while (resultSet.next()) {
                    Integer entitySpawnRowId = entityRows ? resultSet.getInt("entity_spawn_rowid") : null;
                    builder.add(table, resultSet.getLong("rowid"), resultSet.getInt("wid"), resultSet.getInt("x"), resultSet.getInt("z"), entitySpawnRowId);
                    rows++;
                }
            }
            builder.finish(connection, table);
            progress.indexed(table, rows);
        }
        DuckDBSpatialIndex.reset();
    }

    private static void bind(PreparedStatement statement, int index, ResultSet resultSet, int jdbcType) throws SQLException {
        Object value = resultSet.getObject(index);
        if (value == null) {
            statement.setNull(index, jdbcType);
        }
        else if (value instanceof byte[]) {
            statement.setBytes(index, (byte[]) value);
        }
        else if (value instanceof Blob) {
            Blob blob = (Blob) value;
            try {
                statement.setBytes(index, blob.getBytes(1L, Math.toIntExact(blob.length())));
            }
            finally {
                blob.free();
            }
        }
        else {
            statement.setObject(index, value);
        }
    }

    private static boolean valuesMatch(Object source, Object target, int jdbcType) throws SQLException {
        if (source == null || target == null) {
            return source == target;
        }
        if (source instanceof Blob) {
            Blob blob = (Blob) source;
            try {
                source = blob.getBytes(1L, Math.toIntExact(blob.length()));
            }
            finally {
                blob.free();
            }
        }
        if (target instanceof Blob) {
            Blob blob = (Blob) target;
            try {
                target = blob.getBytes(1L, Math.toIntExact(blob.length()));
            }
            finally {
                blob.free();
            }
        }
        if (source instanceof byte[] || target instanceof byte[]) {
            return source instanceof byte[] && target instanceof byte[] && Arrays.equals((byte[]) source, (byte[]) target);
        }
        if (source instanceof Number && target instanceof Number) {
            Number sourceNumber = (Number) source;
            Number targetNumber = (Number) target;
            if (jdbcType == Types.FLOAT || jdbcType == Types.REAL) {
                return Float.floatToIntBits(sourceNumber.floatValue()) == Float.floatToIntBits(targetNumber.floatValue());
            }
            if (jdbcType == Types.DOUBLE) {
                return Double.doubleToLongBits(sourceNumber.doubleValue()) == Double.doubleToLongBits(targetNumber.doubleValue());
            }
            if (jdbcType == Types.DECIMAL || jdbcType == Types.NUMERIC) {
                return new BigDecimal(sourceNumber.toString()).compareTo(new BigDecimal(targetNumber.toString())) == 0;
            }
            return sourceNumber.longValue() == targetNumber.longValue();
        }
        return Objects.equals(source, target);
    }

    private static void moveStagingFile(Path staging, Path target) throws IOException {
        try {
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException exception) {
            Files.move(staging, target);
        }
    }

    private static long remainingMillis(long deadline) {
        return Math.max(0L, (deadline - System.nanoTime()) / 1_000_000L);
    }

    private static String operationFailureMessage(Consumer.OperationStartResult result) {
        if (result == Consumer.OperationStartResult.PURGE_RUNNING) {
            return "A database purge is in progress.";
        }
        if (result == Consumer.OperationStartResult.ROLLBACK_RUNNING) {
            return "A rollback or restore is in progress.";
        }
        if (result == Consumer.OperationStartResult.PERSISTENCE_HALTED) {
            return "Database persistence is halted.";
        }
        return "Database migration cannot start while another database operation is running.";
    }

    private static void send(CommandSender sender, String message) {
        Chat.sendMessage(sender, Color.DARK_AQUA + "AnnaProtect " + Color.WHITE + "- " + message);
    }

    private static String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }

    interface ProgressListener {

        void copied(String table, long rows, long totalRows);

        void indexed(String table, long rows);
    }

    static final class MigrationResult {

        private final Path source;
        private final Path target;

        private MigrationResult(Path source, Path target) {
            this.source = source;
            this.target = target;
        }

        Path getSource() {
            return source;
        }

        Path getTarget() {
            return target;
        }
    }

    private static final class ConsoleProgress implements ProgressListener {

        private final CommandSender sender;

        private ConsoleProgress(CommandSender sender) {
            this.sender = sender;
        }

        @Override
        public void copied(String table, long rows, long totalRows) {
            if (rows > 0L) {
                send(sender, "Copied and verified " + rows + " rows from " + table + " (" + totalRows + " total).");
            }
        }

        @Override
        public void indexed(String table, long rows) {
            if (rows > 0L) {
                send(sender, "Rebuilt DuckDB spatial index for " + table + " (" + rows + " rows).");
            }
        }
    }

    private static final class TableLayout {

        private final List<Column> columns;
        private final String sourceQuery;
        private final String targetQuery;
        private final String insertQuery;

        private TableLayout(List<Column> columns, String sourceQuery, String targetQuery, String insertQuery) {
            this.columns = columns;
            this.sourceQuery = sourceQuery;
            this.targetQuery = targetQuery;
            this.insertQuery = insertQuery;
        }
    }

    private static final class Column {

        private final String name;
        private final int jdbcType;
        private final boolean required;

        private Column(String name, int jdbcType, boolean required) {
            this.name = name;
            this.jdbcType = jdbcType;
            this.required = required;
        }
    }
}
