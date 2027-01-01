package com.whoopzh.module;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Disambiguates the Trends screen's one-letter period selector without translating the same
 * letters globally: "W" is week and "M" is month on Trends, while "W" is also the warm-up-set
 * abbreviation in Strength Trainer and "m" is a minute abbreviation elsewhere.
 *
 * <p>WHOOP's Compose UI does not expose the selector through resource ids, but every laid-out
 * label passes through StaticLayout. We remember that a Trends-specific feature has been seen
 * (the "6M" period option, a Trends date range, the "Average does not include today (...)"
 * footnote, or the Trend View title) and keep that state while the user switches metrics on the
 * same screen. A small rolling window was tried first and was not reliable: a metric switch
 * produces enough new labels to evict the marker before W/M are laid out again. The state is
 * cleared when a known non-Trends screen (Strength Trainer, shop, profile, etc.) is laid out.</p>
 *
 * <p>Generic words such as "Calories" and generic metric names are deliberately not used as
 * markers.</p>
 *
 * <p>This class is dependency-free (no Xposed or Android imports) so the disambiguation and
 * date rules can be exercised on a desktop JVM.</p>
 */
public final class TrendContext {
    private static boolean sWeekMode = false;
    private static boolean sMonthMode = false;
    private static final Pattern TREND_RANGE = Pattern.compile(
            "^(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) (\\d{1,2}) - "
                    + "(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) (\\d{1,2}), (\\d{2})$");
    private static final Pattern TREND_RANGE_YEARS = Pattern.compile(
            "(?i)^([A-Z]{3}) (\\d{1,2}), (\\d{2}) - ([A-Z]{3}) (\\d{1,2}), (\\d{2})$");
    private static final Pattern MONTH_DAY_TO = Pattern.compile(
            "(?i)^([A-Z]{3}) (\\d{1,2}) TO ([A-Z]{3}) (\\d{1,2})$");
    private static final Pattern AVG_TODAY = Pattern.compile(
            "^Average does not include today \\(([A-Z][a-z]{2}) (\\d{1,2})\\)$");
    private static final Pattern DAY_MONTH = Pattern.compile(
            "^(MON|TUE|WED|THU|FRI|SAT|SUN), "
                    + "(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) (\\d{1,2})$");
    private static final Pattern MONTH_ABBR = Pattern.compile(
            "^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)$");
    private static final Pattern MONTH_DAY_RANGE = Pattern.compile(
            "^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2}) - (\\d{1,2})$");

    private TrendContext() {
    }

    /** Clears the Trends state (used by tests and when a process reloads translations). */
    public static synchronized void reset() {
        sWeekMode = false;
        sMonthMode = false;
    }

    /**
     * Records one fully laid-out label. Only short labels can identify a screen; long paragraphs
     * are ignored so that article text cannot accidentally clear the state.
     */
    public static synchronized void record(CharSequence src, CharSequence tr) {
        if (src == null) {
            return;
        }
        String s = src.toString();
        String t = tr == null ? null : tr.toString();
        if (s.length() > 120 && (t == null || t.length() > 120)) {
            return;
        }
        if (isWeekLeaveMarker(s) || isWeekLeaveMarker(t)) {
            sWeekMode = false;
        }
        if (isMonthLeaveMarker(s) || isMonthLeaveMarker(t)) {
            sMonthMode = false;
        }
        if (isTrendMarker(s) || isTrendMarker(t)) {
            sWeekMode = true;
            sMonthMode = true;
        }
    }

    private static boolean isTrendMarker(String s) {
        return s == null ? false : s.equals("6M")
                || s.equals("\u534a\u5e74")
                || s.equals("6\u4e2a\u6708")
                || TREND_RANGE.matcher(s).matches()
                || TREND_RANGE_YEARS.matcher(s).matches()
                || AVG_TODAY.matcher(s).matches()
                || s.contains("\u8d8b\u52bf\u89c6\u56fe")
                || s.contains("TREND VIEW")
                || s.contains("Trend View");
    }

    /**
     * Strength-workout markers: here W means a warm-up set, not week. Page titles are matched
     * exactly; feature labels use specific phrases so that generic metric words on Trends do not
     * clear the state. Warm-up W and month M use separate flags because their conflicting screens
     * are different.
     */
    private static boolean isWeekLeaveMarker(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        return s.equals("\u5f00\u59cb\u529b\u91cf\u8bad\u7ec3")
                || s.equalsIgnoreCase("START A STRENGTH WORKOUT")
                || s.equals("\u7ee7\u7eed\u953b\u70bc")
                || s.equalsIgnoreCase("RESUME WORKOUT")
                || s.equals("\u70ed\u8eab\u7ec4")
                || s.equalsIgnoreCase("Warm Up")
                || s.equalsIgnoreCase("Warm-up")
                || s.equalsIgnoreCase("Warmup");
    }

    /** Shop / apparel-size / profile-gender markers: here M is medium, not month. */
    private static boolean isMonthLeaveMarker(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        return s.equals("\u5546\u5e97")
                || s.equalsIgnoreCase("SHOP")
                || s.contains("\u8d2d\u7269\u5730\u533a")
                || s.contains("\u5c3a\u7801")
                || s.contains("\u5c3a\u5bf8")
                || s.equalsIgnoreCase("Size")
                || s.equals("\u4e2a\u4eba\u8d44\u6599")
                || s.equalsIgnoreCase("PROFILE")
                || s.contains("\u6027\u522b")
                || s.equalsIgnoreCase("GENDER");
    }

    /**
     * Returns "周"/"月" for a bare W/M while the Trends state is active,
     * otherwise returns the normal translation unchanged. A standalone title-case month
     * abbreviation such as "Dec" is the chart x-axis label on Trends: render just the month
     * number there so the 12 / 1 tick does not wrap into three lines. Outside Trends the normal
     * "12月" translation is kept.
     */
    public static synchronized CharSequence periodLabel(CharSequence src, CharSequence current) {
        if (src == null) {
            return current;
        }
        if (src.length() == 3) {
            if (sMonthMode) {
                String s = src.toString();
                if (MONTH_ABBR.matcher(s).matches()) {
                    return monthNumber(s);
                }
            }
            return current;
        }
        if (src.length() == 1) {
            char c = src.charAt(0);
            if (c == 'W' && sWeekMode) {
                return "\u5468";
            }
            if (c == 'M' && sMonthMode) {
                return "\u6708";
            }
        }
        return current;
    }

    /** Locale rules for fully uppercase Trends chart ranges and date labels. */
    public static String trendDate(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        Matcher m = TREND_RANGE.matcher(text);
        if (m.matches()) {
            String m1 = monthNumber(m.group(1));
            String m2 = monthNumber(m.group(3));
            if (m1 == null || m2 == null) {
                return null;
            }
            // The Trends header is narrower than the full Chinese range. Break after the start
            // date instead of in the middle of "12月", keeping both lines balanced.
            return "20" + m.group(5) + "\u5e74" + m1 + "\u6708" + m.group(2) + "\u65e5\n- "
                    + m2 + "\u6708" + m.group(4) + "\u65e5";
        }
        m = TREND_RANGE_YEARS.matcher(text);
        if (m.matches()) {
            String m1 = monthNumber(m.group(1));
            String m2 = monthNumber(m.group(4));
            if (m1 == null || m2 == null) {
                return null;
            }
            String y1 = "20" + m.group(3);
            String y2 = "20" + m.group(6);
            String second = y1.equals(y2)
                    ? m2 + "\u6708" + m.group(5) + "\u65e5"
                    : y2 + "\u5e74" + m2 + "\u6708" + m.group(5) + "\u65e5";
            return y1 + "\u5e74" + m1 + "\u6708" + m.group(2) + "\u65e5\n- " + second;
        }
        m = MONTH_DAY_TO.matcher(text);
        if (m.matches()) {
            String m1 = monthNumber(m.group(1));
            String m2 = monthNumber(m.group(3));
            if (m1 == null || m2 == null) {
                return null;
            }
            return m1 + "\u6708" + m.group(2) + "\u65e5\u81f3" + m2 + "\u6708" + m.group(4) + "\u65e5";
        }
        m = AVG_TODAY.matcher(text);
        if (m.matches()) {
            String mm = monthNumber(m.group(1));
            if (mm == null) {
                return null;
            }
            return "\u5e73\u5747\u503c\u4e0d\u5305\u542b\u4eca\u5929\uff08" + mm + "\u6708"
                    + m.group(2) + "\u65e5\uff09";
        }
        m = DAY_MONTH.matcher(text);
        if (m.matches()) {
            String mm = monthNumber(m.group(2));
            if (mm == null) {
                return null;
            }
            return mm + "\u6708" + m.group(3) + "\u65e5\uff08" + weekdayZh(m.group(1)) + "\uff09";
        }
        m = MONTH_ABBR.matcher(text);
        if (m.matches()) {
            return monthNumber(m.group(1)) + "\u6708";
        }
        m = MONTH_DAY_RANGE.matcher(text);
        if (m.matches()) {
            String mm = monthNumber(m.group(1));
            if (mm == null) {
                return null;
            }
            // The weekly chart ticks are narrow; omit spaces and the first 日 to keep one line
            // ("12月3-9日") instead of wrapping after the hyphen.
            return mm + "\u6708" + m.group(2) + "-" + m.group(3) + "\u65e5";
        }
        return null;
    }

    private static String monthNumber(String abbr) {
        switch (abbr.toUpperCase(Locale.ROOT)) {
            case "JAN": return "1";
            case "FEB": return "2";
            case "MAR": return "3";
            case "APR": return "4";
            case "MAY": return "5";
            case "JUN": return "6";
            case "JUL": return "7";
            case "AUG": return "8";
            case "SEP": return "9";
            case "OCT": return "10";
            case "NOV": return "11";
            case "DEC": return "12";
            default: return null;
        }
    }

    private static String weekdayZh(String day) {
        switch (day) {
            case "MON": return "\u5468\u4e00";
            case "TUE": return "\u5468\u4e8c";
            case "WED": return "\u5468\u4e09";
            case "THU": return "\u5468\u56db";
            case "FRI": return "\u5468\u4e94";
            case "SAT": return "\u5468\u516d";
            case "SUN": return "\u5468\u65e5";
            default: return day;
        }
    }
}
