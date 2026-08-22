package net.coreprotect.command.parser;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the inactivity threshold used by the dedicated last-login lookup. */
public final class InactiveTimeParser {

    private static final Pattern TIME_PART = Pattern.compile("(\\d+(?:\\.\\d+)?)(mo|y|w|d|h|m|s)");

    private InactiveTimeParser() {
        throw new IllegalStateException("Utility class");
    }

    public static ParseResult parse(String[] arguments) {
        boolean specified = false;
        boolean invalid = false;
        boolean next = false;
        long seconds = 0;
        String input = "";

        for (int index = 1; index < arguments.length; index++) {
            String argument = normalize(arguments[index]);
            if (argument.equals("inactive:")) {
                next = true;
                continue;
            }

            if (next || argument.startsWith("inactive:")) {
                String value = next ? argument : argument.substring("inactive:".length());
                next = false;
                if (specified) {
                    invalid = true;
                    continue;
                }

                specified = true;
                input = value;
                seconds = parseSeconds(value);
                if (seconds <= 0) {
                    invalid = true;
                }
            }
        }

        if (next) {
            invalid = true;
        }
        return new ParseResult(specified, invalid, seconds, input);
    }

    private static String normalize(String argument) {
        return argument.trim().toLowerCase(Locale.ROOT).replace("\\", "").replace("'", "");
    }

    private static long parseSeconds(String input) {
        if (input.isEmpty()) {
            return 0;
        }

        Matcher matcher = TIME_PART.matcher(input);
        BigDecimal total = BigDecimal.ZERO;
        int offset = 0;
        while (matcher.find()) {
            if (matcher.start() != offset) {
                return 0;
            }
            offset = matcher.end();

            BigDecimal multiplier;
            switch (matcher.group(2)) {
                case "y":
                    multiplier = BigDecimal.valueOf(31_536_000L);
                    break;
                case "mo":
                    multiplier = BigDecimal.valueOf(2_592_000L);
                    break;
                case "w":
                    multiplier = BigDecimal.valueOf(604_800L);
                    break;
                case "d":
                    multiplier = BigDecimal.valueOf(86_400L);
                    break;
                case "h":
                    multiplier = BigDecimal.valueOf(3_600L);
                    break;
                case "m":
                    multiplier = BigDecimal.valueOf(60L);
                    break;
                case "s":
                    multiplier = BigDecimal.ONE;
                    break;
                default:
                    return 0;
            }
            total = total.add(new BigDecimal(matcher.group(1)).multiply(multiplier));
        }

        if (offset != input.length() || total.signum() <= 0 || total.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0) {
            return 0;
        }
        return total.longValue();
    }

    public static final class ParseResult {

        private final boolean specified;
        private final boolean invalid;
        private final long seconds;
        private final String input;

        private ParseResult(boolean specified, boolean invalid, long seconds, String input) {
            this.specified = specified;
            this.invalid = invalid;
            this.seconds = seconds;
            this.input = input;
        }

        public boolean isSpecified() {
            return specified;
        }

        public boolean isInvalid() {
            return invalid;
        }

        public long getSeconds() {
            return seconds;
        }

        public String getInput() {
            return input;
        }
    }
}
