package net.coreprotect.utility;

import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

import net.coreprotect.platform.spigot.SpigotAdapter;
import net.coreprotect.thread.LookupResultDispatcher;

public final class Chat {

    public static final String COMPONENT_TAG_OPEN = "<COMPONENT>";
    public static final String COMPONENT_TAG_CLOSE = "</COMPONENT>";
    public static final String COMPONENT_COMMAND = "COMMAND";
    public static final String COMPONENT_POPUP = "POPUP";
    public static final String COMPONENT_ITEM = "ITEM";
    public static final String COMPONENT_COPY = "COPY";
    public static final String COMPONENT_PIPE = "<PIPE/>";
    public static final String TRANSLATION_TAG_OPEN = "\u0002";
    public static final String TRANSLATION_TAG_CLOSE = "\u0003";

    private Chat() {
        throw new IllegalStateException("Utility class");
    }

    public static String translateColorCodes(String text) {
        if (text == null) {
            return null;
        }
        text = PluginBrand.replaceDisplayName(text);
        text = MiniMessageCompat.translate(text);
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public static String translatable(String key, String fallback) {
        if (key == null || key.isEmpty()) {
            return fallback;
        }
        return TRANSLATION_TAG_OPEN + key + "|" + fallback + TRANSLATION_TAG_CLOSE;
    }

    public static String flattenTranslations(String text) {
        if (text == null || text.indexOf(TRANSLATION_TAG_OPEN) < 0) {
            return text;
        }
        StringBuilder result = new StringBuilder();
        int offset = 0;
        while (offset < text.length()) {
            int start = text.indexOf(TRANSLATION_TAG_OPEN, offset);
            if (start < 0) {
                result.append(text, offset, text.length());
                break;
            }
            result.append(text, offset, start);
            int end = text.indexOf(TRANSLATION_TAG_CLOSE, start + 1);
            if (end < 0) {
                result.append(text, start, text.length());
                break;
            }
            String data = text.substring(start + TRANSLATION_TAG_OPEN.length(), end);
            int separator = data.indexOf('|');
            result.append(separator < 0 ? data : data.substring(separator + 1));
            offset = end + TRANSLATION_TAG_CLOSE.length();
        }
        return result.toString();
    }

    public static void sendComponent(CommandSender sender, String string, String bypass) {
        if (LookupResultDispatcher.isLookupResult(sender)) {
            LookupResultDispatcher.dispatch(sender, () -> sendComponentNow(sender, string, bypass));
            return;
        }
        sendComponentNow(sender, string, bypass);
    }

    private static void sendComponentNow(CommandSender sender, String string, String bypass) {
        string = translateColorCodes(string);
        SpigotAdapter.ADAPTER.sendComponent(sender, string, bypass);
    }

    public static void sendComponent(CommandSender sender, String string) {
        sendComponent(sender, string, null);
    }

    public static void sendMessage(CommandSender sender, String message) {
        if (LookupResultDispatcher.isLookupResult(sender)) {
            LookupResultDispatcher.dispatch(sender, () -> sendMessageNow(sender, message));
            return;
        }
        sendMessageNow(sender, message);
    }

    private static void sendMessageNow(CommandSender sender, String message) {
        message = translateColorCodes(message);
        if (sender instanceof ConsoleCommandSender) {
            message = message.replace(Color.DARK_AQUA, ChatColor.DARK_AQUA.toString());
        }

        sender.sendMessage(message);
    }

    public static void sendConsoleMessage(String string) {
        string = translateColorCodes(string);
        Bukkit.getServer().getConsoleSender().sendMessage(string);
    }

    public static void console(String string) {
        string = translateColorCodes(string);
        if (string.startsWith("-") || string.startsWith("[")) {
            Bukkit.getLogger().log(Level.INFO, string);
        }
        else {
            Bukkit.getLogger().log(Level.INFO, "[" + PluginBrand.NAME + "] " + string);
        }
    }

    public static void sendGlobalMessage(CommandSender user, String string) {
        string = translateColorCodes(string);
        if (user instanceof ConsoleCommandSender) {
            sendMessage(user, Color.DARK_AQUA + "[" + PluginBrand.NAME + "] " + Color.WHITE + string);
            return;
        }

        Server server = Bukkit.getServer();
        server.getConsoleSender().sendMessage("[" + PluginBrand.NAME + "] " + string);
        for (Player player : server.getOnlinePlayers()) {
            if (player.isOp() && !player.getName().equals(user.getName())) {
                sendMessage(player, Color.DARK_AQUA + PluginBrand.NAME + " " + Color.WHITE + "- " + string);
            }
        }
        if (user instanceof Player) {
            if (((Player) user).isOnline()) {
                sendMessage(user, Color.DARK_AQUA + PluginBrand.NAME + " " + Color.WHITE + "- " + string);
            }
        }
    }

}
