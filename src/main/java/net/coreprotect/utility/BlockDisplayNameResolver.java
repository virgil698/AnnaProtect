package net.coreprotect.utility;

import java.lang.reflect.Method;
import java.util.Locale;

import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;

import net.coreprotect.config.Config;

/** Produces readable, server-localized names for logged block states. */
public final class BlockDisplayNameResolver {

    private BlockDisplayNameResolver() {
        throw new IllegalStateException("Utility class");
    }

    public static String fallback(Material material, int data) {
        if (material == Material.SPAWNER) {
            return fallbackSpawner(EntityUtils.getSpawnerType(data));
        }
        return ItemDisplayNameResolver.fallback(material);
    }

    public static String display(Material material, int data) {
        return display(material, data, Config.getGlobal().LANGUAGE);
    }

    public static String display(Material material, int data, String language) {
        if (material == Material.SPAWNER) {
            return displaySpawner(EntityUtils.getSpawnerType(data), language);
        }
        return ItemDisplayNameResolver.display(material, language, isBlock(material));
    }

    public static String display(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !(item.getItemMeta() instanceof BlockStateMeta)) {
            return null;
        }
        BlockState blockState = ((BlockStateMeta) item.getItemMeta()).getBlockState();
        if (!(blockState instanceof CreatureSpawner)) {
            return null;
        }
        return displaySpawner(((CreatureSpawner) blockState).getSpawnedType(), Config.getGlobal().LANGUAGE);
    }

    private static String fallbackSpawner(EntityType entityType) {
        return fallbackEntity(entityType) + " " + ItemDisplayNameResolver.fallback(Material.SPAWNER);
    }

    private static String displaySpawner(EntityType entityType, String language) {
        String entityName = displayEntity(entityType, language);
        String spawnerName = ItemDisplayNameResolver.display(Material.SPAWNER, language, true);
        return entityName + nameSeparator(language) + spawnerName;
    }

    private static String fallbackEntity(EntityType entityType) {
        if (entityType == null || entityType == EntityType.UNKNOWN) {
            return "Pig";
        }
        return StringUtils.capitalize(entityType.name().toLowerCase(Locale.ROOT).replace('_', ' '), true);
    }

    private static String displayEntity(EntityType entityType, String language) {
        String translationKey = translationKey(entityType);
        String translated = ServerItemNameResolver.resolve(language, translationKey);
        return translated == null ? fallbackEntity(entityType) : translated;
    }

    private static String translationKey(EntityType entityType) {
        if (entityType == null || entityType == EntityType.UNKNOWN) {
            return "entity.minecraft.pig";
        }
        try {
            Method method = entityType.getClass().getMethod("translationKey");
            Object result = method.invoke(entityType);
            if (result instanceof String && !((String) result).isEmpty()) {
                return (String) result;
            }
        }
        catch (Throwable ignored) {
        }
        return "entity." + entityType.getKey().getNamespace() + "." + entityType.getKey().getKey();
    }

    private static boolean isBlock(Material material) {
        try {
            return material != null && material.isBlock();
        }
        catch (Throwable ignored) {
            return false;
        }
    }

    private static String nameSeparator(String language) {
        if (language == null) {
            return " ";
        }
        String normalized = language.replace('_', '-').toLowerCase(Locale.ROOT);
        return normalized.equals("zh-cn") || normalized.equals("zh-hans") ? "" : " ";
    }
}
