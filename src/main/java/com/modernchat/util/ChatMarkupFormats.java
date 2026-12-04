package com.modernchat.util;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The number formats of the game's text markup, as in {@code <int_0:spacer>}. Mirrors the
 * client's English formatter (RuneLite clients run in English):
 * <ul>
 *   <li>{@code spacer}: digit grouping, "1,234,567". Numbers under four digits stay as-is.</li>
 *   <li>{@code spacer_N}, {@code decimal_N}: the last N digits are decimals, with or without
 *       grouping. Trailing zero decimals are dropped unless the format ends in {@code _z}.</li>
 *   <li>{@code percent}, {@code percent_N}: as a percentage, N digits being decimals.</li>
 *   <li>{@code scale_D[_N]}: numbers over D digits shortened with K, M, B, T, Qa or Qi and N
 *       decimals, "1.2M".</li>
 *   <li>{@code zeropad_N}: padded with zeros to N digits.</li>
 *   <li>{@code date}: a day number counted from 27 Feb 2002, "2-Dec-2026".</li>
 *   <li>{@code time_UNIT_STYLE[_LARGEST[_ms]]}: a duration in game ticks (c), seconds (s),
 *       minutes (m) or milliseconds; as a clock (n), in words (w), in words without seconds
 *       (wm), or as a time of day (clk). LARGEST is the largest unit (d, h or m); dt and ht
 *       also cap the words at two units.</li>
 * </ul>
 * Any other format prints the plain number.
 */
final class ChatMarkupFormats {

    private static final char GROUP_SEPARATOR = ',';
    private static final char DECIMAL_SEPARATOR = '.';
    private static final int GROUP_SIZE = 3;
    private static final int MIN_GROUPED_LENGTH = 4;
    private static final String PERCENT = "%";
    private static final String KEEP_ZEROS = "_z";

    private static final String[] SCALE_SUFFIXES = {"K", "M", "B", "T", "Qa", "Qi"};
    private static final long[] SCALE_UNITS = {
        1_000L, 1_000_000L, 1_000_000_000L, 1_000_000_000_000L, 1_000_000_000_000_000L, 1_000_000_000_000_000_000L
    };

    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    /** Epoch day of the game's day 0, 27 Feb 2002. */
    private static final long DAY_ZERO = 11745L;
    private static final long LAST_DAY = 364868L;

    private static final long TICK_MILLIS = 600L;

    private ChatMarkupFormats() {
    }

    static String format(long value, String format) {
        String f = format.toLowerCase(Locale.ROOT);

        if (f.equals("spacer")) return number(value, 0, true, true);
        if (f.equals("percent")) return number(value, 0, false, true) + PERCENT;
        if (f.equals("date")) return date(value);

        if (f.startsWith("spacer_")) {
            Precision p = Precision.parse(f.substring("spacer_".length()));
            return number(value, p.digits, true, p.trimZeros);
        }
        if (f.startsWith("decimal_")) {
            Precision p = Precision.parse(f.substring("decimal_".length()));
            return number(value, p.digits, false, p.trimZeros);
        }
        if (f.startsWith("scale_")) {
            String spec = f.substring("scale_".length());
            boolean trimZeros = !spec.endsWith(KEEP_ZEROS);
            if (!trimZeros) spec = spec.substring(0, spec.length() - KEEP_ZEROS.length());

            String[] parts = spec.split("_");
            int maxDigits = Integer.parseInt(parts[0]);
            int decimals = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return scale(value, maxDigits, decimals, trimZeros);
        }
        if (f.startsWith("percent_")) {
            Precision p = Precision.parse(f.substring("percent_".length()));
            return number(value, p.digits, false, p.trimZeros) + PERCENT;
        }
        if (f.startsWith("zeropad_")) {
            int width = Integer.parseInt(f.substring("zeropad_".length()));
            // "%00d" is not a valid format, and a width of 0 pads nothing anyway
            return value >= 0L && width > 0 ? String.format(Locale.ROOT, "%0" + width + "d", value) : Long.toString(value);
        }
        if (f.startsWith("time_")) return time(value, f.substring("time_".length()));

        return Long.toString(value);
    }

    /**
     * Prints a number whose last {@code decimals} digits are decimals.
     *
     * @param group whether to group the whole part, "1,234"
     * @param trimZeros whether to drop trailing zero decimals (and the separator when all are)
     */
    static String number(long value, int decimals, boolean group, boolean trimZeros) {
        boolean negative = value < 0L;
        String digits = Long.toString(value);
        if (negative) digits = digits.substring(1);

        String whole = digits;
        String fraction = null;
        if (decimals > 0) {
            StringBuilder padded = new StringBuilder(digits);
            while (padded.length() <= decimals) padded.insert(0, '0');

            int split = padded.length() - decimals;
            whole = padded.substring(0, split);
            fraction = padded.substring(split);
            if (trimZeros) fraction = trimTrailingZeros(fraction);
        }

        if (group) whole = group(whole);

        StringBuilder out = new StringBuilder();
        if (negative) out.append('-');
        out.append(whole);
        if (fraction != null) out.append(DECIMAL_SEPARATOR).append(fraction);
        return out.toString();
    }

    private static String scale(long value, int maxDigits, int decimals, boolean trimZeros) {
        long magnitude = Math.abs(value);
        int digits = Long.toString(magnitude).length();
        if (digits <= maxDigits) return Long.toString(value);

        int steps = 0;
        while (digits > maxDigits) {
            steps++;
            digits -= GROUP_SIZE;
        }
        int index = Math.min(steps, SCALE_UNITS.length) - 1;
        long unit = SCALE_UNITS[index];

        int factor = 1;
        for (int i = 0; i < decimals; i++) factor *= 10;

        long scaled = magnitude;
        if (unit > factor) {
            scaled = magnitude / (unit / factor);
        } else if (unit < factor) {
            scaled = magnitude * (factor / unit);
        }

        return (value < 0L ? "-" : "") + number(scaled, decimals, false, trimZeros) + SCALE_SUFFIXES[index];
    }

    private static String date(long day) {
        if (day < 0L || day >= LAST_DAY) return "-";

        LocalDate date = LocalDate.ofEpochDay(DAY_ZERO + day);
        return date.getDayOfMonth() + "-" + MONTHS[date.getMonthValue() - 1] + "-" + date.getYear();
    }

    private static String time(long value, String spec) {
        String[] parts = spec.split("_");
        String unit = parts[0];
        String style = parts[1];

        long millis;
        switch (unit) {
            case "c": millis = value * TICK_MILLIS; break;
            case "s": millis = value * 1000L; break;
            case "m": millis = value * 60_000L; break;
            default: millis = value;
        }

        if (style.equals("clk")) return clock(millis);

        String largest = parts[2];
        boolean twoUnits = false;
        if (largest.equals("dt")) {
            largest = "d";
            twoUnits = true;
        } else if (largest.equals("ht")) {
            largest = "h";
            twoUnits = true;
        }
        boolean showMillis = parts.length > 3 && parts[3].equals("ms");

        if (style.equals("w")) {
            if ((unit.equals("s") || unit.equals("c")) && millis < 2000L) return "a moment";
            if (unit.equals("m") && millis <= 60_000L) return "a minute";
        }

        Duration d = Duration.of(millis, largest);
        switch (style) {
            case "n": return d.clock(largest, showMillis);
            case "w": return d.words(largest, false, twoUnits);
            case "wm": return d.words(largest, true, twoUnits);
            default: return Long.toString(value);
        }
    }

    /** Time of day, "HH:MM". */
    private static String clock(long millis) {
        long minuteOfDay = millis / 60_000L % 1440L;
        if (minuteOfDay < 0L) minuteOfDay += 1440L;
        return pad(minuteOfDay / 60L) + ":" + pad(minuteOfDay % 60L);
    }

    private static String group(String digits) {
        if (digits.length() < MIN_GROUPED_LENGTH) return digits;

        int first = digits.length() % GROUP_SIZE;
        if (first == 0) first = GROUP_SIZE;

        StringBuilder out = new StringBuilder(digits.length() + digits.length() / GROUP_SIZE);
        out.append(digits, 0, first);
        for (int i = first; i < digits.length(); i += GROUP_SIZE) {
            out.append(GROUP_SEPARATOR).append(digits, i, i + GROUP_SIZE);
        }
        return out.toString();
    }

    /** The digits without trailing zeros, or null when they are all zeros. */
    private static String trimTrailingZeros(String digits) {
        int end = digits.length();
        while (end > 0 && digits.charAt(end - 1) == '0') end--;
        return end == 0 ? null : digits.substring(0, end);
    }

    private static String pad(long value) {
        return value < 10L ? "0" + value : Long.toString(value);
    }

    /** Decimal digits of a format such as {@code spacer_2}, and whether it keeps zeros ({@code _z}). */
    private static final class Precision {
        final int digits;
        final boolean trimZeros;

        private Precision(int digits, boolean trimZeros) {
            this.digits = digits;
            this.trimZeros = trimZeros;
        }

        static Precision parse(String spec) {
            boolean trimZeros = !spec.endsWith(KEEP_ZEROS);
            if (!trimZeros) spec = spec.substring(0, spec.length() - KEEP_ZEROS.length());
            return new Precision(spec.isEmpty() ? 0 : Integer.parseInt(spec), trimZeros);
        }
    }

    /** A duration split into units, the largest unit taking the remainder. */
    private static final class Duration {
        long days;
        long hours;
        long minutes;
        long seconds;
        long millis;

        static Duration of(long totalMillis, String largest) {
            Duration d = new Duration();
            d.millis = totalMillis % 1000L;
            long totalSeconds = totalMillis / 1000L;
            long totalMinutes = totalSeconds / 60L;
            long totalHours = totalMinutes / 60L;
            switch (largest) {
                case "m":
                    d.minutes = totalMinutes;
                    d.seconds = totalSeconds % 60L;
                    break;
                case "h":
                    d.hours = totalHours;
                    d.minutes = totalMinutes % 60L;
                    d.seconds = totalSeconds % 60L;
                    break;
                case "d":
                    d.days = totalHours / 24L;
                    d.hours = totalHours % 24L;
                    d.minutes = totalMinutes % 60L;
                    d.seconds = totalSeconds % 60L;
                    break;
                default:
                    break;
            }
            return d;
        }

        /** "1:02:03", or "1:02:03.40" with hundredths. */
        String clock(String largest, boolean showMillis) {
            if (days < 0L || hours < 0L || minutes < 0L || seconds < 0L || millis < 0L) return "-";

            StringBuilder out = new StringBuilder();
            boolean started = false;
            if (largest.equals("d") && days > 0L) {
                out.append(days);
                started = true;
            }
            if (largest.equals("d") || largest.equals("h")) {
                if (started) {
                    out.append(':').append(pad(hours));
                } else if (hours > 0L) {
                    out.append(hours);
                    started = true;
                }
            }
            if (started) {
                out.append(':').append(pad(minutes));
            } else {
                out.append(minutes);
            }
            out.append(':').append(pad(seconds));
            if (showMillis) out.append('.').append(pad(millis / 10L));
            return out.toString();
        }

        /** "1 hour, 2 minutes, 3 seconds". */
        String words(String largest, boolean skipSeconds, boolean twoUnits) {
            List<String> parts = new ArrayList<>(4);
            if (largest.equals("d")) addUnit(parts, days, "day", "days");
            if (largest.equals("d") || largest.equals("h")) addUnit(parts, hours, "hour", "hours");
            addUnit(parts, minutes, "minute", "minutes");
            if (!skipSeconds) addUnit(parts, seconds, "second", "seconds");

            if (parts.isEmpty()) parts.add("0 minutes");
            if (twoUnits && parts.size() > 2) parts = parts.subList(0, 2);
            return String.join(", ", parts);
        }

        private static void addUnit(List<String> parts, long count, String one, String many) {
            if (count > 0L) parts.add(count + " " + (count == 1L ? one : many));
        }
    }
}
