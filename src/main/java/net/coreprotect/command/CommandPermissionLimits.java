package net.coreprotect.command;

import java.util.Locale;

import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * Optional, permission-plugin-friendly limits for expensive administrative
 * commands. No matching node means the server retains its existing behaviour.
 */
final class CommandPermissionLimits {

    private static final String[] ROOTS = { "coreprotect.", "nekoprotect.", "annaprotect." };

    private CommandPermissionLimits() {
        throw new IllegalStateException("Utility class");
    }

    static String validate(CommandSender sender, String operation, Integer[] radius, long timeSeconds, boolean global) {
        int radiusLimit = findLimit(sender, operation, "radius");
        if (radiusLimit >= 0 && radius != null && radius[0] > radiusLimit) {
            return "Permission limit: maximum radius is " + radiusLimit + ".";
        }

        long timeLimit = findLongLimit(sender, operation, "time");
        if (timeLimit >= 0L && timeSeconds > timeLimit) {
            return "Permission limit: maximum lookup time is " + timeLimit + " seconds.";
        }

        if (global && hasScopedLimit(sender, operation) && !hasPermission(sender, operation + ".global")) {
            return "You do not have permission to run a global " + operation + ".";
        }
        return null;
    }

    private static boolean hasScopedLimit(CommandSender sender, String operation) {
        for (PermissionAttachmentInfo permission : sender.getEffectivePermissions()) {
            if (!permission.getValue()) {
                continue;
            }
            String value = permission.getPermission().toLowerCase(Locale.ROOT);
            for (String root : ROOTS) {
                if (value.startsWith(root + operation + ".radius.") || value.startsWith(root + operation + ".time.")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasPermission(CommandSender sender, String suffix) {
        for (String root : ROOTS) {
            if (sender.hasPermission(root + suffix)) {
                return true;
            }
        }
        return false;
    }

    private static int findLimit(CommandSender sender, String operation, String limitName) {
        long value = findLongLimit(sender, operation, limitName);
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }

    private static long findLongLimit(CommandSender sender, String operation, String limitName) {
        long result = -1L;
        for (PermissionAttachmentInfo permission : sender.getEffectivePermissions()) {
            if (!permission.getValue()) {
                continue;
            }
            String value = permission.getPermission().toLowerCase(Locale.ROOT);
            for (String root : ROOTS) {
                String prefix = root + operation + "." + limitName + ".";
                if (!value.startsWith(prefix)) {
                    continue;
                }
                try {
                    long parsed = Long.parseLong(value.substring(prefix.length()));
                    if (parsed >= 0L) {
                        result = result < 0L ? parsed : Math.max(result, parsed);
                    }
                }
                catch (NumberFormatException ignored) {
                    // Wildcard and malformed nodes do not establish a numeric limit.
                }
            }
        }
        return result;
    }
}
