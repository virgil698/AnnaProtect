package net.coreprotect.listener.entity;

import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;

import net.coreprotect.config.Config;
import net.coreprotect.consumer.Queue;
import net.coreprotect.thread.CacheHandler;
import net.coreprotect.utility.EntitySpawnTracking;
import net.coreprotect.utility.WorldUtils;

public final class EntitySpawnListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    protected void onEntitySpawn(EntitySpawnEvent event) {
        if (EntitySpawnTracking.isPlacedEntity(event.getEntity())) {
            Location location = event.getLocation();
            if (location.getWorld() != null && Config.getConfig(location.getWorld()).ENTITY_SPAWNS && !EntitySpawnTracking.isTracked(event.getEntity())) {
                EntitySpawnTracking.track(event.getEntity());
                Queue.queueEntitySpawnLog("#display", event.getEntity().getUniqueId(), event.getEntityType(), location);
            }
        }

        if (event.getEntityType() != EntityType.FALLING_BLOCK) {
            return;
        }

        Location location = event.getLocation();
        if (location.getWorld() == null) {
            return;
        }
        if (!Config.getConfig(location.getWorld()).BLOCK_MOVEMENT) {
            return;
        }

        int worldId = WorldUtils.getWorldId(location.getWorld().getName());
        String originKey = location.getBlockX() + "." + location.getBlockY() + "." + location.getBlockZ() + "." + worldId;
        int timestamp = (int) (System.currentTimeMillis() / 1000L);

        CacheHandler.fallingBlockSpawnCache.put(event.getEntity().getUniqueId().toString(), new Object[] { timestamp, originKey });
    }

}
