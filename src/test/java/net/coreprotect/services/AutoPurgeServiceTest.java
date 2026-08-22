package net.coreprotect.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.coreprotect.config.Config;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.database.DatabaseType;

class AutoPurgeServiceTest {

    @TempDir
    java.nio.file.Path temporaryDirectory;

    @Test
    void keepsAutomaticCleanupDisabledByDefaultValues() {
        assertEquals(-1L, AutoPurgeService.parseRetentionSeconds("false"));
        assertEquals(-1L, AutoPurgeService.parseRetentionSeconds("off"));
        assertEquals(-1L, AutoPurgeService.parseRetentionSeconds(""));
    }

    @Test
    void generatedConfigurationIsDisabledAndIncludesBatchControls() throws Exception {
        Config config = new Config();
        config.loadDefaults();
        java.io.File file = temporaryDirectory.resolve("config.yml").toFile();

        config.addMissingOptions(file);

        String generated = java.nio.file.Files.readString(file.toPath());
        org.junit.jupiter.api.Assertions.assertTrue(generated.contains("auto-purge: false"));
        org.junit.jupiter.api.Assertions.assertTrue(generated.contains("auto-purge-time: 00:00"));
        org.junit.jupiter.api.Assertions.assertTrue(generated.contains("auto-purge-batch-size: 5000"));
        org.junit.jupiter.api.Assertions.assertTrue(generated.contains("auto-purge-batch-delay: 50"));
    }

    @Test
    void parsesDayMonthAndCompoundRetentionValues() {
        assertEquals(2_592_000L, AutoPurgeService.parseRetentionSeconds("30d"));
        assertEquals(15_552_000L, AutoPurgeService.parseRetentionSeconds("6mo"));
        assertEquals(3_196_800L, AutoPurgeService.parseRetentionSeconds("1mo1w"));
    }

    @Test
    void rejectsMalformedOrOverflowingRetentionValues() {
        assertEquals(0L, AutoPurgeService.parseRetentionSeconds("30"));
        assertEquals(0L, AutoPurgeService.parseRetentionSeconds("1d-nope"));
        assertEquals(0L, AutoPurgeService.parseRetentionSeconds("999999999999999999999d"));
    }

    @Test
    void parsesStrictDailyRunTime() {
        assertEquals(LocalTime.MIDNIGHT, AutoPurgeService.parseRunTime("00:00"));
        assertEquals(LocalTime.of(3, 30), AutoPurgeService.parseRunTime("03:30"));
        assertNull(AutoPurgeService.parseRunTime("24:00"));
        assertNull(AutoPurgeService.parseRunTime("3:30"));
    }

    @Test
    void deletesSQLiteRowsInConfiguredBatches() throws Exception {
        Class.forName("org.sqlite.JDBC");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            assertBatchedDelete(connection, DatabaseType.SQLITE, "CREATE TABLE co_block(time INTEGER)");
        }
    }

    @Test
    void deletesDuckDBRowsInConfiguredBatches() throws Exception {
        Class.forName("org.duckdb.DuckDBDriver");
        try (Connection connection = DriverManager.getConnection("jdbc:duckdb:")) {
            assertBatchedDelete(connection, DatabaseType.DUCKDB, "CREATE TABLE co_block(rowid INTEGER, time INTEGER)");
        }
    }

    private static void assertBatchedDelete(Connection connection, DatabaseType databaseType, String createTable) throws Exception {
        DatabaseType previousType = ConfigHandler.databaseType;
        String previousPrefix = ConfigHandler.prefix;
        boolean previousRunning = ConfigHandler.serverRunning;
        try {
            ConfigHandler.databaseType = databaseType;
            ConfigHandler.prefix = "co_";
            ConfigHandler.serverRunning = true;
            try (Statement statement = connection.createStatement()) {
                statement.execute(createTable);
                statement.execute("INSERT INTO co_block(rowid,time) VALUES (1,10),(2,20),(3,30),(4,200)");
            }

            assertEquals(3L, AutoPurgeService.deleteTimedRows(connection, "block", 100L, 2, 0));
            try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM co_block")) {
                resultSet.next();
                assertEquals(1L, resultSet.getLong(1));
            }
        }
        finally {
            ConfigHandler.databaseType = previousType;
            ConfigHandler.prefix = previousPrefix;
            ConfigHandler.serverRunning = previousRunning;
        }
    }
}
