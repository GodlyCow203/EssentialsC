package net.godlycow.org.essc.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FormatUtil {

    private static final NavigableMap<Long, String> SUFFIXES = new TreeMap<>();
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("#.##");

    static {
        SUFFIXES.put(1_000L, "k");
        SUFFIXES.put(1_000_000L, "M");
        SUFFIXES.put(1_000_000_000L, "B");
        SUFFIXES.put(1_000_000_000_000L, "T");
        SUFFIXES.put(1_000_000_000_000_000L, "Q");
    }

    public static String formatNumber(double number) {
        return formatNumber((long) number);
    }

    public static String formatNumber(long number) {
        if (number == Long.MIN_VALUE) return formatNumber(Long.MIN_VALUE + 1);
        if (number < 0) return "-" + formatNumber(-number);
        if (number < 1000) return String.valueOf(number);

        Map.Entry<Long, String> entry = SUFFIXES.floorEntry(number);
        Long divideBy = entry.getKey();
        String suffix = entry.getValue();

        long truncated = number / (divideBy / 10);
        boolean hasDecimal = truncated < 100 && (truncated / 10d) != (truncated / 10);

        if (hasDecimal) {
            return DECIMAL_FORMAT.format(truncated / 10d) + suffix;
        } else {
            return (truncated / 10) + suffix;
        }
    }

    public static String formatNumberWithDecimals(double number) {
        if (number == Double.MIN_VALUE) return formatNumberWithDecimals(Double.MIN_VALUE + 1);
        if (number < 0) return "-" + formatNumberWithDecimals(-number);
        if (number < 1000) return DECIMAL_FORMAT.format(number);

        long longValue = (long) number;
        Map.Entry<Long, String> entry = SUFFIXES.floorEntry(longValue);

        if (entry == null) return DECIMAL_FORMAT.format(number);

        DecimalFormat compact = new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.US));
        compact.setRoundingMode(RoundingMode.DOWN);

        return compact.format(number / entry.getKey()) + entry.getValue();
    }

    public static String formatMoney(double number, String pattern) {
        return new DecimalFormat(pattern, new DecimalFormatSymbols(Locale.US)).format(number);
    }


    public static String formatCompact(double number) {
        if (Math.abs(number) < 1000) return DECIMAL_FORMAT.format(number);
        return formatNumberWithDecimals(number);
    }

    //reverse of formatNumber, so 1k, 1.5m, 2b, 1t, 1q work as amounts (case doesnt matter)
    public static BigDecimal parseAmount(String input) throws NumberFormatException {
        if (input == null) {
            throw new NumberFormatException("null :)");
        }

        Matcher m = Pattern.compile("([+-]?)(\\d{1,15})(?:\\.(\\d{1,10}))?([a-z]?)").matcher(input.trim().toLowerCase(Locale.ROOT));

        if (!m.matches()){
            throw new NumberFormatException(input);
        }

        BigDecimal value = new BigDecimal(m.group(1) + m.group(2) + (m.group(3) != null ? "." + m.group(3) : ""));

        if (m.group(4).isEmpty()) {
            return value;
        }

        for (Map.Entry<Long, String> entry : SUFFIXES.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(m.group(4))) {
                return value.multiply(BigDecimal.valueOf(entry.getKey()));
            }
        }

        throw new NumberFormatException(input);
    }
}
