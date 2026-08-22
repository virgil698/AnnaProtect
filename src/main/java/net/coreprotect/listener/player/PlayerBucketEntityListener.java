package net.coreprotect.listener.player;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBucketEntityEvent;

import net.coreprotect.config.Config;
import net.coreprotect.consumer.Queue;
import net.coreprotect.listener.entity.EntityDeathListener;
import net.coreprotect.utility.EntitySpawnTracking;

/** Logs living entities captured in buckets so the action can be restored. */
public final class PlayerBucketEntityListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerBucketEntity(PlayerBucketEntityEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity) || !Config.getConfig(entity.getWorld()).BUCKETS) {
            return;
        }

        if (EntitySpawnTracking.isTrackedOrPendingIdentity(entity)) {
            EntityInteractionListener.flushPendingInteractions(entity);
            Queue.queueEntitySpawnRemoved(entity);
            EntitySpawnTracking.clearTracking(entity.getUniqueId());
        }
        EntityDeathListener.logEntityRemoval((LivingEntity) entity, event.getPlayer().getName());
    }
}
