package net.coreprotect.thread;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.bukkit.command.CommandSender;

import net.coreprotect.config.Config;
import net.coreprotect.config.ConfigHandler;
import net.coreprotect.language.Phrase;
import net.coreprotect.utility.Chat;
import net.coreprotect.utility.Color;

/**
 * Bounds concurrent database lookups so a burst of commands cannot create an
 * unbounded number of database connections or Java threads.
 */
public final class LookupQueryExecutor {

    private static final AtomicInteger THREAD_COUNTER = new AtomicInteger();
    private static final Object EXECUTOR_LOCK = new Object();
    private static final Object THROTTLE_LOCK = new Object();
    private static volatile ThreadPoolExecutor executor;

    private LookupQueryExecutor() {
        throw new IllegalStateException("Utility class");
    }

    public static void initialize() {
        Config config = Config.getGlobal();
        ThreadPoolExecutor replacement = createExecutor(config.LOOKUP_MAX_THREADS, config.LOOKUP_QUEUE_SIZE);
        synchronized (EXECUTOR_LOCK) {
            ThreadPoolExecutor previous = executor;
            executor = replacement;
            if (previous != null) {
                previous.shutdown();
            }
        }
    }

    public static void shutdown() {
        synchronized (EXECUTOR_LOCK) {
            if (executor != null) {
                executor.shutdownNow();
                executor = null;
            }
        }
    }

    public static boolean submit(CommandSender sender, Runnable query) {
        ThreadPoolExecutor current = executor;
        if (current == null || current.isShutdown()) {
            sendBusyMessage(sender);
            return false;
        }

        if (!reserveLookup(sender)) {
            sendBusyMessage(sender);
            return false;
        }
        try {
            current.execute(() -> {
                try {
                    LookupResultDispatcher.runLookup(sender, query);
                }
                finally {
                    releaseLookup(sender);
                }
            });
            return true;
        }
        catch (RejectedExecutionException e) {
            releaseLookup(sender);
            sendBusyMessage(sender);
            return false;
        }
    }

    /** Submits a non-interactive read that must share the configured lookup cap. */
    public static boolean submitBackground(Runnable query) {
        ThreadPoolExecutor current = executor;
        if (current == null || current.isShutdown()) {
            return false;
        }
        try {
            current.execute(query);
            return true;
        }
        catch (RejectedExecutionException ignored) {
            return false;
        }
    }

    static ThreadPoolExecutor createExecutor(int configuredThreads, int configuredQueueSize) {
        int threadCount = Math.max(1, configuredThreads);
        int queueSize = Math.max(1, configuredQueueSize);
        return new ThreadPoolExecutor(threadCount, threadCount, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(queueSize), new LookupThreadFactory(), new ThreadPoolExecutor.AbortPolicy());
    }

    public static boolean isCurrentLookupTask(CommandSender sender) {
        return LookupResultDispatcher.isLookupResult(sender);
    }

    private static boolean reserveLookup(CommandSender sender) {
        synchronized (THROTTLE_LOCK) {
            Object[] throttle = ConfigHandler.lookupThrottle.get(sender.getName());
            long now = System.currentTimeMillis();
            if (throttle != null && ((boolean) throttle[0] || now - (long) throttle[1] < 100L)) {
                return false;
            }
            ConfigHandler.lookupThrottle.put(sender.getName(), new Object[] { true, now });
            return true;
        }
    }

    private static void releaseLookup(CommandSender sender) {
        synchronized (THROTTLE_LOCK) {
            ConfigHandler.lookupThrottle.put(sender.getName(), new Object[] { false, System.currentTimeMillis() });
        }
    }

    private static void sendBusyMessage(CommandSender sender) {
        LookupResultDispatcher.dispatch(sender, () -> Chat.sendMessage(sender, Color.DARK_AQUA + "CoreProtect " + Color.WHITE + "- " + Phrase.build(Phrase.DATABASE_BUSY)));
    }

    private static final class LookupThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "NekoProtect Lookup " + THREAD_COUNTER.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}
