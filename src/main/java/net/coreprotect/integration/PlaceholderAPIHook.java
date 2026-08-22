package net.coreprotect.integration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.coreprotect.CoreProtect;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.database.Database;
import net.coreprotect.thread.LookupQueryExecutor;
import net.coreprotect.utility.ErrorReporter;
import net.coreprotect.utility.WorldUtils;

/** Registers non-blocking location-history placeholders when PlaceholderAPI is installed. */
public final class PlaceholderAPIHook {

    private static final long CACHE_TTL_MILLIS = 1_500L;
    private static final ConcurrentHashMap<CacheKey, CacheEntry> cache = new ConcurrentHashMap<>();
    private static final java.util.Set<CacheKey> pending = ConcurrentHashMap.newKeySet();
    private static final List<NekoProtectExpansion> expansions = new ArrayList<>();

    private PlaceholderAPIHook() {
        throw new IllegalStateException("Utility class");
    }

    public static synchronized void register(CoreProtect plugin) {
        if (!expansions.isEmpty() || plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return;
        }
        register(plugin, "nekoprotect");
        // Keep pre-rename configurations working without exposing legacy names in output.
        register(plugin, "annaprotect");
        register(plugin, "coreprotect");
    }

    public static synchronized void unregister() {
        for (NekoProtectExpansion expansion : expansions) {
            try {
                expansion.unregister();
            }
            catch (Exception ignored) {
                // PlaceholderAPI may already be disabled during server shutdown.
            }
        }
        expansions.clear();
        cache.clear();
        pending.clear();
    }

    private static void register(CoreProtect plugin, String identifier) {
        NekoProtectExpansion expansion = new NekoProtectExpansion(plugin, identifier);
        if (expansion.register()) {
            expansions.add(expansion);
        }
    }

    private static String onRequest(OfflinePlayer player, String parameter) {
        if (parameter == null) {
            return null;
        }
        String normalized = parameter.toLowerCase(Locale.ROOT);
        if (!isSupported(normalized)) {
            return null;
        }

        Player onlinePlayer = player == null ? null : player.getPlayer();
        if (onlinePlayer == null) {
            return emptyValue(normalized);
        }
        Block target = onlinePlayer.getTargetBlockExact(5);
        if (target == null || target.getWorld() == null) {
            return emptyValue(normalized);
        }
        CacheKey key = new CacheKey(onlinePlayer.getUniqueId(), WorldUtils.getWorldId(target.getWorld().getName()), target.getX(), target.getY(), target.getZ());
        CacheEntry entry = cache.get(key);
        long now = System.currentTimeMillis();
        if (entry == null || now - entry.loadedAt > CACHE_TTL_MILLIS) {
            loadAsync(key);
            return emptyValue(normalized);
        }
        return entry.value(normalized);
    }

    private static void loadAsync(CacheKey key) {
        if (!pending.add(key)) {
            return;
        }
        if (!LookupQueryExecutor.submitBackground(() -> {
            try {
                cache.put(key, load(key));
            }
            finally {
                pending.remove(key);
            }
        })) {
            pending.remove(key);
        }
    }

    private static CacheEntry load(CacheKey key) {
        String userColumn = ConfigHandler.databaseType.getUserColumn();
        String query = "SELECT block.time, block.action, users." + userColumn + " AS username FROM " + ConfigHandler.prefix + "block block "
                + "LEFT JOIN " + ConfigHandler.prefix + "user users ON users.rowid=block." + userColumn
                + " WHERE block.wid=? AND block.x=? AND block.y=? AND block.z=? ORDER BY block.time DESC, block.rowid DESC LIMIT 1";
        try (Connection connection = Database.getConnection(false, 1000); PreparedStatement statement = connection == null ? null : connection.prepareStatement(query)) {
            if (statement == null) {
                return CacheEntry.EMPTY;
            }
            statement.setInt(1, key.worldId);
            statement.setInt(2, key.x);
            statement.setInt(3, key.y);
            statement.setInt(4, key.z);
            try (ResultSet results = statement.executeQuery()) {
                if (results.next()) {
                    return new CacheEntry(results.getString("username"), results.getInt("action"), results.getLong("time"));
                }
            }
        }
        catch (Exception exception) {
            ErrorReporter.report(exception);
        }
        return CacheEntry.EMPTY;
    }

    private static boolean isSupported(String parameter) {
        return parameter.equals("lastmodified") || parameter.equals("lastmodified_user") || parameter.equals("lastmodified_break")
                || parameter.equals("lastmodified_action") || parameter.equals("lastmodified_time") || parameter.equals("lastmodified_exists");
    }

    private static String emptyValue(String parameter) {
        return parameter.equals("lastmodified_break") || parameter.equals("lastmodified_exists") ? "no" : "";
    }

    private static final class NekoProtectExpansion extends PlaceholderExpansion {
        private final CoreProtect plugin;
        private final String identifier;

        private NekoProtectExpansion(CoreProtect plugin, String identifier) {
            this.plugin = plugin;
            this.identifier = identifier;
        }

        @Override
        public String getIdentifier() {
            return identifier;
        }

        @Override
        public String getAuthor() {
            return "NekoProtect";
        }

        @Override
        public String getVersion() {
            return plugin.getDescription().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, String parameter) {
            return PlaceholderAPIHook.onRequest(player, parameter);
        }
    }

    private static final class CacheKey {
        private final UUID playerId;
        private final int worldId;
        private final int x;
        private final int y;
        private final int z;

        private CacheKey(UUID playerId, int worldId, int x, int y, int z) {
            this.playerId = playerId;
            this.worldId = worldId;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof CacheKey)) {
                return false;
            }
            CacheKey that = (CacheKey) other;
            return worldId == that.worldId && x == that.x && y == that.y && z == that.z && playerId.equals(that.playerId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(playerId, worldId, x, y, z);
        }
    }

    private static final class CacheEntry {
        private static final CacheEntry EMPTY = new CacheEntry(null, -1, 0L);
        private final String user;
        private final int action;
        private final long time;
        private final long loadedAt;

        private CacheEntry(String user, int action, long time) {
            this.user = user;
            this.action = action;
            this.time = time;
            this.loadedAt = System.currentTimeMillis();
        }

        private String value(String parameter) {
            if (parameter.equals("lastmodified") || parameter.equals("lastmodified_user")) {
                return user == null ? "" : user;
            }
            if (parameter.equals("lastmodified_break")) {
                return action == 0 ? "yes" : "no";
            }
            if (parameter.equals("lastmodified_action")) {
                return action < 0 ? "" : action == 0 ? "break" : action == 1 ? "place" : "interaction";
            }
            if (parameter.equals("lastmodified_time")) {
                return time <= 0L ? "" : Long.toString(time);
            }
            return action < 0 ? "no" : "yes";
        }
    }
}
