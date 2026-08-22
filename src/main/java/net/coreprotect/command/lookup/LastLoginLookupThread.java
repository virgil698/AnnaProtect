package net.coreprotect.command.lookup;

import java.sql.Connection;
import java.util.Locale;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

import net.coreprotect.config.Config;
import net.coreprotect.database.Database;
import net.coreprotect.database.lookup.LastLoginLookup;
import net.coreprotect.database.lookup.LastLoginLookup.LastLoginPage;
import net.coreprotect.database.lookup.LastLoginLookup.LastLoginRow;
import net.coreprotect.language.Phrase;
import net.coreprotect.language.Selector;
import net.coreprotect.model.lookup.LastLoginLookupRequest;
import net.coreprotect.utility.Chat;
import net.coreprotect.utility.ChatUtils;
import net.coreprotect.utility.Color;
import net.coreprotect.utility.ErrorReporter;
import net.coreprotect.utility.PluginBrand;

/** Outputs a paged list of players whose newest recorded login is before a cutoff. */
public final class LastLoginLookupThread implements Runnable {

    private final CommandSender player;
    private final Command command;
    private final LastLoginLookupRequest request;
    private final int page;

    public LastLoginLookupThread(CommandSender player, Command command, LastLoginLookupRequest request, int page) {
        this.player = player;
        this.command = command;
        this.request = request;
        this.page = page;
    }

    @Override
    public void run() {
        try (Connection connection = Database.getConnection(true)) {
            if (connection == null) {
                Chat.sendMessage(player, Color.DARK_AQUA + PluginBrand.NAME + Color.WHITE + " - " + Phrase.build(Phrase.DATABASE_BUSY));
                return;
            }

            int offset = Math.multiplyExact(page - 1, request.getDisplayResults());
            LastLoginPage results = LastLoginLookup.lookup(connection, request.getUsers(), request.getCutoffTime(), request.getDisplayResults(), offset);
            if (results.getTotalRows() == 0) {
                Chat.sendMessage(player, Color.DARK_AQUA + PluginBrand.NAME + Color.WHITE + " - " + Phrase.build(Phrase.NO_RESULTS));
                return;
            }
            if (results.getRows().isEmpty()) {
                Chat.sendMessage(player, Color.DARK_AQUA + PluginBrand.NAME + Color.WHITE + " - " + Phrase.build(Phrase.NO_RESULTS_PAGE));
                return;
            }

            String title = isChinese() ? "最后登录" : "Last Login";
            String inactiveLabel = isChinese() ? "未登录至少 " : "Inactive at least ";
            String rowsFound = Phrase.build(Phrase.LOOKUP_ROWS_FOUND, Long.toString(results.getTotalRows()), results.getTotalRows() == 1 ? Selector.FIRST : Selector.SECOND);
            Chat.sendComponent(player, Color.WHITE + "----- " + Color.DARK_AQUA + PluginBrand.NAME + Color.WHITE + " | " + Color.DARK_AQUA + title + Color.WHITE + " (" + inactiveLabel + request.getInactiveInput() + ") | " + Color.DARK_AQUA + rowsFound + Color.WHITE + " -----");

            long now = System.currentTimeMillis() / 1000L;
            for (LastLoginRow row : results.getRows()) {
                String username = ChatUtils.createCopyNameComponent(Color.DARK_AQUA + row.getUsername(), row.getUsername());
                if (row.getLastLogin() <= 0) {
                    String noRecord = isChinese() ? " 未找到登录记录。" : " has no recorded login.";
                    Chat.sendComponent(player, username + Color.WHITE + noRecord);
                }
                else {
                    String lastLogin = isChinese() ? " 最后登录于 " : " last logged in ";
                    Chat.sendComponent(player, username + Color.WHITE + lastLogin + ChatUtils.getTimeSince(row.getLastLogin(), now, true) + Color.WHITE + ".");
                }
            }

            int totalPages = (int) Math.min(Integer.MAX_VALUE, Math.ceil(results.getTotalRows() / (double) request.getDisplayResults()));
            if (totalPages > 1) {
                Chat.sendComponent(player, ChatUtils.getPageNavigation(command.getName(), page, totalPages));
            }
        }
        catch (ArithmeticException exception) {
            Chat.sendMessage(player, Color.DARK_AQUA + PluginBrand.NAME + Color.WHITE + " - " + Phrase.build(Phrase.NO_RESULTS_PAGE));
        }
        catch (Exception exception) {
            ErrorReporter.report(exception);
        }
    }

    private static boolean isChinese() {
        String language = Config.getGlobal().LANGUAGE;
        return language != null && language.toLowerCase(Locale.ROOT).startsWith("zh");
    }
}
