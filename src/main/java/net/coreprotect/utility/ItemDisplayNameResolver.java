package net.coreprotect.utility;

import java.lang.reflect.Method;
import java.util.Locale;

import org.bukkit.Material;

import net.coreprotect.config.Config;

/** Builds client-translated vanilla item names with a readable fallback. */
public final class ItemDisplayNameResolver {

    private ItemDisplayNameResolver() {
        throw new IllegalStateException("Utility class");
    }

    public static String fallback(Material material) {
        if (material == null) {
            return "unknown";
        }
        return StringUtils.capitalize(material.name().toLowerCase(Locale.ROOT).replace('_', ' '), true);
    }

    public static String component(Material material) {
        return component(material, isBlock(material));
    }

    /**
     * Uses the bundled server-side Chinese names when configured, otherwise
     * retains the client translation component used by other locales.
     */
    public static String display(Material material) {
        return display(material, Config.getGlobal().LANGUAGE, isBlock(material));
    }

    static String component(Material material, boolean block) {
        String fallback = fallback(material);
        return Chat.translatable(translationKey(material, block), fallback);
    }

    static String display(Material material, String language, boolean block) {
        String translationKey = translationKey(material, block);
        String serverName = ServerItemNameResolver.resolve(language, translationKey);
        if (serverName == null && translationKey != null && translationKey.startsWith("item.")) {
            serverName = ServerItemNameResolver.resolve(language, "block." + translationKey.substring("item.".length()));
        }
        return serverName == null ? Chat.translatable(translationKey, fallback(material)) : serverName;
    }

    private static String translationKey(Material material, boolean block) {
        if (material == null) {
            return null;
        }
        String namespace = "minecraft";
        String key = material.name().toLowerCase(Locale.ROOT);
        try {
            namespace = material.getKey().getNamespace();
            key = material.getKey().getKey();
        }
        catch (Throwable ignored) {
        }

        if (block) {
            return "block." + namespace + "." + key;
        }

        String reflected = invokeTranslationKey(material, "translationKey");
        if (reflected == null) {
            reflected = invokeTranslationKey(material, "getTranslationKey");
        }
        if (reflected != null && !reflected.isEmpty()) {
            return reflected;
        }
        return "item." + namespace + "." + key;
    }

    private static boolean isBlock(Material material) {
        if (material == null) {
            return false;
        }
        try {
            return material.isBlock();
        }
        catch (Throwable ignored) {
            // Paper registries are unavailable to standalone tools and unit tests.
            return false;
        }
    }

    private static String invokeTranslationKey(Material material, String methodName) {
        try {
            Method method = material.getClass().getMethod(methodName);
            Object value = method.invoke(material);
            return value instanceof String ? (String) value : null;
        }
        catch (Throwable ignored) {
            return null;
        }
    }
}
