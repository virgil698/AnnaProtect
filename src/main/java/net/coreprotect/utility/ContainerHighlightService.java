package net.coreprotect.utility;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import net.coreprotect.CoreProtect;
import net.coreprotect.config.Config;
import net.coreprotect.thread.Scheduler;

public final class ContainerHighlightService {

    private ContainerHighlightService() {
        throw new IllegalStateException("Utility class");
    }

    public static void highlight(Player player, Collection<Target> targets) {
        int durationSeconds = Config.getGlobal().CONTAINER_HIGHLIGHT_DURATION;
        int maximum = Config.getGlobal().CONTAINER_HIGHLIGHT_MAX;
        if (player == null || durationSeconds <= 0 || maximum <= 0 || targets == null || targets.isEmpty()) {
            return;
        }

        UUID playerId = player.getUniqueId();
        Set<Target> uniqueTargets = new LinkedHashSet<>(targets);
        Scheduler.runTask(CoreProtect.getInstance(), () -> {
            Player currentPlayer = Bukkit.getPlayer(playerId);
            if (currentPlayer == null || !currentPlayer.isOnline()) {
                return;
            }

            int processed = 0;
            for (Target target : uniqueTargets) {
                if (processed++ >= maximum) {
                    break;
                }
                World world = Bukkit.getWorld(WorldUtils.getWorldName(target.worldId));
                if (world != null) {
                    scheduleHighlight(currentPlayer, new Location(world, target.x, target.y, target.z), durationSeconds * 20);
                }
            }
        });
    }

    private static void scheduleHighlight(Player player, Location location, int durationTicks) {
        Scheduler.runTask(CoreProtect.getInstance(), () -> {
            if (!player.isOnline()) {
                return;
            }
            BlockData marker = Material.GLOWSTONE.createBlockData();
            Scheduler.runTask(CoreProtect.getInstance(), () -> player.sendBlockChange(location, marker), player);
            Scheduler.scheduleSyncDelayedTask(CoreProtect.getInstance(), () -> {
                BlockData current = location.getBlock().getBlockData();
                Scheduler.runTask(CoreProtect.getInstance(), () -> {
                    if (player.isOnline()) {
                        player.sendBlockChange(location, current);
                    }
                }, player);
            }, location, durationTicks);
        }, location);
    }

    public static final class Target {
        private final int worldId;
        private final int x;
        private final int y;
        private final int z;

        public Target(int worldId, int x, int y, int z) {
            this.worldId = worldId;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object object) {
            if (!(object instanceof Target)) {
                return false;
            }
            Target other = (Target) object;
            return worldId == other.worldId && x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = Integer.hashCode(worldId);
            result = 31 * result + Integer.hashCode(x);
            result = 31 * result + Integer.hashCode(y);
            return 31 * result + Integer.hashCode(z);
        }
    }
}
