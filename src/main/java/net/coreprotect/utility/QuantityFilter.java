package net.coreprotect.utility;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validated numeric filter for item/container lookup amounts. */
public final class QuantityFilter {

    private static final Pattern PATTERN = Pattern.compile("qty:(>=|<=|>|<|=)([0-9]+)", Pattern.CASE_INSENSITIVE);

    private final String operator;
    private final int value;

    private QuantityFilter(String operator, int value) {
        this.operator = operator;
        this.value = value;
    }

    public static ParseResult parse(String[] arguments) {
        QuantityFilter filter = null;
        boolean invalid = false;
        List<String> remaining = new ArrayList<>();
        for (String argument : arguments) {
            if (!argument.toLowerCase(java.util.Locale.ROOT).startsWith("qty:")) {
                remaining.add(argument);
                continue;
            }
            Matcher matcher = PATTERN.matcher(argument);
            if (!matcher.matches()) {
                invalid = true;
                continue;
            }
            try {
                long parsed = Long.parseLong(matcher.group(2));
                if (parsed > Integer.MAX_VALUE) {
                    invalid = true;
                }
                else {
                    filter = new QuantityFilter(matcher.group(1), (int) parsed);
                }
            }
            catch (NumberFormatException exception) {
                invalid = true;
            }
        }
        return new ParseResult(filter, invalid, remaining.toArray(new String[0]));
    }

    public String toSql() {
        return "amount" + operator + value;
    }

    public static final class ParseResult {
        private final QuantityFilter filter;
        private final boolean invalid;
        private final String[] arguments;

        private ParseResult(QuantityFilter filter, boolean invalid, String[] arguments) {
            this.filter = filter;
            this.invalid = invalid;
            this.arguments = arguments;
        }

        public QuantityFilter getFilter() {
            return filter;
        }

        public boolean isInvalid() {
            return invalid;
        }

        public String[] getArguments() {
            return arguments;
        }
    }
}
