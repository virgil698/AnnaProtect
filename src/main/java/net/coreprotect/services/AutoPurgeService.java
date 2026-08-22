package net.coreprotect.services;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.coreprotect.CoreProtect;
import net.coreprotect.config.Config;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.consumer.Consumer;
import net.coreprotect.database.Database;
import net.coreprotect.database.PurgePolicy;
import net.coreprotect.thread.Scheduler;
import net.coreprotect.utility.EntitySpawnTracking;
import net.coreprotect.utility.ErrorReporter;

public final class AutoPurgeService {

    static final long MINIMUM_RETENTION_SECONDS = 86_400L;
    private static final int CHECK_DELAY_TICKS = 20;
    private static final int CHECK_PERIOD_TICKS = 20 * 60;
    private static final int MAX_BATCH_SIZE = 100_000;
    private static final int MAX_BATCH_DELAY_MILLIS = 60_000;
    private static final DateTimeFormatter RUN_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern RETENTION_TOKEN = Pattern.compile("(\\d+)(mo|y|w|d|h|m|s)", Pattern.CASE_INSENSITIVE);

    private static volatile Object scheduledTask;
    private static volatile Thread purgeThread;
    private static volatile Statement activeStatement;
    private static volatile LocalDate lastAttemptDate;
    private static volatile String lastInvalidConfiguration;

    private AutoPurgeService() {
        throw new IllegalStateException("Utility class");
    }

    public static synchronized void start(CoreProtect plugin) {
        stop();
        lastAttemptDate = null;
        scheduledTask = Scheduler.scheduleAsyncRepeatingTask(plugin, () -> checkAndRun(plugin), CHECK_DELAY_TICKS, CHECK_PERIOD_TICKS);
    }

    public static synchronized void stop() {
        Object task = scheduledTask;
        scheduledTask = null;
        if (task != null) {
            Scheduler.cancelTask(task);
        }
        Statement statement = activeStatement;
        if (statement != null) {
            try {
                statement.cancel();
            }
            catch (SQLException ignored) {
            }
        }
        Thread worker = purgeThread;
        if (worker != null) {
            Database.cancelClickHousePurge();
            worker.interrupt();
        }
    }

    private static void checkAndRun(CoreProtect plugin) {
        if (!ConfigHandler.serverRunning || Thread.currentThread().isInterrupted()) {
            return;
        }

        Config config = Config.getGlobal();
        long retentionSeconds = parseRetentionSeconds(config.AUTO_PURGE);
        LocalTime runTime = parseRunTime(config.AUTO_PURGE_TIME);
        if (retentionSeconds == -1L) {
            lastInvalidConfiguration = null;
            return;
        }
        if (retentionSeconds < MINIMUM_RETENTION_SECONDS || runTime == null) {
            warnInvalidConfiguration(plugin, config.AUTO_PURGE, config.AUTO_PURGE_TIME);
            return;
        }

        LocalDate today = LocalDate.now();
        if (today.equals(lastAttemptDate) || LocalTime.now().isBefore(runTime)) {
            return;
        }

        Consumer.OperationStartResult startResult = Consumer.claimBackgroundPurge();
        if (startResult != Consumer.OperationStartResult.STARTED) {
            return;
        }

        lastAttemptDate = today;
        purgeThread = Thread.currentThread();
        long cutoff = (System.currentTimeMillis() / 1000L) - retentionSeconds;
        int batchSize = clamp(config.AUTO_PURGE_BATCH_SIZE, 1, MAX_BATCH_SIZE);
        int batchDelay = clamp(config.AUTO_PURGE_BATCH_DELAY, 0, MAX_BATCH_DELAY_MILLIS);
        plugin.getLogger().info("Automatic archive cleanup started (retention " + config.AUTO_PURGE + ", batch size " + batchSize + ").");
        try {
            long removed = ConfigHandler.databaseType.isClickHouse()
                    ? Database.purgeClickHouse(0, cutoff, 0, Collections.emptyList(), false)
                    : purgeRelational(cutoff, batchSize, batchDelay);
            ConfigHandler.autoPurgeRowsPurged.addAndGet(removed);
            EntitySpawnTracking.invalidateDatabaseVerification();
            plugin.getLogger().info("Automatic archive cleanup completed; " + String.format(Locale.ROOT, "%,d", removed) + " rows removed.");
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            plugin.getLogger().info("Automatic archive cleanup stopped before completion.");
        }
        catch (Exception exception) {
            ErrorReporter.report(exception);
            plugin.getLogger().warning("Automatic archive cleanup failed: " + exception.getMessage());
        }
        finally {
            activeStatement = null;
            purgeThread = null;
            Consumer.releaseBackgroundPurge();
        }
    }

    private static long purgeRelational(long cutoff, int batchSize, int batchDelay) throws Exception {
        long removed = 0L;
        try (Connection connection = Database.getConnection(false, 5_000)) {
            if (connection == null) {
                throw new SQLException("Database is busy");
            }
            for (String table : PurgePolicy.getPurgeableTables()) {
                removed += deleteTimedRows(connection, table, cutoff, batchSize, batchDelay);
            }
            removed += cleanupEntityReferences(connection, batchSize, batchDelay);
            if (ConfigHandler.databaseType.isDuckDB()) {
                try (Statement statement = connection.createStatement()) {
                    activeStatement = statement;
                    statement.execute("CHECKPOINT");
                }
                finally {
                    activeStatement = null;
                }
            }
        }
        return removed;
    }

    static long deleteTimedRows(Connection connection, String table, long cutoff, int batchSize, int batchDelay) throws Exception {
        String fullTable = ConfigHandler.prefix + table;
        String candidates = batchCandidates(fullTable, "time < ?", batchSize);
        String sql = "DELETE FROM " + fullTable + " WHERE rowid IN (" + candidates + ")";
        return executeBatches(connection, sql, statement -> statement.setLong(1, cutoff), batchSize, batchDelay);
    }

    private static long cleanupEntityReferences(Connection connection, int batchSize, int batchDelay) throws Exception {
        String prefix = ConfigHandler.prefix;
        long removed = 0L;
        executeBatches(connection,
                "UPDATE " + prefix + "entity_spawn SET kill_rowid=NULL WHERE rowid IN ("
                        + batchCandidates(prefix + "entity_spawn", "kill_rowid IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + prefix + "entity WHERE " + prefix + "entity.rowid=" + prefix + "entity_spawn.kill_rowid)", batchSize) + ")",
                statement -> {
                }, batchSize, batchDelay);
        executeBatches(connection,
                "UPDATE " + prefix + "entity_spawn SET block_rowid=NULL WHERE rowid IN ("
                        + batchCandidates(prefix + "entity_spawn", "block_rowid IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + prefix + "block WHERE " + prefix + "block.rowid=" + prefix + "entity_spawn.block_rowid)", batchSize) + ")",
                statement -> {
                }, batchSize, batchDelay);
        removed += deleteOrphans(connection, "entity_interaction", "entity_spawn_rowid", "entity_spawn", batchSize, batchDelay);
        removed += deleteOrphans(connection, "entity_container", "entity_spawn_rowid", "entity_spawn", batchSize, batchDelay);

        String spawnTable = prefix + "entity_spawn";
        String condition = "removed=1 AND block_rowid IS NULL AND kill_rowid IS NULL"
                + " AND NOT EXISTS (SELECT 1 FROM " + prefix + "entity_container WHERE " + prefix + "entity_container.entity_spawn_rowid=" + spawnTable + ".rowid)"
                + " AND NOT EXISTS (SELECT 1 FROM " + prefix + "entity_interaction WHERE " + prefix + "entity_interaction.entity_spawn_rowid=" + spawnTable + ".rowid)";
        String sql = "DELETE FROM " + spawnTable + " WHERE rowid IN (" + batchCandidates(spawnTable, condition, batchSize) + ")";
        removed += executeBatches(connection, sql, statement -> {
        }, batchSize, batchDelay);
        return removed;
    }

    private static long deleteOrphans(Connection connection, String table, String referenceColumn, String parentTable, int batchSize, int batchDelay) throws Exception {
        String fullTable = ConfigHandler.prefix + table;
        String condition = "NOT EXISTS (SELECT 1 FROM " + ConfigHandler.prefix + parentTable + " WHERE "
                + ConfigHandler.prefix + parentTable + ".rowid=" + fullTable + "." + referenceColumn + ")";
        String sql = "DELETE FROM " + fullTable + " WHERE rowid IN (" + batchCandidates(fullTable, condition, batchSize) + ")";
        return executeBatches(connection, sql, statement -> {
        }, batchSize, batchDelay);
    }

    private static String batchCandidates(String table, String condition, int batchSize) {
        String select = "SELECT rowid FROM " + table + " WHERE " + condition + " LIMIT " + batchSize;
        if (ConfigHandler.databaseType.isMySQL()) {
            return "SELECT rowid FROM (" + select + ") AS auto_purge_batch";
        }
        return select;
    }

    private static long executeBatches(Connection connection, String sql, StatementBinder binder, int batchSize, int batchDelay) throws Exception {
        long affected = 0L;
        while (true) {
            requireRunning();
            int batch;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                activeStatement = statement;
                binder.bind(statement);
                batch = statement.executeUpdate();
            }
            finally {
                activeStatement = null;
            }
            affected += batch;
            if (batch < batchSize) {
                return affected;
            }
            if (batchDelay > 0) {
                Thread.sleep(batchDelay);
            }
        }
    }

    private static void requireRunning() throws InterruptedException {
        if (!ConfigHandler.serverRunning || Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Automatic purge cancelled");
        }
    }

    static long parseRetentionSeconds(String value) {
        if (value == null) {
            return -1L;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.equals("false") || normalized.equals("off") || normalized.equals("disabled")) {
            return -1L;
        }
        Matcher matcher = RETENTION_TOKEN.matcher(normalized);
        long seconds = 0L;
        int position = 0;
        try {
            while (matcher.find()) {
                if (matcher.start() != position) {
                    return 0L;
                }
                long amount = Long.parseLong(matcher.group(1));
                long multiplier = unitSeconds(matcher.group(2).toLowerCase(Locale.ROOT));
                seconds = Math.addExact(seconds, Math.multiplyExact(amount, multiplier));
                position = matcher.end();
            }
        }
        catch (ArithmeticException | NumberFormatException exception) {
            return 0L;
        }
        return position == normalized.length() && seconds > 0L ? seconds : 0L;
    }

    static LocalTime parseRunTime(String value) {
        if (value == null || value.trim().isEmpty()) {
            return LocalTime.MIDNIGHT;
        }
        try {
            return LocalTime.parse(value.trim(), RUN_TIME_FORMAT);
        }
        catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static long unitSeconds(String unit) {
        switch (unit) {
            case "y":
                return 31_536_000L;
            case "mo":
                return 2_592_000L;
            case "w":
                return 604_800L;
            case "d":
                return 86_400L;
            case "h":
                return 3_600L;
            case "m":
                return 60L;
            default:
                return 1L;
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static void warnInvalidConfiguration(CoreProtect plugin, String retention, String runTime) {
        String configuration = String.valueOf(retention) + "@" + String.valueOf(runTime);
        if (!configuration.equals(lastInvalidConfiguration)) {
            lastInvalidConfiguration = configuration;
            plugin.getLogger().warning("Automatic archive cleanup is disabled because auto-purge or auto-purge-time is invalid (minimum retention: 1d, time format: HH:mm).");
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
