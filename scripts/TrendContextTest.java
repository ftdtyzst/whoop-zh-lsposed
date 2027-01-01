import com.whoopzh.module.TrendContext;

/** JVM checks for the context-sensitive W/M selector and Trends date rules. */
public class TrendContextTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void eq(String name, Object actual, Object expected) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name + ": expected <" + expected + "> got <" + actual + ">");
        }
    }

    private static void label(String text, String expected) {
        TrendContext.reset();
        eq("label " + text, TrendContext.periodLabel(text, text), expected);
    }

    private static void record(String src, String tr) {
        TrendContext.record(src, tr);
    }

    public static void main(String[] args) {
        // No screen context: a bare W/M must stay untouched (warm-up set / minute etc.).
        label("W", "W");
        label("M", "M");
        label("w", "w");
        label("m", "m");

        // The 6M period option identifies the Trends selector. W -> week, M -> month.
        TrendContext.reset();
        record("6M", "半年");
        eq("6M context W", TrendContext.periodLabel("W", "W"), "周");
        eq("6M context M", TrendContext.periodLabel("M", "M"), "月");
        eq("6M context w", TrendContext.periodLabel("w", "w"), "w");
        eq("6M context m", TrendContext.periodLabel("m", "m"), "m");
        eq("6M context other", TrendContext.periodLabel("C", "C"), "C");
        eq("trend axis Dec", TrendContext.periodLabel("Dec", "12月"), "12");
        eq("trend axis Aug", TrendContext.periodLabel("Aug", "8 月"), "8");

        // Outside Trends the normal month translations are left untouched.
        TrendContext.reset();
        eq("non-trend axis Dec", TrendContext.periodLabel("Dec", "12月"), "12月");

        // A Trends date range also identifies the screen.
        TrendContext.reset();
        record("NOV 30 - DEC 29, 26", "2026年11月30日 - 12月29日");
        eq("range context W", TrendContext.periodLabel("W", "W"), "周");
        eq("range context M", TrendContext.periodLabel("M", "M"), "月");

        // A cross-year range with a year after each date also identifies Trends.
        TrendContext.reset();
        record("DEC 3, 26 - JAN 1, 27", "2026年12月3日\n- 2027年1月1日");
        eq("year-range context W", TrendContext.periodLabel("W", "W"), "周");
        eq("year-range context M", TrendContext.periodLabel("M", "M"), "月");

        // Footnote marker.
        TrendContext.reset();
        record("Average does not include today (Dec 29)", "平均值不包含今天（12月29日）");
        eq("footnote context W", TrendContext.periodLabel("W", "W"), "周");

        // The button that opens Trends establishes context before its first labels are laid out.
        TrendContext.reset();
        record("OPEN TREND VIEW", "打开趋势视图");
        eq("entry context W", TrendContext.periodLabel("W", "W"), "周");

        // A strength warm-up label without Trends markers must not be turned into 周.
        TrendContext.reset();
        record("Warm Up", "热身");
        record("Set", "组");
        record("W", "W");
        record("Reps", "次数");
        eq("warm-up W", TrendContext.periodLabel("W", "W"), "W");

        // A metric switch on the same Trends page produces many labels; the state must survive.
        TrendContext.reset();
        record("6M", "半年");
        for (int i = 0; i < 500; i++) {
            record("label" + i, "label" + i);
        }
        eq("persistent W", TrendContext.periodLabel("W", "W"), "周");
        eq("persistent M", TrendContext.periodLabel("M", "M"), "月");

        // Leaving for Strength Trainer clears week (warm-up sets), not the shop-size month flag.
        record("开始力量训练", "开始力量训练");
        eq("left for strength W", TrendContext.periodLabel("W", "W"), "W");
        eq("left for strength M", TrendContext.periodLabel("M", "M"), "月");

        // Starting Trends again re-enables both, then shop/size clears month.
        record("6M", "半年");
        eq("re-entered W", TrendContext.periodLabel("W", "W"), "周");
        record("Size", "尺码");
        eq("left for shop M", TrendContext.periodLabel("M", "M"), "M");
        eq("shop keeps W", TrendContext.periodLabel("W", "W"), "周");
        eq("shop axis Dec", TrendContext.periodLabel("Dec", "12月"), "12月");

        // Re-entering Trends re-enables the month flag too.
        record("6M", "半年");
        eq("re-entered after shop W", TrendContext.periodLabel("W", "W"), "周");
        eq("re-entered after shop M", TrendContext.periodLabel("M", "M"), "月");

        // Trends date / month rules.
        eq("range NOV", TrendContext.trendDate("NOV 30 - DEC 29, 26"), "2026年11月30日\n- 12月29日");
        eq("range DEC 2", TrendContext.trendDate("DEC 2 - DEC 29, 26"), "2026年12月2日\n- 12月29日");
        eq("range JUL 3", TrendContext.trendDate("JUL 3 - DEC 29, 26"), "2026年7月3日\n- 12月29日");
        eq("range single digit start", TrendContext.trendDate("NOV 1 - NOV 7, 26"), "2026年11月1日\n- 11月7日");
        eq("range cross-year", TrendContext.trendDate("DEC 3, 26 - JAN 1, 27"), "2026年12月3日\n- 2027年1月1日");
        eq("range same-year", TrendContext.trendDate("DEC 3, 26 - DEC 29, 26"), "2026年12月3日\n- 12月29日");
        eq("journal date range", TrendContext.trendDate("DEC 30 TO DEC 31"), "12月30日至12月31日");
        eq("avg today", TrendContext.trendDate("Average does not include today (Dec 29)"), "平均值不包含今天（12月29日）");
        eq("day MON", TrendContext.trendDate("MON, DEC 28"), "12月28日（周一）");
        eq("day SUN", TrendContext.trendDate("SUN, DEC 27"), "12月27日（周日）");
        eq("month Dec", TrendContext.trendDate("Dec"), "12月");
        eq("month Aug", TrendContext.trendDate("Aug"), "8月");
        eq("month day range", TrendContext.trendDate("Dec 2 - 8"), "12月2-8日");
        eq("month day range two digits", TrendContext.trendDate("Dec 23 - 29"), "12月23-29日");
        eq("range title case untouched", TrendContext.trendDate("Jan 1 - Jan 31"), null);
        eq("range lowercase untouched", TrendContext.trendDate("Dec 2 - Dec 29, 26"), null);
        eq("ordinary text untouched", TrendContext.trendDate("Calories"), null);
        eq("invalid month untouched", TrendContext.trendDate("ABC 1 - DEC 2, 26"), null);
        eq("invalid day untouched", TrendContext.trendDate("MON, ABC 28"), null);
        eq("null untouched", TrendContext.trendDate(null), null);

        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed != 0) {
            System.exit(1);
        }
    }
}
