# -*- coding: utf-8 -*-
import json, os, re
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
m = dict(json.load(open(os.path.join(ROOT, "translation", "zh_map.json"), encoding="utf-8")))
for a, b in json.load(open(os.path.join(ROOT, "translation", "extra_map.json"), encoding="utf-8")):
    m[a] = b
RAW = [
    r"^\d+ min$", r"^Wear WHOOP to sleep for \d+ nights? to (unlock|calibrate)\.?$",
    r"^\d+ more days? to unlock your personal Healthspan\.$",
    r"(?i)^(visa|mastercard|amex|american express|discover) ending in \d{2,6}$",
    r"^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \d{1,2} to (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \d{1,2}$",
    r"^APP VERSION: (.+) \(BUILD \d+\)$", r"^Shopping in .+$",
    r"^(January|February|March|April|May|June|July|August|September|October|November|December) \d{4}$",
    r"^LEVEL \d+$", r"^\d+ (?:Recoveries|Recovery)$", r"^\d+ Days?$", r"^You're saving \d+%$",
    r"^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \d{1,2}, \d{4}$",
    r"^Wear WHOOP to sleep (?:for )?\d+ more nights? to calibrate\.?$",
    r"^\d+ min\.$", r"(?i)^\d+:\d+ MIN\.$",
    r"^Top \d+% of WHOOP$", r"^\d+ activity days$",
    r"^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \d{1,2} - (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \d{1,2}$",
    r"^Wear WHOOP to sleep for \d+(?: more)? nights? to start getting your personalized daily Strain target\.$",
    r"(?i)^\d+ MIN\.$",
    # Trends screen (v2.7): fully uppercase chart range, footnote, weekday/date labels, axis months.
    r"^(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) \d{1,2} - (JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) \d{1,2}, \d{2}$",
    r"^Average does not include today \([A-Z][a-z]{2} \d{1,2}\)$",
    r"^(MON|TUE|WED|THU|FRI|SAT|SUN), (JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) \d{1,2}$",
    r"^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)$",
    # HR Zones Trends (v2.11): week axis label and insight sentence with a variable duration.
    r"^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) \d{1,2} - \d{1,2}$",
    r"^You spent \d+:\d{2} in (zones \d+-\d+|activities) in the last 7 days\. This is (consistent with|above|below) your weekly average from the last four weeks \(\d+:\d{2}\)\.$",
    # Calibration / Sleep Planner / Journal (v2.12).
    r"^\d+ more sleeps? to (calibrate|unlock|view)$",
    r"^Log \d+ sleeps? to (unlock|calibrate|view)$",
    r"^Great job, .+?! You have more insights ahead to unlock\. What[’']s your next step on your WHOOP journey\?\s*$",
    r"^Wear WHOOP to sleep for \d+ more nights? to activate your personalized Recovery Score with color indicators\. Right now, your score is based on general population data\.$",
    r"^Wear WHOOP to sleep for \d+ more nights? to activate your personalized Recovery Score with color indicators\.$",
    r"^You (?:have )?burned an average of [\d,]+ calories (this month|this week|today)\. Wear your WHOOP consistently to see how this changes over time\.$",
    r"^Go to bed at \d{1,2}:\d{2}\s+(AM|PM)\s+today to maximize your Sleep Consistency tomorrow\.$",
    r"^What[’']s happening today, (January|February|March|April|May|June|July|August|September|October|November|December) \d{1,2}\?$",
    # v2.15: journal confirmation, Trends cross-year range/journal range, sleep efficiency, Strain challenge.
    r"^Confirm your journal entry from (January|February|March|April|May|June|July|August|September|October|November|December) \d{1,2}(?: - (yesterday|today))?\.$",
    r"^Your average sleep efficiency this month was \d+%\.(?: Wear your WHOOP to bed each night to track how this changes over time\.)?$",
    r"^Log a Strain activity on \d+ or more days this month$",
    r"(?i)^[A-Z]{3} \d{1,2}, \d{2} - [A-Z]{3} \d{1,2}, \d{2}$",
    r"(?i)^[A-Z]{3} \d{1,2} TO [A-Z]{3} \d{1,2}$",
]
pats = [re.compile(p) for p in RAW]

def covered(s):
    if s in m:
        return True
    if s.startswith("Last updated ") or s.startswith("Shopping in "):
        return True
    if s.endswith("'s Daily Outlook"):
        return True
    return any(p.match(s) for p in pats)

items = json.load(open(os.path.join(ROOT, "device", "lm_unique.json"), encoding="utf-8"))
rem = [s for s in items if not covered(s)]
print("LM total:", len(items), "| uncovered:", len(rem))
for s in rem:
    print(repr(s))
