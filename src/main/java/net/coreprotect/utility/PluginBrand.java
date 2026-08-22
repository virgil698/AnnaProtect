package net.coreprotect.utility;

import java.util.Arrays;
import java.util.List;

/**
 * User-facing plugin branding. Internal packages, API types, permissions, and
 * database identifiers intentionally keep their CoreProtect names for
 * compatibility.
 */
public final class PluginBrand {

    public static final String NAME = "NekoProtect";
    private static final String GRADIENT = "<gradient:#38BDF8:#8B5CF6>";
    private static final String GRADIENT_END = "</gradient>";
    private static final String DIVIDER = "--------------------------------------------------";
    private static final String UPSTREAM_NAME_TOKEN = "\u0000nekoprotect-upstream-name\u0000";

    private PluginBrand() {
        throw new IllegalStateException("Utility class");
    }

    public static String replaceDisplayName(String text) {
        return text == null ? null : text.replace("CoreProtect", NAME).replace("AnnaProtect", NAME).replace(UPSTREAM_NAME_TOKEN, "CoreProtect");
    }

    public static String upstreamName() {
        return UPSTREAM_NAME_TOKEN;
    }

    /** CMI-inspired lifecycle block rendered through the MiniMessage compatibility layer. */
    public static List<String> startupBanner(String version, String database) {
        return Arrays.asList(
                divider(),
                title(version),
                detail("项目", "基于 " + upstreamName() + " 的魔改优化版"),
                detail("数据存储", database),
                detail("作者", "Anna, Virgil"),
                detail("状态", "已成功启用"),
                divider());
    }

    public static List<String> shutdownBanner(String version) {
        return Arrays.asList(
                divider(),
                title(version),
                detail("项目", "基于 " + upstreamName() + " 的魔改优化版"),
                detail("作者", "Anna, Virgil"),
                detail("状态", "数据已保存，插件已安全关闭"),
                divider());
    }

    private static String divider() {
        return GRADIENT + DIVIDER + GRADIENT_END;
    }

    private static String title(String version) {
        return GRADIENT + "<bold>" + NAME + "</bold>" + GRADIENT_END + " <gray>v" + version + "</gray>";
    }

    private static String detail(String label, String value) {
        return GRADIENT + "| " + label + GRADIENT_END + " <gray>: " + value + "</gray>";
    }

    public static String consoleMessage(String message) {
        return GRADIENT + "[" + NAME + "]" + GRADIENT_END + " " + message;
    }
}
