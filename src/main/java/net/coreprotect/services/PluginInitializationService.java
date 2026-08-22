package net.coreprotect.services;

import java.io.File;

import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;

import net.coreprotect.CoreProtect;
import net.coreprotect.command.CommandHandler;
import net.coreprotect.command.PurgeCommand;
import net.coreprotect.command.TabHandler;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.consumer.Consumer;
import net.coreprotect.language.Language;
import net.coreprotect.listener.ListenerHandler;
import net.coreprotect.integration.PlaceholderAPIHook;
import net.coreprotect.thread.CacheHandler;
import net.coreprotect.thread.LookupQueryExecutor;
import net.coreprotect.thread.NetworkHandler;
import net.coreprotect.thread.Scheduler;
import net.coreprotect.thread.TickTimeMonitor;
import net.coreprotect.utility.Chat;
import net.coreprotect.utility.Extensions;
import net.coreprotect.utility.EntitySpawnTracking;
import net.coreprotect.utility.ErrorReporter;
import net.coreprotect.utility.PluginBrand;

/**
 * Service responsible for plugin initialization tasks
 */
public class PluginInitializationService {

    private PluginInitializationService() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Initializes plugin components and configurations
     *
     * @param plugin
     *            The CoreProtect plugin instance
     * @return true if initialization was successful, false otherwise
     */
    public static boolean initializePlugin(CoreProtect plugin) {
        // Load language phrases
        Language.loadPhrases();

        // Perform version checks
        boolean start = VersionCheckService.performVersionChecks();
        if (!start) {
            return false;
        }

        try {
            // Initialize core components
            PurgeCommand.resetShutdownCancellation();
            Consumer.initialize();

            // Register commands
            registerCommands(plugin);

            // Ensure data directory exists
            createDataDirectory();

            // Initialize configuration
            start = ConfigHandler.performInitialization(true);
            if (start) {
                LookupQueryExecutor.initialize();
                PlaceholderAPIHook.register(plugin);
                new ListenerHandler(plugin);
            }
        }
        catch (Exception e) {
            ErrorReporter.report(e);
            return false;
        }

        if (start) {
            // Display startup messages
            displayStartupMessages(plugin);

            // Start background services
            startBackgroundServices(plugin);

            // Start metrics
            enableMetrics(plugin);
        }

        return start;
    }

    /**
     * Registers plugin commands
     *
     * @param plugin
     *            The CoreProtect plugin instance
     */
    private static void registerCommands(JavaPlugin plugin) {
        plugin.getCommand("coreprotect").setExecutor(CommandHandler.getInstance());
        plugin.getCommand("coreprotect").setTabCompleter(new TabHandler());
        plugin.getCommand("core").setExecutor(CommandHandler.getInstance());
        plugin.getCommand("core").setTabCompleter(new TabHandler());
        plugin.getCommand("co").setExecutor(CommandHandler.getInstance());
        plugin.getCommand("co").setTabCompleter(new TabHandler());
    }

    /**
     * Creates the plugin data directory if it doesn't exist
     */
    private static void createDataDirectory() {
        boolean exists = (new File(ConfigHandler.path)).exists();
        if (!exists) {
            new File(ConfigHandler.path).mkdir();
        }
    }

    /**
     * Displays startup messages in the console
     *
     * @param plugin
     *            The CoreProtect plugin instance
     */
    private static void displayStartupMessages(JavaPlugin plugin) {
        PluginDescriptionFile pluginDescription = plugin.getDescription();
        for (String line : PluginBrand.startupBanner(pluginDescription.getVersion(), ConfigHandler.databaseType.getDisplayName())) {
            Chat.sendConsoleMessage(PluginBrand.consoleMessage(line));
        }
    }

    /**
     * Starts background services
     *
     * @param plugin
     *            The CoreProtect plugin instance
     */
    private static void startBackgroundServices(CoreProtect plugin) {
        // Start network handler
        Scheduler.scheduleSyncDelayedTask(plugin, () -> {
            try {
                Thread networkHandler = new Thread(new NetworkHandler(true, true));
                networkHandler.start();
            }
            catch (Exception e) {
                ErrorReporter.report(e);
            }
        }, 0);

        // Start tick time monitor (only used where native tick timings are unavailable)
        TickTimeMonitor.initialize(plugin);

        // Start cache cleanup thread
        Thread cacheCleanUpThread = new Thread(new CacheHandler());
        cacheCleanUpThread.start();

        Consumer.startConsumer();
        AutoPurgeService.start(plugin);
        EntitySpawnTracking.initializeLoadedEntities();
        Extensions.startBackgroundService();
    }

    /**
     * Enables metrics reporting
     *
     * @param plugin
     *            The CoreProtect plugin instance
     */
    private static void enableMetrics(JavaPlugin plugin) {
        try {
            new Metrics(plugin, 2876);
        }
        catch (Exception e) {
            // Failed to connect to bStats server or something else went wrong
        }
    }
}
