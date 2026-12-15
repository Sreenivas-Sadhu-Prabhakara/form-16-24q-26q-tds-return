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
        int roundTotalIncomeToRupees) {

    public Params {
        if (lateDeductionBpsPerMonth < 0 || lateDepositBpsPerMonth < 0 || cessBps < 0
                || feePerDayPaise < 0 || standardDeductionOld < 0 || standardDeductionNew < 0
                || housePropertyLossCap < 0 || rebateMaxOld < 0 || rebateMaxNew < 0
                || cap80c < 0 || cap80ccd1b < 0) {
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
    }

    /**
     * The figures the tool starts with. Every one of them must be checked
     * before a statement or certificate goes out.
     */
    public static Params defaults() {
        return new Params(
                100,                       // s.201(1A)(i) 1% a month on late deduction
                150,                       // s.201(1A)(ii) 1.5% a month on late deposit
                Money.parse("200"),        // s.234E fee a day
                7,                         // rule 30: by the 7th of the following month
                MonthDay.of(4, 30),        // rule 30: March, by 30 April
                List.of(MonthDay.of(7, 31), MonthDay.of(10, 31), MonthDay.of(1, 31), MonthDay.of(5, 31)),
                MonthDay.of(6, 15),        // rule 31: Form 16 by 15 June
                400,                       // health and education cess 4%
                Money.parse("50000"),      // s.16(ia) standard deduction, old regime
                Money.parse("75000"),      // s.16(ia) standard deduction, s.115BAC regime
                Money.parse("200000"),     // s.71(3A) set-off of house-property loss against salary
                Money.parse("500000"),     // s.87A, old regime: total income up to
                Money.parse("12500"),      // s.87A, old regime: maximum rebate
                Money.parse("700000"),     // s.87A, s.115BAC regime: total income up to
                Money.parse("25000"),      // s.87A, s.115BAC regime: maximum rebate
                Money.parse("150000"),     // s.80CCE ceiling on 80C/80CCC/80CCD(1)
                Money.parse("50000"),      // s.80CCD(1B) additional NPS
                false,                     // Chapter VI-A deductions under s.115BAC
                Slab.parseTable("250000:0, 500000:5, 1000000:20, 0:30"),
                Slab.parseTable("400000:0, 800000:5, 1200000:10, 1600000:15, 2000000:20, 2400000:25, 0:30"),
                10);                       // s.288A rounding of total income
    }

    /** One editable parameter: its key, what it is, its value as text, and the rule behind it. */
    public record Entry(String key, String label, String value, String note) {
    }

    public List<Entry> describe() {
        List<Entry> out = new ArrayList<>();
        out.add(new Entry("lateDeductionBpsPerMonth", "Interest on late deduction (% a month)",
                pct(lateDeductionBpsPerMonth), "s.201(1A)(i) — every month or part of a month"));
        out.add(new Entry("lateDepositBpsPerMonth", "Interest on late deposit (% a month)",
                pct(lateDepositBpsPerMonth), "s.201(1A)(ii) — every month or part of a month"));
        out.add(new Entry("feePerDayPaise", "Late filing fee a day (₹)", Money.plain(feePerDayPaise),
                "s.234E — capped at the tax deductible in the statement"));
        out.add(new Entry("depositByDayOfNextMonth", "Deposit by day of the next month",
                String.valueOf(depositByDayOfNextMonth), "rule 30"));
        out.add(new Entry("marchDepositBy", "March deductions: deposit by (MM-DD)", marchDepositBy.toString().substring(2),
                "rule 30"));
        out.add(new Entry("statementDue", "Statement due dates Q1-Q4 (MM-DD)", monthDays(statementDue),
                "rule 31A — confirm against the current FVU/RPU"));
        out.add(new Entry("form16Due", "Form 16 due (MM-DD)", form16Due.toString().substring(2), "rule 31"));
        out.add(new Entry("cessBps", "Health and education cess (%)", pct(cessBps), "on income tax plus surcharge"));
        out.add(new Entry("standardDeductionOld", "Standard deduction, old regime (₹)",
                Money.plain(standardDeductionOld), "s.16(ia)"));
        out.add(new Entry("standardDeductionNew", "Standard deduction, s.115BAC regime (₹)",
                Money.plain(standardDeductionNew), "s.16(ia)"));
        out.add(new Entry("housePropertyLossCap", "House-property loss set off against salary (₹)",
                Money.plain(housePropertyLossCap), "s.71(3A)"));
        out.add(new Entry("rebateIncomeCapOld", "s.87A rebate: total income up to, old regime (₹)",
                Money.plain(rebateIncomeCapOld), "s.87A"));
        out.add(new Entry("rebateMaxOld", "s.87A maximum rebate, old regime (₹)", Money.plain(rebateMaxOld), "s.87A"));
        out.add(new Entry("rebateIncomeCapNew", "s.87A rebate: total income up to, s.115BAC regime (₹)",
                Money.plain(rebateIncomeCapNew), "s.87A"));
        out.add(new Entry("rebateMaxNew", "s.87A maximum rebate, s.115BAC regime (₹)",
                Money.plain(rebateMaxNew), "s.87A"));
        out.add(new Entry("cap80c", "Ceiling on 80C + 80CCC + 80CCD(1) (₹)", Money.plain(cap80c), "s.80CCE"));
        out.add(new Entry("cap80ccd1b", "Ceiling on the additional NPS deduction (₹)",
                Money.plain(cap80ccd1b), "s.80CCD(1B)"));
        out.add(new Entry("newRegimeAllowsChapterVia", "s.115BAC regime allows Chapter VI-A deductions",
                String.valueOf(newRegimeAllowsChapterVia),
                "false means only the employer NPS contribution is allowed under that regime"));
        out.add(new Entry("slabsOld", "Old-regime slabs (ceiling ₹ : rate %)", Slab.formatTable(slabsOld),
                "Finance Act for the year certified — 0 is the open-ended top slab"));
        out.add(new Entry("slabsNew", "s.115BAC slabs (ceiling ₹ : rate %)", Slab.formatTable(slabsNew),
                "Finance Act for the year certified — 0 is the open-ended top slab"));
        out.add(new Entry("roundTotalIncomeToRupees", "Round total income down to (₹)",
                String.valueOf(roundTotalIncomeToRupees),
                "s.288A — this tool rounds down; confirm the rounding your utility applies"));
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
                whole(m, "roundTotalIncomeToRupees"));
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
