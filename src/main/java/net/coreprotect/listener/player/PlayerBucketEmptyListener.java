package net.coreprotect.listener.player;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import net.coreprotect.config.Config;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.consumer.Queue;
import net.coreprotect.CoreProtect;
import net.coreprotect.thread.Scheduler;

public final class PlayerBucketEmptyListener extends Queue implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST)
    protected void onPlayerBucketEmpty(org.bukkit.event.player.PlayerBucketEmptyEvent event) {
        String player = event.getPlayer().getName();
        World world = event.getPlayer().getWorld();
        int inspect = 0;

        if (ConfigHandler.inspecting.get(player) != null) {
            if (ConfigHandler.inspecting.get(player)) {
                inspect = 1;
                event.setCancelled(true);
            }
        }

        if (!event.isCancelled() && Config.getConfig(world).BUCKETS && inspect == 0) {
            BucketEntityTracker.record(event);
            Block block = event.getBlock();
            BlockState blockState = block.getState();
            if (isCauldron(block.getType())) {
                Scheduler.scheduleSyncDelayedTask(CoreProtect.getInstance(), () -> {
                    BlockState newState = block.getState();
                    if (!newState.getBlockData().equals(blockState.getBlockData())) {
                        queueBlockPlace(player, newState, newState.getType(), blockState, newState.getType(), -1, 0, newState.getBlockData().getAsString());
                    }
                }, block.getLocation(), 1);
                return;
            }

            Material type = Material.WATER;
            if (event.getBucket().equals(Material.LAVA_BUCKET)) {
                type = Material.LAVA;
            }

            queueBlockPlaceValidate(player, blockState, block, blockState, type, 1, 1, null, 0, true);
        }
    }

    private static boolean isCauldron(Material material) {
        return material == Material.CAULDRON || material.name().endsWith("_CAULDRON");
    }
}
