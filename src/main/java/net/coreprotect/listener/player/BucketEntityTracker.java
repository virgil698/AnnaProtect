package net.coreprotect.listener.player;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.event.player.PlayerBucketEmptyEvent;

/** Associates a bucket-empty action with the BUCKET creature spawn it produces. */
public final class BucketEntityTracker {

    private static final long MAX_AGE_MILLIS = 2_000L;
    private static final double MAX_DISTANCE_SQUARED = 9.0D;
    private static final Map<UUID, PendingBucketEntity> pendingEntities = new ConcurrentHashMap<>();

    private BucketEntityTracker() {
        throw new IllegalStateException("Utility class");
    }

    public static void record(PlayerBucketEmptyEvent event) {
        EntityType type = bucketEntityType(event.getBucket());
        if (type == null) {
            return;
        }
        pendingEntities.put(event.getPlayer().getUniqueId(), new PendingBucketEntity(event.getPlayer().getName(), type, event.getBlock().getLocation(), System.currentTimeMillis()));
    }

    public static String consume(Entity entity) {
        Location entityLocation = entity.getLocation();
        if (entityLocation.getWorld() == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, PendingBucketEntity>> iterator = pendingEntities.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PendingBucketEntity> entry = iterator.next();
            PendingBucketEntity pending = entry.getValue();
            if (now - pending.createdAt > MAX_AGE_MILLIS) {
                pendingEntities.remove(entry.getKey(), pending);
                continue;
            }
            if (pending.type == entity.getType() && pending.location.getWorld() != null && pending.location.getWorld().equals(entityLocation.getWorld()) && pending.location.distanceSquared(entityLocation) <= MAX_DISTANCE_SQUARED) {
                if (pendingEntities.remove(entry.getKey(), pending)) {
                    return pending.player;
                }
            }
        }
        return null;
    }

    static EntityType bucketEntityType(Material bucket) {
        if (bucket == null || !bucket.name().endsWith("_BUCKET")) {
            return null;
        }
        String entityName = bucket.name().substring(0, bucket.name().length() - "_BUCKET".length());
        try {
            EntityType type = EntityType.valueOf(entityName);
            return type == EntityType.UNKNOWN ? null : type;
        }
        catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static final class PendingBucketEntity {

        private final String player;
        private final EntityType type;
        private final Location location;
        private final long createdAt;

        private PendingBucketEntity(String player, EntityType type, Location location, long createdAt) {
            this.player = player;
            this.type = type;
            this.location = location;
            this.createdAt = createdAt;
        }
    }
}
