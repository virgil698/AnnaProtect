package net.coreprotect.utility;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;

/**
 * Converts MiniMessage color and decoration syntax into the legacy component
 * pipeline used by the supported Bukkit and Spigot versions.
 */
public final class MiniMessageCompat {

    private static final Pattern SIMPLE_TAG = Pattern.compile(
            "(?<!\\\\)<(/?)([a-z_]+|#[0-9a-fA-F]{6}|(?:color|colour|c):(?:#?[0-9a-fA-F]{6}|[a-z_]+))>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GRADIENT_TAG = Pattern.compile(
            "(?is)(?<!\\\\)<gradient:([^>]+)>(.*?)</gradient>");
    private static final Pattern RAINBOW_TAG = Pattern.compile(
            "(?is)(?<!\\\\)<rainbow(?::([+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)))?>(.*?)</rainbow>");

    private MiniMessageCompat() {
        throw new IllegalStateException("Utility class");
    }

    public static String translate(String text) {
        if (text == null || text.indexOf('<') < 0) {
            return text;
        }

        String translated = translateSimpleTags(text);
        translated = expandGradients(translated);
        translated = expandRainbows(translated);
        return translated.replace("\\<", "<");
    }

    private static String translateSimpleTags(String text) {
        Matcher matcher = SIMPLE_TAG.matcher(text);
        StringBuilder result = new StringBuilder(text.length());
        Deque<FormatFrame> frames = new ArrayDeque<>();
        FormatState state = new FormatState();
        int offset = 0;

        while (matcher.find()) {
            result.append(text, offset, matcher.start());
            String rawTag = matcher.group(2).toLowerCase(Locale.ROOT);
            String tagCategory = category(rawTag);
            if (tagCategory == null) {
                result.append(matcher.group());
            }
            else if (!matcher.group(1).isEmpty()) {
                FormatState restored = restoreState(frames, tagCategory);
                if (restored != null) {
                    state = restored;
                    result.append(ChatColor.RESET).append(state.codes());
                }
                else if (!tagCategory.equals("newline")) {
                    state.reset();
                    result.append(ChatColor.RESET);
                }
            }
            else if (tagCategory.equals("newline")) {
                result.append('\n');
            }
            else if (tagCategory.equals("reset")) {
                frames.clear();
                state.reset();
                result.append(ChatColor.RESET);
            }
            else {
                FormatState previous = state.copy();
                String code = state.apply(rawTag, tagCategory);
                if (code == null) {
                    result.append(matcher.group());
                }
                else {
                    frames.push(new FormatFrame(tagCategory, previous));
                    result.append(code);
                }
            }
            offset = matcher.end();
        }
        result.append(text, offset, text.length());
        return result.toString();
    }

    private static FormatState restoreState(Deque<FormatFrame> frames, String category) {
        while (!frames.isEmpty()) {
            FormatFrame frame = frames.pop();
            if (frame.category.equals(category)) {
                return frame.previous;
            }
        }
        return null;
    }

    private static String category(String tag) {
        if (colorCode(tag) != null || tag.equals("color") || tag.equals("colour") || tag.equals("c")) {
            return "color";
        }
        switch (tag) {
            case "bold": case "b": return "bold";
            case "italic": case "em": case "i": return "italic";
            case "underlined": case "underline": case "u": return "underlined";
            case "strikethrough": case "st": return "strikethrough";
            case "obfuscated": case "obf": return "obfuscated";
            case "reset": return "reset";
            case "newline": return "newline";
            default: return null;
        }
    }

    private static String colorCode(String tag) {
        String color = tag;
        for (String prefix : new String[] { "color:", "colour:", "c:" }) {
            if (tag.startsWith(prefix)) {
                color = tag.substring(prefix.length());
                break;
            }
        }
        if (color.startsWith("#")) {
            return color.length() == 7 ? toLegacyHex(color.substring(1)) : null;
        }
        switch (color) {
            case "black": return ChatColor.BLACK.toString();
            case "dark_blue": return ChatColor.DARK_BLUE.toString();
            case "dark_green": return ChatColor.DARK_GREEN.toString();
            case "dark_aqua": return ChatColor.DARK_AQUA.toString();
            case "dark_red": return ChatColor.DARK_RED.toString();
            case "dark_purple": return ChatColor.DARK_PURPLE.toString();
            case "gold": return ChatColor.GOLD.toString();
            case "gray": case "grey": return ChatColor.GRAY.toString();
            case "dark_gray": case "dark_grey": return ChatColor.DARK_GRAY.toString();
            case "blue": return ChatColor.BLUE.toString();
            case "green": return ChatColor.GREEN.toString();
            case "aqua": return ChatColor.AQUA.toString();
            case "red": return ChatColor.RED.toString();
            case "light_purple": return ChatColor.LIGHT_PURPLE.toString();
            case "yellow": return ChatColor.YELLOW.toString();
            case "white": return ChatColor.WHITE.toString();
            default: return null;
        }
    }

    private static String expandGradients(String text) {
        Matcher matcher = GRADIENT_TAG.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            Gradient gradient = Gradient.parse(matcher.group(1));
            String replacement = gradient == null ? matcher.group() : colorize(matcher.group(2), gradient);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String expandRainbows(String text) {
        Matcher matcher = RAINBOW_TAG.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            double phase = parsePhase(matcher.group(1));
            String replacement = colorize(matcher.group(2), new Rainbow(phase));
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String colorize(String text, ColorSequence colors) {
        int visibleCharacters = countVisibleCharacters(text);
        if (visibleCharacters == 0) {
            return text;
        }

        StringBuilder result = new StringBuilder(text.length() + visibleCharacters * 14 + 2);
        LegacyDecorations decorations = new LegacyDecorations();
        int visibleIndex = 0;
        for (int i = 0; i < text.length();) {
            char current = text.charAt(i);
            if (current == ChatColor.COLOR_CHAR && i + 1 < text.length()) {
                int codeLength = legacyCodeLength(text, i);
                String code = text.substring(i, i + codeLength);
                result.append(code);
                decorations.consume(code);
                i += codeLength;
                continue;
            }
            if (current == '<') {
                int tagEnd = text.indexOf('>', i + 1);
                if (tagEnd >= 0) {
                    result.append(text, i, tagEnd + 1);
                    i = tagEnd + 1;
                    continue;
                }
            }

            int codePoint = text.codePointAt(i);
            double position = visibleCharacters == 1 ? 0.0 : visibleIndex / (visibleCharacters - 1.0);
            result.append(toLegacyHex(colors.at(position))).append(decorations.codes());
            result.appendCodePoint(codePoint);
            visibleIndex++;
            i += Character.charCount(codePoint);
        }
        return result.append(ChatColor.RESET).toString();
    }

    private static int countVisibleCharacters(String text) {
        int count = 0;
        for (int i = 0; i < text.length();) {
            if (text.charAt(i) == ChatColor.COLOR_CHAR && i + 1 < text.length()) {
                i += legacyCodeLength(text, i);
                continue;
            }
            if (text.charAt(i) == '<') {
                int tagEnd = text.indexOf('>', i + 1);
                if (tagEnd >= 0) {
                    i = tagEnd + 1;
                    continue;
                }
            }
            int codePoint = text.codePointAt(i);
            count++;
            i += Character.charCount(codePoint);
        }
        return count;
    }

    private static int legacyCodeLength(String text, int offset) {
        if (offset + 13 < text.length() && Character.toLowerCase(text.charAt(offset + 1)) == 'x') {
            for (int i = offset + 2; i <= offset + 12; i += 2) {
                if (text.charAt(i) != ChatColor.COLOR_CHAR) {
                    return 2;
                }
            }
            return 14;
        }
        return 2;
    }

    private static double parsePhase(String rawPhase) {
        if (rawPhase == null) {
            return 0.0;
        }
        try {
            return Double.parseDouble(rawPhase);
        }
        catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    private static Integer parseRgb(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("#") && normalized.length() == 7) {
            try {
                return Integer.parseInt(normalized.substring(1), 16);
            }
            catch (NumberFormatException ignored) {
                return null;
            }
        }
        switch (normalized) {
            case "black": return 0x000000;
            case "dark_blue": return 0x0000AA;
            case "dark_green": return 0x00AA00;
            case "dark_aqua": return 0x00AAAA;
            case "dark_red": return 0xAA0000;
            case "dark_purple": return 0xAA00AA;
            case "gold": return 0xFFAA00;
            case "gray": case "grey": return 0xAAAAAA;
            case "dark_gray": case "dark_grey": return 0x555555;
            case "blue": return 0x5555FF;
            case "green": return 0x55FF55;
            case "aqua": return 0x55FFFF;
            case "red": return 0xFF5555;
            case "light_purple": return 0xFF55FF;
            case "yellow": return 0xFFFF55;
            case "white": return 0xFFFFFF;
            default: return null;
        }
    }

    private static String toLegacyHex(int rgb) {
        return toLegacyHex(String.format(Locale.ROOT, "%06x", rgb & 0xFFFFFF));
    }

    private static String toLegacyHex(String hex) {
        if (hex.length() != 6) {
            return null;
        }
        StringBuilder result = new StringBuilder(14).append(ChatColor.COLOR_CHAR).append('x');
        for (int i = 0; i < hex.length(); i++) {
            result.append(ChatColor.COLOR_CHAR).append(hex.charAt(i));
        }
        return result.toString();
    }

    private interface ColorSequence {
        int at(double position);
    }

    private static final class Gradient implements ColorSequence {
        private final List<Integer> colors;
        private final double phase;

        private Gradient(List<Integer> colors, double phase) {
            this.colors = colors;
            this.phase = phase;
        }

        private static Gradient parse(String specification) {
            String[] parts = specification.split(":");
            List<Integer> colors = new ArrayList<>();
            double phase = 0.0;
            for (String part : parts) {
                Integer color = parseRgb(part);
                if (color != null) {
                    colors.add(color);
                }
                else if (colors.size() >= 2) {
                    try {
                        phase = Double.parseDouble(part);
                    }
                    catch (NumberFormatException ignored) {
                        return null;
                    }
                }
                else {
                    return null;
                }
            }
            return colors.size() >= 2 ? new Gradient(colors, phase) : null;
        }

        @Override
        public int at(double position) {
            double shifted = Math.max(0.0, Math.min(1.0, position + phase));
            double scaled = shifted * (colors.size() - 1);
            int startIndex = Math.min((int) scaled, colors.size() - 2);
            double ratio = scaled - startIndex;
            int start = colors.get(startIndex);
            int end = colors.get(startIndex + 1);
            int red = interpolate(start >> 16 & 0xFF, end >> 16 & 0xFF, ratio);
            int green = interpolate(start >> 8 & 0xFF, end >> 8 & 0xFF, ratio);
            int blue = interpolate(start & 0xFF, end & 0xFF, ratio);
            return red << 16 | green << 8 | blue;
        }

        private static int interpolate(int start, int end, double ratio) {
            return (int) Math.round(start + (end - start) * ratio);
        }
    }

    private static final class Rainbow implements ColorSequence {
        private final double phase;

        private Rainbow(double phase) {
            this.phase = phase;
        }

        @Override
        public int at(double position) {
            float hue = (float) ((position + phase) % 1.0);
            if (hue < 0) {
                hue += 1.0f;
            }
            return java.awt.Color.HSBtoRGB(hue, 1.0f, 1.0f) & 0xFFFFFF;
        }
    }

    private static final class FormatFrame {
        private final String category;
        private final FormatState previous;

        private FormatFrame(String category, FormatState previous) {
            this.category = category;
            this.previous = previous;
        }
    }

    private static final class FormatState {
        private String color;
        private boolean bold;
        private boolean italic;
        private boolean underlined;
        private boolean strikethrough;
        private boolean obfuscated;

        private FormatState copy() {
            FormatState copy = new FormatState();
            copy.color = color;
            copy.bold = bold;
            copy.italic = italic;
            copy.underlined = underlined;
            copy.strikethrough = strikethrough;
            copy.obfuscated = obfuscated;
            return copy;
        }

        private String apply(String tag, String category) {
            if (category.equals("color")) {
                color = colorCode(tag);
                return color == null ? null : color + decorationCodes();
            }
            switch (category) {
                case "bold": bold = true; return ChatColor.BOLD.toString();
                case "italic": italic = true; return ChatColor.ITALIC.toString();
                case "underlined": underlined = true; return ChatColor.UNDERLINE.toString();
                case "strikethrough": strikethrough = true; return ChatColor.STRIKETHROUGH.toString();
                case "obfuscated": obfuscated = true; return ChatColor.MAGIC.toString();
                default: return null;
            }
        }

        private String codes() {
            return (color == null ? "" : color) + decorationCodes();
        }

        private String decorationCodes() {
            StringBuilder result = new StringBuilder();
            if (obfuscated) result.append(ChatColor.MAGIC);
            if (bold) result.append(ChatColor.BOLD);
            if (strikethrough) result.append(ChatColor.STRIKETHROUGH);
            if (underlined) result.append(ChatColor.UNDERLINE);
            if (italic) result.append(ChatColor.ITALIC);
            return result.toString();
        }

        private void reset() {
            color = null;
            bold = false;
            italic = false;
            underlined = false;
            strikethrough = false;
            obfuscated = false;
        }
    }

    private static final class LegacyDecorations {
        private boolean bold;
        private boolean italic;
        private boolean underlined;
        private boolean strikethrough;
        private boolean obfuscated;

        private void consume(String code) {
            char value = Character.toLowerCase(code.charAt(1));
            if (value == 'l') bold = true;
            else if (value == 'o') italic = true;
            else if (value == 'n') underlined = true;
            else if (value == 'm') strikethrough = true;
            else if (value == 'k') obfuscated = true;
            else reset();
        }

        private String codes() {
            StringBuilder result = new StringBuilder();
            if (obfuscated) result.append(ChatColor.MAGIC);
            if (bold) result.append(ChatColor.BOLD);
            if (strikethrough) result.append(ChatColor.STRIKETHROUGH);
            if (underlined) result.append(ChatColor.UNDERLINE);
            if (italic) result.append(ChatColor.ITALIC);
            return result.toString();
        }

        private void reset() {
            bold = false;
            italic = false;
            underlined = false;
            strikethrough = false;
            obfuscated = false;
        }
    }
}
