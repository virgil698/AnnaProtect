package net.coreprotect.thread;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.coreprotect.CoreProtect;
import net.coreprotect.config.ConfigHandler;

/**
 * Marks work submitted by the lookup executor and returns its player-facing
 * output to the owning Folia region.
 */
public final class LookupResultDispatcher {

    private static final ThreadLocal<CommandSender> ACTIVE_LOOKUP_SENDER = new ThreadLocal<>();

    private LookupResultDispatcher() {
        throw new IllegalStateException("Utility class");
    }

    public static void runLookup(CommandSender sender, Runnable task) {
        ACTIVE_LOOKUP_SENDER.set(sender);
        try {
            task.run();
        }
        finally {
            ACTIVE_LOOKUP_SENDER.remove();
        }
    }

    public static boolean isLookupResult(CommandSender sender) {
        return sender != null && ACTIVE_LOOKUP_SENDER.get() == sender;
    }

    public static void dispatch(CommandSender sender, Runnable callback) {
        if (!ConfigHandler.isFolia || !(sender instanceof Player)) {
            callback.run();
            return;
        }

        CoreProtect plugin = CoreProtect.getInstance();
        if (plugin != null) {
            Scheduler.runTask(plugin, callback, sender);
        }
    }
}
