package net.coreprotect.listener.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.inventory.ItemStack;

import net.coreprotect.config.Config;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.consumer.Queue;
import net.coreprotect.listener.player.PlayerDropItemListener;

/** Records a natural despawn as destruction of a player-attributed dropped item. */
public final class ItemDespawnListener extends Queue implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemDespawn(ItemDespawnEvent event) {
        Item item = event.getEntity();
        Location location = item.getLocation();
        if (location.getWorld() == null || !Config.getConfig(location.getWorld()).ITEM_DESPAWNS) {
            return;
        }

        String user = PlayerDropItemListener.consumeDroppedItemUser(item.getUniqueId());
        ItemStack itemStack = item.getItemStack();
        if (user == null || itemStack == null) {
            return;
        }

        String loggingItemId = user.toLowerCase(Locale.ROOT) + "." + location.getBlockX() + "." + location.getBlockY() + "." + location.getBlockZ();
        int itemId = getItemId(loggingItemId);
        ConfigHandler.itemsDestroy.compute(loggingItemId, (key, items) -> {
            List<ItemStack> result = items == null ? new ArrayList<>() : items;
            result.add(itemStack.clone());
            return result;
        });

        Queue.queueItemTransaction(user, location.clone(), (int) (System.currentTimeMillis() / 1000L) + 1, 0, itemId);
    }
}
