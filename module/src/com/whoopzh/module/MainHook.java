package com.whoopzh.module;

import android.content.res.Resources;
import android.content.res.TypedArray;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.widget.TextView;

import java.util.HashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed module that translates WHOOP's local UI strings into Simplified Chinese
 * at runtime, keyed by the original English text. The original WHOOP APK is never
 * modified, so its signature stays intact.
 *
 * v1.3: Compose passes spannable text into StaticLayout; translate Spanned text while
 * remapping its spans so colour / weight / size survive. Also collects layout-stage
 * English strings that are not in the resource-derived dictionary (for later inclusion).
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TARGET_PACKAGE = "com.whoop.android";
    private static final String TAG = "[WhoopZH] ";

    private static volatile boolean sLoaded = false;
    private static volatile HashMap<String, String> sMap = null;
    private static int sHookOk = 0;
    private static int sHookFailed = 0;
    // Diagnostics are opt-in: create /sdcard/whoopzh_debug (touch) and restart WHOOP to enable [D] logs.
    private static volatile boolean sDebug = false;

    private static boolean debugFlagExists() {
        try {
            return new java.io.File("/sdcard/whoopzh_debug").exists()
                    || new java.io.File("/storage/emulated/0/whoopzh_debug").exists();
        } catch (Throwable t) {
            return false;
        }
    }

    // ---- diagnostics ----
    private static final java.util.concurrent.atomic.AtomicInteger sResCalls = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger sResHits = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger sLayoutCalls = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.Set<String> sDiagResHit = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());
    private static final java.util.Set<String> sDiagResMiss = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());
    private static final java.util.Set<String> sDiagLayoutHit = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());
    private static final java.util.Set<String> sDiagLayoutMiss = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());

    private static String shortText(String s, int max) {
        if (s == null) return "null";
        String t = s.replace("\n", "\\n").replace("\r", "");
        return t.length() <= max ? t : t.substring(0, max) + "...";
    }

    private static boolean hasAsciiLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                return true;
            }
        }
        return false;
    }

    private static void diagRes(String src, String en, String zh) {
        if (!sDebug) return;
        int n = sResCalls.incrementAndGet();
        if (zh != null) {
            sResHits.incrementAndGet();
            if (sDiagResHit.size() < 40 && sDiagResHit.add(en)) {
                XposedBridge.log(TAG + "[D] RH|" + src + "|" + shortText(en, 70) + " => " + shortText(zh, 40));
            }
        } else if (en.length() >= 2 && en.length() <= 48 && sDiagResMiss.size() < 40 && sDiagResMiss.add(en)) {
            XposedBridge.log(TAG + "[D] RM|" + src + "|" + shortText(en, 60));
        }
        if (n == 100 || n == 1000 || n == 5000 || n == 20000) {
            XposedBridge.log(TAG + "[D] resCalls=" + n + " resHits=" + sResHits.get());
        }
    }

    private static void diagLayoutHit(String en, String zh) {
        if (!sDebug) return;
        if (sDiagLayoutHit.size() < 80 && sDiagLayoutHit.add(en)) {
            XposedBridge.log(TAG + "[D] LH|" + shortText(en, 70) + " => " + shortText(zh, 40));
        }
    }

    private static void diagLayoutMiss(CharSequence src, String s, boolean full) {
        if (!sDebug) return;
        if (!full) return;
        if (s.length() < 2 || s.length() > 4000) return;
        if (s.indexOf('|') >= 0) return;
        if (!hasAsciiLetter(s)) return;
        if (s.indexOf("http") >= 0) return;
        if (sDiagLayoutMiss.size() >= 4000) return;
        if (sDiagLayoutMiss.add(s)) {
            String esc = s.replace("\r", "").replace("\n", "\\n");
            XposedBridge.log(TAG + "[D] LM|" + src.getClass().getSimpleName() + "|" + s.length() + "|" + esc);
        }
    }

    private static String xposedVersion() {
        try {
            return String.valueOf(XposedBridge.getXposedVersion());
        } catch (Throwable t) {
            return "?";
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (lpparam == null || !TARGET_PACKAGE.equals(lpparam.packageName)) {
            return;
        }
        sDebug = debugFlagExists();
        // First line the log should show if LSPosed injected the module into WHOOP at all.
        XposedBridge.log(TAG + "handleLoadPackage pkg=" + lpparam.packageName
                + " proc=" + lpparam.processName + " xposedApi=" + xposedVersion() + " debug=" + sDebug);
        try {
            ensureLoaded();
            sHookOk = 0;
            sHookFailed = 0;
            hookResources();
            hookTypedArray();
            hookViews();
            hookStaticLayout();
            XposedBridge.log(TAG + "installed: entries=" + sMap.size()
                    + " hooksOK=" + sHookOk + " hooksFailed=" + sHookFailed
                    + " pkg=" + lpparam.packageName + " proc=" + lpparam.processName);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "init failed: " + t);
            XposedBridge.log(t);
        }
    }

    private static void ensureLoaded() {
        if (sLoaded) {
            return;
        }
        synchronized (MainHook.class) {
            if (sLoaded) {
                return;
            }
            HashMap<String, String> m = new HashMap<String, String>(16384);
            String[][] chunks = TranslationData.chunks();
            for (String[] chunk : chunks) {
                for (int i = 0; i + 1 < chunk.length; i += 2) {
                    String en = chunk[i];
                    String zh = chunk[i + 1];
                    if (en != null && zh != null && !en.isEmpty()) {
                        m.put(en, zh);
                    }
                }
            }
            sMap = m;
            sLoaded = true;
        }
    }

    private static final java.util.regex.Pattern P_NIGHTS = java.util.regex.Pattern.compile("^Wear WHOOP to sleep for (\\d+) nights? to (unlock|calibrate)(\\.)?$");
    private static final java.util.regex.Pattern P_MORE_DAYS = java.util.regex.Pattern.compile("^(\\d+) more days? to unlock your personal Healthspan\\.$");
    private static final java.util.regex.Pattern P_CARD = java.util.regex.Pattern.compile("(?i)^(visa|mastercard|amex|american express|discover) ending in (\\d{2,6})$");
    private static final java.util.regex.Pattern P_DATE_RANGE = java.util.regex.Pattern.compile("^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2}) to (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2})$");
    private static final java.util.regex.Pattern P_MIN = java.util.regex.Pattern.compile("^(\\d+) min$");
    private static final java.util.regex.Pattern P_VERSION = java.util.regex.Pattern.compile("^APP VERSION: (.+) \\(BUILD (\\d+)\\)$");
    private static final java.util.regex.Pattern P_MONTH_YEAR = java.util.regex.Pattern.compile("^(January|February|March|April|May|June|July|August|September|October|November|December) (\\d{4})$");
    private static final java.util.regex.Pattern P_LEVEL = java.util.regex.Pattern.compile("^LEVEL (\\d+)$");
    private static final java.util.regex.Pattern P_RECOVERIES = java.util.regex.Pattern.compile("^(\\d+) (?:Recoveries|Recovery)$");
    private static final java.util.regex.Pattern P_DAYS = java.util.regex.Pattern.compile("^(\\d+) Days?$");
    private static final java.util.regex.Pattern P_SAVING = java.util.regex.Pattern.compile("^You're saving (\\d+)%$");
    private static final java.util.regex.Pattern P_MDY = java.util.regex.Pattern.compile("^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2}), (\\d{4})$");
    private static final java.util.regex.Pattern P_MORE_NIGHTS = java.util.regex.Pattern.compile("^Wear WHOOP to sleep (?:for )?(\\d+) more nights? to calibrate\\.?$");
    private static final java.util.regex.Pattern P_MIN_DOT = java.util.regex.Pattern.compile("^(\\d+) min\\.$");
    private static final java.util.regex.Pattern P_MMSS_MIN = java.util.regex.Pattern.compile("(?i)^(\\d+:\\d+) MIN\\.$");
    private static final java.util.regex.Pattern P_TOP_PCT = java.util.regex.Pattern.compile("^Top (\\d+)% of WHOOP$");
    private static final java.util.regex.Pattern P_ACT_DAYS = java.util.regex.Pattern.compile("^(\\d+) activity days$");
    private static final java.util.regex.Pattern P_DATE_RANGE_DASH = java.util.regex.Pattern.compile("^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2}) - (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2})$");
    private static final java.util.regex.Pattern P_STRAIN_NIGHTS = java.util.regex.Pattern.compile("^Wear WHOOP to sleep for (\\d+)(?: more)? nights? to start getting your personalized daily Strain target\\.$");
    private static final java.util.regex.Pattern P_MIN_ONLY = java.util.regex.Pattern.compile("(?i)^(\\d+) MIN\\.$");
    private static final java.util.regex.Pattern P_MULTI_NEWLINES = java.util.regex.Pattern.compile("\\n{3,}");
    private static final java.util.regex.Pattern P_MULTI_SPACES = java.util.regex.Pattern.compile("[ \\t]{2,}");
    private static final java.util.regex.Pattern P_SPENT = java.util.regex.Pattern.compile("^You spent (\\d+:\\d{2}) in (zones (\\d+)-(\\d+)|activities) in the last 7 days\\. This is (consistent with|above|below) your weekly average from the last four weeks \\((\\d+:\\d{2})\\)\\.$");
    private static final java.util.regex.Pattern P_MORE_SLEEPS = java.util.regex.Pattern.compile("^(\\d+) more sleeps? to (calibrate|unlock|view)$");
    private static final java.util.regex.Pattern P_LOG_SLEEPS = java.util.regex.Pattern.compile("^Log (\\d+) sleeps? to (unlock|calibrate|view)$");
    private static final java.util.regex.Pattern P_GREAT_JOB = java.util.regex.Pattern.compile("^Great job, (.+?)! You have more insights ahead to unlock\\. What[\\u2019']s your next step on your WHOOP journey\\?\\s*$");
    private static final java.util.regex.Pattern P_RECOVERY_ACTIVATE = java.util.regex.Pattern.compile("^Wear WHOOP to sleep for (\\d+) more nights? to activate your personalized Recovery Score with color indicators\\. Right now, your score is based on general population data\\.$");
    private static final java.util.regex.Pattern P_RECOVERY_ACTIVATE_SHORT = java.util.regex.Pattern.compile("^Wear WHOOP to sleep for (\\d+) more nights? to activate your personalized Recovery Score with color indicators\\.$");
    private static final java.util.regex.Pattern P_CAL_AVG = java.util.regex.Pattern.compile("^You (?:have )?burned an average of ([\\d,]+) calories (this month|this week|today)\\. Wear your WHOOP consistently to see how this changes over time\\.$");
    private static final java.util.regex.Pattern P_BEDTIME = java.util.regex.Pattern.compile("^Go to bed at (\\d{1,2}):(\\d{2})\\s+(AM|PM)\\s+today to maximize your Sleep Consistency tomorrow\\.$");
    private static final java.util.regex.Pattern P_JOURNAL_DAY = java.util.regex.Pattern.compile("^What[\\u2019']s happening today, (January|February|March|April|May|June|July|August|September|October|November|December) (\\d{1,2})\\?$");
    private static final java.util.regex.Pattern P_JOURNAL_CONFIRM = java.util.regex.Pattern.compile("^Confirm your journal entry from (January|February|March|April|May|June|July|August|September|October|November|December) (\\d{1,2})(?: - (yesterday|today))?\\.$");
    private static final java.util.regex.Pattern P_AVG_SLEEP_EFF = java.util.regex.Pattern.compile("^Your average sleep efficiency this month was (\\d+)%\\.(?: Wear your WHOOP to bed each night to track how this changes over time\\.)?$");
    private static final java.util.regex.Pattern P_STRAIN_ACTIVITY_DAYS = java.util.regex.Pattern.compile("^Log a Strain activity on (\\d+) or more days this month$");

    private static String monthFullZh(String m) {
        switch (m) {
            case "January": return "1";
            case "February": return "2";
            case "March": return "3";
            case "April": return "4";
            case "May": return "5";
            case "June": return "6";
            case "July": return "7";
            case "August": return "8";
            case "September": return "9";
            case "October": return "10";
            case "November": return "11";
            case "December": return "12";
            default: return m;
        }
    }

    private static String monthZh(String m) {
        switch (m) {
            case "Jan": return "1月";
            case "Feb": return "2月";
            case "Mar": return "3月";
            case "Apr": return "4月";
            case "May": return "5月";
            case "Jun": return "6月";
            case "Jul": return "7月";
            case "Aug": return "8月";
            case "Sep": return "9月";
            case "Oct": return "10月";
            case "Nov": return "11月";
            case "Dec": return "12月";
            default: return m;
        }
    }

    /** Dynamic (variable-bearing) hard-coded UI phrases, e.g. "Last updated 09:29", "60 min". */
    private static String lookupDynamic(String text) {
        if (text.startsWith("Last updated ")) {
            return "最后更新 " + text.substring("Last updated ".length());
        }
        if (text.startsWith("Shopping in ")) {
            return "购物地区：" + text.substring("Shopping in ".length());
        }
        java.util.regex.Matcher mv = P_VERSION.matcher(text);
        if (mv.matches()) {
            return "应用版本：" + mv.group(1) + "（构建 " + mv.group(2) + "）";
        }
        if (text.endsWith("'s Daily Outlook")) {
            return text.substring(0, text.length() - "'s Daily Outlook".length()) + " 的每日展望";
        }
        java.util.regex.Matcher mt = P_MIN.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 分钟";
        }
        mt = P_NIGHTS.matcher(text);
        if (mt.matches()) {
            String tail = "unlock".equals(mt.group(2)) ? "解锁" : "完成校准";
            return "连续佩戴 WHOOP 睡 " + mt.group(1) + " 晚以" + tail + "。";
        }
        mt = P_MORE_DAYS.matcher(text);
        if (mt.matches()) {
            return "再坚持 " + mt.group(1) + " 天即可解锁你的个人健康寿命。";
        }
        mt = P_CARD.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 尾号 " + mt.group(2);
        }
        mt = P_DATE_RANGE.matcher(text);
        if (mt.matches()) {
            return monthZh(mt.group(1)) + mt.group(2) + "日至" + monthZh(mt.group(3)) + mt.group(4) + "日";
        }
        mt = P_MONTH_YEAR.matcher(text);
        if (mt.matches()) {
            return mt.group(2) + " 年 " + monthFullZh(mt.group(1)) + " 月";
        }
        mt = P_LEVEL.matcher(text);
        if (mt.matches()) {
            return "等级 " + mt.group(1);
        }
        mt = P_RECOVERIES.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 次恢复";
        }
        mt = P_DAYS.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 天";
        }
        mt = P_SAVING.matcher(text);
        if (mt.matches()) {
            return "你已节省 " + mt.group(1) + "%";
        }
        mt = P_MDY.matcher(text);
        if (mt.matches()) {
            return mt.group(3) + " 年 " + monthZh(mt.group(1)) + mt.group(2) + " 日";
        }
        mt = P_MORE_NIGHTS.matcher(text);
        if (mt.matches()) {
            return "再佩戴 WHOOP 睡 " + mt.group(1) + " 晚以完成校准。";
        }
        mt = P_MIN_DOT.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 分钟";
        }
        mt = P_MMSS_MIN.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 分钟";
        }
        mt = P_TOP_PCT.matcher(text);
        if (mt.matches()) {
            return "超过 " + mt.group(1) + "% 的 WHOOP 用户";
        }
        mt = P_ACT_DAYS.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 个活动日";
        }
        mt = P_DATE_RANGE_DASH.matcher(text);
        if (mt.matches()) {
            return monthZh(mt.group(1)) + mt.group(2) + "日至" + monthZh(mt.group(3)) + mt.group(4) + "日";
        }
        mt = P_STRAIN_NIGHTS.matcher(text);
        if (mt.matches()) {
            return "连续佩戴 WHOOP 睡 " + mt.group(1) + " 晚，开始获取你的个性化每日负荷目标。";
        }
        mt = P_MIN_ONLY.matcher(text);
        if (mt.matches()) {
            return mt.group(1) + " 分钟";
        }
        mt = P_SPENT.matcher(text);
        if (mt.matches()) {
            String where = mt.group(2).startsWith("zones ")
                    ? "区间 " + mt.group(3) + "-" + mt.group(4) + " 中"
                    : "活动中";
            String relation = mt.group(5);
            String comparison;
            if ("consistent with".equals(relation)) {
                comparison = "这与你过去四周的每周平均值（" + mt.group(6) + "）一致。";
            } else if ("above".equals(relation)) {
                comparison = "这高于你过去四周的每周平均值（" + mt.group(6) + "）。";
            } else {
                comparison = "这低于你过去四周的每周平均值（" + mt.group(6) + "）。";
            }
            return "过去 7 天，你在" + where + "花费了 " + mt.group(1) + "。" + comparison;
        }
        mt = P_MORE_SLEEPS.matcher(text);
        if (mt.matches()) {
            String action = mt.group(2);
            String tail = "calibrate".equals(action) ? "完成校准"
                    : ("view".equals(action) ? "查看" : "解锁");
            return "再睡 " + mt.group(1) + " 晚即可" + tail + "。";
        }
        mt = P_LOG_SLEEPS.matcher(text);
        if (mt.matches()) {
            String action = mt.group(2);
            String tail = "calibrate".equals(action) ? "完成校准"
                    : ("view".equals(action) ? "查看" : "解锁");
            return "记录 " + mt.group(1) + " 晚睡眠即可" + tail + "。";
        }
        mt = P_GREAT_JOB.matcher(text);
        if (mt.matches()) {
            return "干得好，" + mt.group(1)
                    + "！还有更多洞察等待你解锁。你在 WHOOP 旅程中的下一步是什么？";
        }
        mt = P_RECOVERY_ACTIVATE.matcher(text);
        if (mt.matches()) {
            return "再佩戴 WHOOP 睡 " + mt.group(1)
                    + " 晚，即可启用带颜色标识的个性化恢复分数。目前你的分数基于一般人群数据。";
        }
        mt = P_RECOVERY_ACTIVATE_SHORT.matcher(text);
        if (mt.matches()) {
            return "再佩戴 WHOOP 睡 " + mt.group(1)
                    + " 晚，即可启用带颜色标识的个性化恢复分数。";
        }
        mt = P_CAL_AVG.matcher(text);
        if (mt.matches()) {
            String period = "this month".equals(mt.group(2)) ? "本月"
                    : ("this week".equals(mt.group(2)) ? "本周" : "今天");
            return period + "你平均消耗了 " + mt.group(1)
                    + " 卡路里。持续佩戴 WHOOP，观察这一数值随时间的变化。";
        }
        mt = P_BEDTIME.matcher(text);
        if (mt.matches()) {
            int hour = Integer.parseInt(mt.group(1));
            String ampm = mt.group(3);
            if ("AM".equals(ampm)) {
                if (hour == 12) {
                    hour = 0;
                }
            } else if (hour != 12) {
                hour += 12;
            }
            String when = "PM".equals(ampm) ? "今晚" : "今天";
            return when + " " + String.format(java.util.Locale.ROOT, "%02d:%s", hour, mt.group(2))
                    + " 上床睡觉，以最大化你明天的睡眠一致性。";
        }
        mt = P_JOURNAL_DAY.matcher(text);
        if (mt.matches()) {
            return "今天（" + monthFullZh(mt.group(1)) + " 月 " + mt.group(2) + " 日）发生了什么？";
        }
        mt = P_JOURNAL_CONFIRM.matcher(text);
        if (mt.matches()) {
            String relative = "";
            if (mt.group(3) != null) {
                relative = "（" + ("yesterday".equals(mt.group(3)) ? "昨天" : "今天") + "）";
            }
            return "确认你 " + monthFullZh(mt.group(1)) + " 月 " + mt.group(2) + " 日"
                    + relative + "的日志记录。";
        }
        mt = P_AVG_SLEEP_EFF.matcher(text);
        if (mt.matches()) {
            String base = "本月你的平均睡眠效率为 " + mt.group(1) + "%。";
            if (text.contains("Wear your WHOOP")) {
                return base + "每晚佩戴 WHOOP 入睡，观察这一数值随时间的变化。";
            }
            return base;
        }
        mt = P_STRAIN_ACTIVITY_DAYS.matcher(text);
        if (mt.matches()) {
            return "本月至少有 " + mt.group(1) + " 天记录一项负荷活动";
        }
        String trendDate = TrendContext.trendDate(text);
        if (trendDate != null) {
            return trendDate;
        }
        return null;
    }

    private static String lookup(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        HashMap<String, String> m = sMap;
        String t = m == null ? null : m.get(text);
        if (t != null) {
            return t;
        }
        // Server-delivered articles may arrive with extra blank lines or a trailing newline.
        // Try a whitespace-normalized form so one translation covers those transport variants.
        String norm = text.replace("\r\n", "\n").replace('\r', '\n');
        norm = norm.replace('\u00A0', ' ');
        norm = P_MULTI_NEWLINES.matcher(norm).replaceAll("\n\n");
        norm = P_MULTI_SPACES.matcher(norm).replaceAll(" ");
        if (!norm.equals(text)) {
            t = m == null ? null : m.get(norm);
            if (t != null) {
                return t;
            }
        }
        String trimmed = norm.trim();
        if (!trimmed.equals(norm)) {
            t = m == null ? null : m.get(trimmed);
            if (t != null) {
                return t;
            }
        }
        try {
            return lookupDynamic(text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Translate a Spanned while keeping its spans. The whole-range spans (the common case:
     * Compose applies colour / weight / size to the full label) are moved to the full new
     * text; partial spans are mapped proportionally. ReplacementSpan (inline images) is
     * left untouched to avoid corrupting layout.
     */
    private static CharSequence translateSpanned(Spanned sp) {
        if (sp == null) return null;
        int oldLen = sp.length();
        if (oldLen == 0) return null;
        String t = lookup(sp.toString());
        if (t == null) return null;
        Object[] spans = sp.getSpans(0, oldLen, Object.class);
        if (spans != null) {
            for (Object o : spans) {
                if (o instanceof ReplacementSpan) {
                    return null;
                }
            }
        }
        SpannableStringBuilder b = new SpannableStringBuilder(t);
        int newLen = t.length();
        if (spans != null) {
            for (Object o : spans) {
                int st = sp.getSpanStart(o);
                int en = sp.getSpanEnd(o);
                if (st < 0 || en < st) continue;
                int nst, nen;
                if (st == 0 && en == oldLen) {
                    nst = 0;
                    nen = newLen;
                } else {
                    nst = (int) Math.round(st * (double) newLen / oldLen);
                    nen = (int) Math.round(en * (double) newLen / oldLen);
                    if (nst < 0) nst = 0;
                    if (nen > newLen) nen = newLen;
                    if (nen < nst) nen = nst;
                    if (en > st && nen == nst) {
                        nen = Math.min(newLen, nst + 1);
                    }
                }
                try {
                    b.setSpan(o, nst, nen, sp.getSpanFlags(o));
                } catch (Throwable ignored) {
                }
            }
        }
        return b;
    }

    private static CharSequence translate(CharSequence cs) {
        if (cs == null || cs.length() == 0) {
            return cs;
        }
        if (cs instanceof Spanned) {
            CharSequence tr = translateSpanned((Spanned) cs);
            return tr != null ? tr : cs;
        }
        String t = lookup(cs.toString());
        return t != null ? t : cs;
    }

    private static String translateStr(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        String t = lookup(s);
        return t != null ? t : s;
    }

    /** Translates CharSequence/String results returned from Resources / TypedArray. */
    private static final XC_MethodHook TRANSLATE_RESULT = new XC_MethodHook() {
        @Override
        protected void afterHookedMethod(MethodHookParam param) throws Throwable {
            Object result = param.getResult();
            if (result instanceof CharSequence) {
                CharSequence cs = (CharSequence) result;
                CharSequence tr = translate(cs);
                diagRes("res", cs.toString(), tr != cs ? tr.toString() : null);
                if (tr != cs) {
                    param.setResult(tr);
                }
            }
        }
    };

    /** Translates every element of a String[] result. */
    private static final XC_MethodHook TRANSLATE_ARRAY = new XC_MethodHook() {
        @Override
        protected void afterHookedMethod(MethodHookParam param) throws Throwable {
            Object r = param.getResult();
            if (r instanceof String[]) {
                String[] arr = (String[]) r;
                String[] out = null;
                for (int i = 0; i < arr.length; i++) {
                    String t = translateStr(arr[i]);
                    if (t != arr[i]) {
                        if (out == null) {
                            out = arr.clone();
                        }
                        out[i] = t;
                    }
                }
                if (out != null) {
                    param.setResult(out);
                }
            }
        }
    };

    /** Translates the first CharSequence argument of a void setter (TextView.setText etc.). */
    private static final XC_MethodHook TRANSLATE_FIRST_ARG = new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
            if (param.args != null && param.args.length > 0 && param.args[0] instanceof CharSequence) {
                CharSequence cs = (CharSequence) param.args[0];
                CharSequence tr = translate(cs);
                diagRes("view", cs.toString(), tr != cs ? tr.toString() : null);
                if (tr != cs) {
                    param.args[0] = tr;
                }
            }
        }
    };

    private static void hook(String className, String methodName, XC_MethodHook callback, Object... paramTypes) {
        try {
            Object[] all = new Object[paramTypes.length + 1];
            System.arraycopy(paramTypes, 0, all, 0, paramTypes.length);
            all[paramTypes.length] = callback;
            Object unhook = XposedHelpers.findAndHookMethod(className, MainHook.class.getClassLoader(), methodName, all);
            if (unhook == null) {
                sHookFailed++;
                XposedBridge.log(TAG + "hook returned null: " + className + "." + methodName);
            } else {
                sHookOk++;
            }
        } catch (Throwable t) {
            sHookFailed++;
            XposedBridge.log(TAG + "hook failed: " + className + "." + methodName + " -> " + t);
        }
    }

    private static void hookResources() {
        hook("android.content.res.Resources", "getText", TRANSLATE_RESULT, int.class);
        hook("android.content.res.Resources", "getText", TRANSLATE_RESULT, int.class, CharSequence.class);
        hook("android.content.res.Resources", "getString", TRANSLATE_RESULT, int.class);
        hook("android.content.res.Resources", "getString", TRANSLATE_RESULT, int.class, Object[].class);
        hook("android.content.res.Resources", "getQuantityText", TRANSLATE_RESULT, int.class, int.class);
        hook("android.content.res.Resources", "getQuantityString", TRANSLATE_RESULT, int.class, int.class);
        hook("android.content.res.Resources", "getQuantityString", TRANSLATE_RESULT, int.class, int.class, Object[].class);
        hook("android.content.res.Resources", "getStringArray", TRANSLATE_ARRAY, int.class);
    }

    private static void hookTypedArray() {
        // XML attributes (android:text="@string/...", menus, etc.) are resolved through TypedArray
        // and can bypass Resources.getText, so translate there as well.
        hook("android.content.res.TypedArray", "getText", TRANSLATE_RESULT, int.class);
        hook("android.content.res.TypedArray", "getString", TRANSLATE_RESULT, int.class);
    }

    private static void hookViews() {
        hook("android.widget.TextView", "setText", TRANSLATE_FIRST_ARG, CharSequence.class);
        hook("android.widget.TextView", "setText", TRANSLATE_FIRST_ARG, CharSequence.class, TextView.BufferType.class);
        hook("android.widget.TextView", "setHint", TRANSLATE_FIRST_ARG, CharSequence.class);
        hook("android.view.View", "setContentDescription", TRANSLATE_FIRST_ARG, CharSequence.class);
    }

    /**
     * Compose / Views hand their text (usually a SpannableString) to StaticLayout right before
     * measuring. Translate there — this is the path that catches Compose labels as well as
     * hard-coded literals. Spans are remapped by translate().
     */
    private static void hookStaticLayout() {
        try {
            XposedHelpers.findAndHookMethod("android.text.StaticLayout$Builder", MainHook.class.getClassLoader(),
                    "obtain", CharSequence.class, int.class, int.class, TextPaint.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                            if (param.args == null || param.args.length < 3 || !(param.args[0] instanceof CharSequence)) {
                                return;
                            }
                            CharSequence src = (CharSequence) param.args[0];
                            int start = (Integer) param.args[1];
                            int end = (Integer) param.args[2];
                            boolean full = (start == 0 && end == src.length());
                            CharSequence tr = TrendContext.periodLabel(src, translate(src));
                            if (full) {
                                // Feed the recent-layout window only complete labels; the trend
                                // period selector is disambiguated from these markers.
                                TrendContext.record(src, tr);
                            }
                            int n = sLayoutCalls.incrementAndGet();
                            if (tr != src) {
                                diagLayoutHit(src.toString(), tr.toString());
                            } else {
                                diagLayoutMiss(src, src.toString(), full);
                            }
                            if (sDebug && (n == 100 || n == 1000 || n == 5000 || n == 20000)) {
                                XposedBridge.log(TAG + "[D] layoutCalls=" + n);
                            }
                            if (!full) {
                                return;
                            }
                            Object builder = param.getResult();
                            if (tr != src && builder != null) {
                                try {
                                    XposedHelpers.callMethod(builder, "setText", tr);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "hook StaticLayout.Builder failed: " + t);
        }
    }
}
