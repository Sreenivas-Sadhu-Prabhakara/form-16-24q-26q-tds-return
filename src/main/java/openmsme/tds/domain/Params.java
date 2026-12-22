package openmsme.tds.domain;

import java.time.DateTimeException;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every rate, threshold, cap and due date the tool computes with, in one place
 * and editable by the user.
 *
 * <p><strong>The values that ship with the tool are a starting point, not an
 * authority.</strong> Rates, limits and due dates change with each Finance Act,
 * and the validation utility you file with (the FVU and the Return Preparation
 * Utility) is what the department will accept. Check every figure here against
 * the current FVU/RPU and the Finance Act for the year you are certifying, and
 * edit it where it differs. The section numbers named below are real; the
 * numbers beside them are yours to confirm.
 *
 * <p>The s.115BAC (now s.202) slabs and rebate changed on 1 April 2025, so there
 * are two sets and the year of the salary picks one: {@code ...New2024} for
 * FY 2024-25, and {@code ...New} for FY 2025-26 onward. Everything else here is
 * the same for both.
 */
public record Params(
        int lateDeductionBpsPerMonth,
        int lateDepositBpsPerMonth,
        long feePerDayPaise,
        int depositByDayOfNextMonth,
        MonthDay marchDepositBy,
        List<MonthDay> statementDue,
        MonthDay form16Due,
        int cessBps,
        long standardDeductionOld,
        long standardDeductionNew,
        long housePropertyLossCap,
        long rebateIncomeCapOld,
        long rebateMaxOld,
        long rebateIncomeCapNew,
        long rebateMaxNew,
        long cap80c,
        long cap80ccd1b,
        boolean newRegimeAllowsChapterVia,
        List<Slab> slabsOld,
        List<Slab> slabsNew,
        int roundTotalIncomeToRupees,
        long rebateIncomeCapNew2024,
        long rebateMaxNew2024,
        List<Slab> slabsNew2024) {

    /** The first year of the current s.115BAC / s.202 slabs and rebate. */
    static final int NEW_SET_FROM = 2025;
    /** The earliest year this tool ships s.115BAC figures for; FY 2023-24 had other slabs again. */
    static final int FIRST_NEW_REGIME_YEAR = 2024;

    // FY 2025-26 onward (Finance Act 2025, from 1 April 2025; unchanged for tax year 2026-27):
    // https://www.incometax.gov.in/iec/foportal/help/individual-business-profession
    private static final long REBATE_CAP_2025 = Money.parse("1200000");
    private static final long REBATE_MAX_2025 = Money.parse("60000");
    private static final List<Slab> SLABS_2025 =
            Slab.parseTable("400000:0, 800000:5, 1200000:10, 1600000:15, 2000000:20, 2400000:25, 0:30");
    // FY 2024-25 (1 April 2024 to 31 March 2025). Rebate:
    // https://www.incometax.gov.in/iec/foportal/help/new-tax-vs-old-tax-regime-faqs
    // Slabs: Finance (No. 2) Act 2024, in para 4 of CBDT Circular 3/2025 of 20 February 2025:
    // https://taxguru.in/income-tax/income-tax-tds-deduction-salaries-fy-2024-25.html
    private static final long REBATE_CAP_2024 = Money.parse("700000");
    private static final long REBATE_MAX_2024 = Money.parse("25000");
    private static final List<Slab> SLABS_2024 =
            Slab.parseTable("300000:0, 700000:5, 1000000:10, 1200000:15, 1500000:20, 0:30");

    public Params {
        if (lateDeductionBpsPerMonth < 0 || lateDepositBpsPerMonth < 0 || cessBps < 0
                || feePerDayPaise < 0 || standardDeductionOld < 0 || standardDeductionNew < 0
                || housePropertyLossCap < 0 || rebateMaxOld < 0 || rebateMaxNew < 0
                || cap80c < 0 || cap80ccd1b < 0 || rebateMaxNew2024 < 0) {
            throw new IllegalArgumentException("a rate, fee or cap cannot be negative");
        }
        if (depositByDayOfNextMonth < 1 || depositByDayOfNextMonth > 28) {
            throw new IllegalArgumentException("the deposit day must be between 1 and 28");
        }
        if (roundTotalIncomeToRupees < 1 || roundTotalIncomeToRupees > 1000) {
            throw new IllegalArgumentException("rounding must be between ₹1 and ₹1000");
        }
        if (statementDue.size() != 4) {
            throw new IllegalArgumentException("four statement due dates are needed, one per quarter");
        }
        statementDue = List.copyOf(statementDue);
        slabsOld = List.copyOf(slabsOld);
        slabsNew = List.copyOf(slabsNew);
        slabsNew2024 = List.copyOf(slabsNew2024);
    }

    /** The s.115BAC / s.202 slabs for the year of the salary. */
    public List<Slab> slabsNewFor(int fyStartYear) {
        return fyStartYear >= NEW_SET_FROM ? slabsNew : slabsNew2024;
    }

    public long rebateIncomeCapNewFor(int fyStartYear) {
        return fyStartYear >= NEW_SET_FROM ? rebateIncomeCapNew : rebateIncomeCapNew2024;
    }

    public long rebateMaxNewFor(int fyStartYear) {
        return fyStartYear >= NEW_SET_FROM ? rebateMaxNew : rebateMaxNew2024;
    }

    /** A saved figure that belongs to a different year from the one it is used for. */
    public record Outdated(String key, String label, String saved, String current, String why) {
    }

    /**
     * Saved figures that are the other year's. Earlier versions of this tool saved
     * the FY 2024-25 rebate beside the FY 2025-26 slabs, for every year. They are
     * reported, never replaced: the user takes the current ones.
     */
    public List<Outdated> outdated() {
        List<Outdated> out = new ArrayList<>();
        String since = "was superseded on 1 April 2025 and belongs to FY 2024-25";
        String early = "did not start until 1 April 2025; FY 2024-25 had its own";
        if (rebateIncomeCapNew == REBATE_CAP_2024) {
            out.add(outdated("rebateIncomeCapNew", Money.plain(REBATE_CAP_2025), since));
        }
        if (rebateMaxNew == REBATE_MAX_2024) {
            out.add(outdated("rebateMaxNew", Money.plain(REBATE_MAX_2025), since));
        }
        if (slabsNew.equals(SLABS_2024)) {
            out.add(outdated("slabsNew", Slab.formatTable(SLABS_2025), since));
        }
        if (rebateIncomeCapNew2024 == REBATE_CAP_2025) {
            out.add(outdated("rebateIncomeCapNew2024", Money.plain(REBATE_CAP_2024), early));
        }
        if (rebateMaxNew2024 == REBATE_MAX_2025) {
            out.add(outdated("rebateMaxNew2024", Money.plain(REBATE_MAX_2024), early));
        }
        if (slabsNew2024.equals(SLABS_2025)) {
            out.add(outdated("slabsNew2024", Slab.formatTable(SLABS_2024), early));
        }
        return out;
    }

    private Outdated outdated(String key, String current, String why) {
        Entry e = describe().stream().filter(x -> x.key().equals(key)).findFirst().orElseThrow();
        return new Outdated(key, e.label(), e.value(), current, why);
    }

    /** The outdated figures that a new-regime certificate for this year would use. */
    public List<Outdated> outdatedFor(int fyStartYear) {
        return outdated().stream()
                .filter(o -> o.key().endsWith("2024") == (fyStartYear < NEW_SET_FROM)).toList();
    }

    /**
     * The figures the tool starts with. Every one of them must be checked
     * before a statement or certificate goes out.
     */
    public static Params defaults() {
        return new Params(
                100,                       // s.201(1A)(i), now s.398: 1% a month on late deduction
                150,                       // s.201(1A)(ii), now s.398: 1.5% a month on late deposit
                Money.parse("200"),        // s.234E, now s.427: fee a day
                7,                         // rule 30, now rule 218: by the 7th of the following month
                MonthDay.of(4, 30),        // the same rule: March, by 30 April
                List.of(MonthDay.of(7, 31), MonthDay.of(10, 31), MonthDay.of(1, 31), MonthDay.of(5, 31)),
                MonthDay.of(6, 15),        // rule 31, now rule 215: Form 16 / 130 by 15 June
                400,                       // health and education cess 4%
                Money.parse("50000"),      // s.16(ia) standard deduction, old regime
                Money.parse("75000"),      // s.16(ia) standard deduction, s.115BAC regime
                Money.parse("200000"),     // s.71(3A) set-off of house-property loss against salary
                Money.parse("500000"),     // s.87A, old regime: total income up to
                Money.parse("12500"),      // s.87A, old regime: maximum rebate
                REBATE_CAP_2025,           // s.87A, now s.156: total income up to, FY 2025-26 onward
                REBATE_MAX_2025,           // s.87A, now s.156: maximum rebate, FY 2025-26 onward
                Money.parse("150000"),     // s.80CCE ceiling on 80C/80CCC/80CCD(1)
                Money.parse("50000"),      // s.80CCD(1B) additional NPS
                false,                     // Chapter VI-A deductions under s.115BAC
                Slab.parseTable("250000:0, 500000:5, 1000000:20, 0:30"),
                SLABS_2025,
                10,                        // s.288A, now s.516: rounding of total income
                REBATE_CAP_2024,
                REBATE_MAX_2024,
                SLABS_2024);
    }

    /** One editable parameter: its key, what it is, its value as text, and the rule behind it. */
    public record Entry(String key, String label, String value, String note) {
    }

    public List<Entry> describe() {
        List<Entry> out = new ArrayList<>();
        out.add(new Entry("lateDeductionBpsPerMonth", "Interest on late deduction (% a month)",
                pct(lateDeductionBpsPerMonth), "s.201(1A)(i), s.398 from 1 April 2026 — every month or part of a month"));
        out.add(new Entry("lateDepositBpsPerMonth", "Interest on late deposit (% a month)",
                pct(lateDepositBpsPerMonth), "s.201(1A)(ii), s.398 from 1 April 2026 — every month or part of a month"));
        out.add(new Entry("feePerDayPaise", "Late filing fee a day (₹)", Money.plain(feePerDayPaise),
                "s.234E, s.427 from 1 April 2026 — capped at the tax deductible in the statement"));
        out.add(new Entry("depositByDayOfNextMonth", "Deposit by day of the next month",
                String.valueOf(depositByDayOfNextMonth), "rule 30, rule 218 from 1 April 2026"));
        out.add(new Entry("marchDepositBy", "March deductions: deposit by (MM-DD)", marchDepositBy.toString().substring(2),
                "rule 30, rule 218 from 1 April 2026"));
        out.add(new Entry("statementDue", "Statement due dates Q1-Q4 (MM-DD)", monthDays(statementDue),
                "rule 31A, rule 219 from 1 April 2026 — confirm against the current FVU/RPU"));
        out.add(new Entry("form16Due", "Form 130 (16) due (MM-DD)", form16Due.toString().substring(2),
                "rule 31, rule 215 from 1 April 2026"));
        out.add(new Entry("cessBps", "Health and education cess (%)", pct(cessBps), "on income tax plus surcharge"));
        out.add(new Entry("standardDeductionOld", "Standard deduction, old regime (₹)",
                Money.plain(standardDeductionOld), "s.16(ia), s.19(1) from 1 April 2026"));
        out.add(new Entry("standardDeductionNew", "Standard deduction, new regime (₹)",
                Money.plain(standardDeductionNew), "s.16(ia), s.19(1) from 1 April 2026"));
        out.add(new Entry("housePropertyLossCap", "House-property loss set off against salary (₹)",
                Money.plain(housePropertyLossCap), "s.71(3A), s.109(1)(b) from 1 April 2026"));
        out.add(new Entry("rebateIncomeCapOld", "Rebate: total income up to, old regime (₹)",
                Money.plain(rebateIncomeCapOld), "s.87A, s.156 from 1 April 2026"));
        out.add(new Entry("rebateMaxOld", "Maximum rebate, old regime (₹)", Money.plain(rebateMaxOld),
                "s.87A, s.156 from 1 April 2026"));
        out.add(new Entry("rebateIncomeCapNew", "Rebate: total income up to, new regime, FY 2025-26 onward (₹)",
                Money.plain(rebateIncomeCapNew), "s.87A as amended from 1 April 2025, s.156 from 1 April 2026."
                + " Just above it, the tax cannot exceed the income over it"));
        out.add(new Entry("rebateMaxNew", "Maximum rebate, new regime, FY 2025-26 onward (₹)",
                Money.plain(rebateMaxNew), "s.87A as amended from 1 April 2025, s.156 from 1 April 2026"));
        out.add(new Entry("rebateIncomeCapNew2024", "Rebate: total income up to, new regime, FY 2024-25 (₹)",
                Money.plain(rebateIncomeCapNew2024), "s.87A, for salary up to 31 March 2025."
                + " Just above it, the tax cannot exceed the income over it"));
        out.add(new Entry("rebateMaxNew2024", "Maximum rebate, new regime, FY 2024-25 (₹)",
                Money.plain(rebateMaxNew2024), "s.87A, for salary up to 31 March 2025"));
        out.add(new Entry("cap80c", "Ceiling on 80C + 80CCC + 80CCD(1) (₹)", Money.plain(cap80c), "s.80CCE, s.123 from 1 April 2026"));
        out.add(new Entry("cap80ccd1b", "Ceiling on the additional NPS deduction (₹)",
                Money.plain(cap80ccd1b), "s.80CCD(1B), s.124(3) from 1 April 2026"));
        out.add(new Entry("newRegimeAllowsChapterVia", "New regime allows Chapter VI-A (Chapter VIII) deductions",
                String.valueOf(newRegimeAllowsChapterVia),
                "false means only the employer NPS contribution is allowed under that regime"));
        out.add(new Entry("slabsOld", "Old-regime slabs (ceiling ₹ : rate %)", Slab.formatTable(slabsOld),
                "Finance Act for the year certified, for someone under 60 — used for"
                + " every old-regime employee; 0 is the open-ended top slab"));
        out.add(new Entry("slabsNew", "New-regime slabs, FY 2025-26 onward (ceiling ₹ : rate %)",
                Slab.formatTable(slabsNew), "s.115BAC from 1 April 2025, s.202 from 1 April 2026"
                + " — 0 is the open-ended top slab"));
        out.add(new Entry("slabsNew2024", "New-regime slabs, FY 2024-25 (ceiling ₹ : rate %)",
                Slab.formatTable(slabsNew2024), "s.115BAC, for salary up to 31 March 2025 (CBDT Circular 3/2025)"
                + " — 0 is the open-ended top slab"));
        out.add(new Entry("roundTotalIncomeToRupees", "Round total income to the nearest (₹)",
                String.valueOf(roundTotalIncomeToRupees),
                "s.288A, s.516 from 1 April 2026 — paise dropped, then the nearest ₹10, ₹5 going up"));
        return out;
    }

    /** Rebuilds the parameters from the edited text values. Anything absent keeps its current value. */
    public Params edit(Map<String, String> in) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Entry e : describe()) {
            m.put(e.key(), in.containsKey(e.key()) ? in.get(e.key()) : e.value());
        }
        return new Params(
                bps(m, "lateDeductionBpsPerMonth"),
                bps(m, "lateDepositBpsPerMonth"),
                Money.parse(m.get("feePerDayPaise")),
                whole(m, "depositByDayOfNextMonth"),
                monthDay(m, "marchDepositBy"),
                monthDayList(m.get("statementDue")),
                monthDay(m, "form16Due"),
                bps(m, "cessBps"),
                Money.parse(m.get("standardDeductionOld")),
                Money.parse(m.get("standardDeductionNew")),
                Money.parse(m.get("housePropertyLossCap")),
                Money.parse(m.get("rebateIncomeCapOld")),
                Money.parse(m.get("rebateMaxOld")),
                Money.parse(m.get("rebateIncomeCapNew")),
                Money.parse(m.get("rebateMaxNew")),
                Money.parse(m.get("cap80c")),
                Money.parse(m.get("cap80ccd1b")),
                Boolean.parseBoolean(m.get("newRegimeAllowsChapterVia").trim()),
                Slab.parseTable(m.get("slabsOld")),
                Slab.parseTable(m.get("slabsNew")),
                whole(m, "roundTotalIncomeToRupees"),
                Money.parse(m.get("rebateIncomeCapNew2024")),
                Money.parse(m.get("rebateMaxNew2024")),
                Slab.parseTable(m.get("slabsNew2024")));
    }

    private static String pct(int basisPoints) {
        return java.math.BigDecimal.valueOf(basisPoints, 2).stripTrailingZeros().toPlainString();
    }

    private static String monthDays(List<MonthDay> days) {
        StringBuilder b = new StringBuilder();
        for (MonthDay d : days) {
            b.append(b.length() == 0 ? "" : ", ").append(d.toString().substring(2));
        }
        return b.toString();
    }

    private static int bps(Map<String, String> m, String key) {
        String v = m.get(key).trim().replace("%", "");
        try {
            return new java.math.BigDecimal(v).movePointRight(2).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException(key + ": " + v + " is not a percentage");
        }
    }

    private static int whole(Map<String, String> m, String key) {
        try {
            return Integer.parseInt(m.get(key).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + ": " + m.get(key) + " is not a whole number");
        }
    }

    private static MonthDay monthDay(Map<String, String> m, String key) {
        return monthDay(m.get(key));
    }

    static MonthDay monthDay(String s) {
        String v = (s == null ? "" : s.trim());
        try {
            return MonthDay.parse(v.startsWith("--") ? v : "--" + v);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("a date must look like 05-31 (31 May), not " + s);
        }
    }

    static List<MonthDay> monthDayList(String s) {
        List<MonthDay> out = new ArrayList<>();
        for (String part : (s == null ? "" : s).split(",")) {
            if (!part.isBlank()) {
                out.add(monthDay(part));
            }
        }
        return out;
    }
}
