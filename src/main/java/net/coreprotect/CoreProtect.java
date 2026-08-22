package net.coreprotect;

import java.io.File;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import net.coreprotect.config.ConfigHandler;
import net.coreprotect.language.Phrase;
import net.coreprotect.services.PluginInitializationService;
import net.coreprotect.services.ShutdownService;
import net.coreprotect.utility.Chat;

/**
 * Main class for the CoreProtect plugin
 */
public final class CoreProtect extends JavaPlugin {

    private static CoreProtect instance;
    /**
     * Get the instance of CoreProtect
     *
     * @return This CoreProtect instance
     */
    public static CoreProtect getInstance() {
        return instance;
    }

    private final CoreProtectAPI api = new CoreProtectAPI();

    /**
     * Get the CoreProtect API
     *
     * @return The CoreProtect API
     */
    public CoreProtectAPI getAPI() {
        return api;
    }

    @Override
    public void onEnable() {
        // Set plugin instance and data folder path
        instance = this;
        File dataFolder = this.getDataFolder();
        File parentFolder = dataFolder.getParentFile();
        File[] currentFiles = dataFolder.isDirectory() ? dataFolder.listFiles() : null;
        boolean currentFolderUnused = !dataFolder.exists() || (currentFiles != null && currentFiles.length == 0);
        if (currentFolderUnused && parentFolder != null) {
            File[] legacyFolders = { new File(parentFolder, "AnnaProtect"), new File(parentFolder, "CoreProtect") };
            for (File legacyFolder : legacyFolders) {
                if (legacyFolder.isDirectory()) {
                    dataFolder = legacyFolder;
                    break;
                }
            }
        }
        ConfigHandler.path = dataFolder.getPath() + File.separator;

        // Initialize plugin using the initialization service
        boolean initialized = PluginInitializationService.initializePlugin(this);

        // Disable plugin if initialization failed
        if (!initialized) {
            Chat.console(Phrase.build(Phrase.ENABLE_FAILED, ConfigHandler.EDITION_NAME));
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        ShutdownService.safeShutdown(this);
    }

    public boolean isAdvancedChestsEnabled() {
        Plugin advancedChests = getServer().getPluginManager().getPlugin("AdvancedChests");
        return advancedChests != null && advancedChests.isEnabled();
    }
}
