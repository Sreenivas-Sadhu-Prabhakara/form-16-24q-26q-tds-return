package openmsme.tds.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Part B of the certificate under s.203 of the Income-tax Act, 1961 read with
 * rule 31 — the annexure that shows how the year's tax on an employee's salary
 * was arrived at, and what was deducted against it.
 *
 * <p>Part A, the quarterly summary of tax deducted and deposited, is generated
 * and digitally signed by TRACES from the accepted 24Q statements; it cannot be
 * produced here and this tool does not pretend to. What it gives you is the
 * Part-B computation and a quarterly summary <em>from your own register</em>,
 * to check against the Part A you download before merging the two.
 */
public record Form16(
        Deductor deductor,
        String pan,
        String name,
        int fyStartYear,
        SalaryDetail detail,
        List<Line> lines,
        List<QuarterLine> quarters,
        long totalIncome,
        long netTaxPayable,
        long taxDeducted,
        long shortfall,
        LocalDate due,
        LocalDate compiledOn,
        List<Finding> findings) {

    /**
     * One line of the computation. {@code level} 0 is a numbered head, 1 a
     * component of it; {@code emphasis} marks the lines a reader looks for.
     */
    public record Line(String number, String label, long amount, int level, boolean emphasis, String note) {

        static Line of(String number, String label, long amount) {
            return new Line(number, label, amount, 0, false, "");
        }

        static Line sub(String number, String label, long amount, String note) {
            return new Line(number, label, amount, 1, false, note);
        }

        static Line total(String number, String label, long amount) {
            return new Line(number, label, amount, 0, true, "");
        }
    }

    /** Tax deducted and deposited in one quarter, from this tool's own register. */
    public record QuarterLine(Quarter quarter, long deducted, long depositedUnderChallans, boolean reconciled) {
    }

    public String financialYear() {
        return "FY " + fyStartYear + "-" + String.format("%02d", (fyStartYear + 1) % 100);
    }

    public String assessmentYearNote() {
        return "assessment year " + (fyStartYear + 1) + "-" + String.format("%02d", (fyStartYear + 2) % 100);
    }

    public boolean ready() {
        return findings.stream().noneMatch(f -> f.severity() == Finding.Severity.BLOCKER);
    }

    public static Form16 compile(Book book, String pan, int fyStartYear, LocalDate today) {
        Params p = book.params();
        String key = Pan.normalise(pan);
        Deductee who = book.deductees().get(key);
        if (who == null) {
            throw new IllegalArgumentException("no deductee is recorded with PAN " + key);
        }
        SalaryDetail s = who.salary(fyStartYear);
        List<Finding> findings = new ArrayList<>();
        List<Line> lines = new ArrayList<>();

        // ---- 1 to 6: salary and the deductions under s.16 ----
        lines.add(Line.of("1", "Gross salary", 0));
        lines.add(Line.sub("1(a)", "Salary as per s.17(1)", s.salary17x1(), ""));
        lines.add(Line.sub("1(b)", "Value of perquisites u/s 17(2)", s.perquisites17x2(), ""));
        lines.add(Line.sub("1(c)", "Profits in lieu of salary u/s 17(3)", s.profitsInLieu17x3(), ""));
        long gross = s.grossSalary();
        lines.add(Line.total("1(d)", "Total", gross));
        lines.add(Line.of("2", "Less: allowances to the extent exempt u/s 10", s.exemptUnderSection10()));
        if (!s.exemptNote().isEmpty()) {
            lines.add(Line.sub("", s.exemptNote(), 0, "as entered"));
        }
        long afterExempt = Math.max(0, gross - s.exemptUnderSection10());
        lines.add(Line.total("3", "Total", afterExempt));

        long standard = Math.min(s.regime() == Regime.OLD ? p.standardDeductionOld() : p.standardDeductionNew(),
                afterExempt);
        lines.add(Line.of("4", "Deductions under s.16", 0));
        lines.add(Line.sub("4(a)", "Standard deduction u/s 16(ia)", standard,
                "the lower of the limit and the salary itself"));
        lines.add(Line.sub("4(b)", "Entertainment allowance u/s 16(ii)", s.entertainment16xii(), ""));
        lines.add(Line.sub("4(c)", "Tax on employment u/s 16(iii)", s.professionalTax16xiii(), ""));
        long section16 = Money.sum(standard, s.entertainment16xii(), s.professionalTax16xiii());
        lines.add(Line.total("5", "Total deductions under s.16", section16));
        long salaryIncome = Math.max(0, afterExempt - section16);
        lines.add(Line.total("6", "Income chargeable under the head “Salaries”", salaryIncome));

        // ---- 7 to 8: other income and the house-property loss ----
        long hpLoss = Math.min(s.housePropertyLoss(), p.housePropertyLossCap());
        lines.add(Line.of("7", "Add: any other income reported by the employee u/s 192(2B)",
                s.otherIncome192x2B()));
        lines.add(Line.sub("7(a)", "Less: loss from house property set off", hpLoss,
                hpLoss < s.housePropertyLoss()
                        ? "capped at ₹" + Money.rupees(p.housePropertyLossCap()) + " under s.71(3A)" : ""));
        long gti = Math.max(0, salaryIncome + s.otherIncome192x2B() - hpLoss);
        lines.add(Line.total("8", "Gross total income", gti));

        // ---- 9 to 11: Chapter VI-A and total income ----
        boolean viaAllowed = s.regime() == Regime.OLD || p.newRegimeAllowsChapterVia();
        long c80c = Math.min(s.ded80c(), p.cap80c());
        long c80ccd1b = Math.min(s.ded80ccd1b(), p.cap80ccd1b());
        long other = s.dedOtherChapterVia();
        if (!viaAllowed) {
            c80c = 0;
            c80ccd1b = 0;
            other = 0;
        }
        lines.add(Line.of("9", "Deductions under Chapter VI-A", 0));
        lines.add(Line.sub("9(a)", "s.80C, 80CCC and 80CCD(1)", c80c,
                viaAllowed ? (s.ded80c() > p.cap80c()
                        ? "₹" + Money.rupees(s.ded80c()) + " claimed, capped at ₹" + Money.rupees(p.cap80c())
                        + " under s.80CCE" : "")
                        : "not allowed under the s.115BAC regime by the current parameters"));
        lines.add(Line.sub("9(b)", "s.80CCD(1B) — additional contribution to the NPS", c80ccd1b,
                viaAllowed && s.ded80ccd1b() > p.cap80ccd1b()
                        ? "₹" + Money.rupees(s.ded80ccd1b()) + " claimed, capped at ₹"
                        + Money.rupees(p.cap80ccd1b()) : ""));
        lines.add(Line.sub("9(c)", "s.80CCD(2) — employer's contribution to the NPS", s.ded80ccd2(), ""));
        lines.add(Line.sub("9(d)", "Other deductions under Chapter VI-A", other,
                s.chapterViaNote()));
        long chapterVia = Math.min(Money.sum(c80c, c80ccd1b, s.ded80ccd2(), other), gti);
        lines.add(Line.total("10", "Aggregate deductible under Chapter VI-A", chapterVia));
        long totalIncome = Money.roundDownToRupees(Math.max(0, gti - chapterVia), p.roundTotalIncomeToRupees());
        lines.add(Line.total("11", "Total income", totalIncome));

        // ---- 12 to 18: the tax ----
        List<Slab> slabs = s.regime() == Regime.OLD ? p.slabsOld() : p.slabsNew();
        long taxOnIncome = Slab.taxOn(totalIncome, slabs);
        long rebateCap = s.regime() == Regime.OLD ? p.rebateIncomeCapOld() : p.rebateIncomeCapNew();
        long rebateMax = s.regime() == Regime.OLD ? p.rebateMaxOld() : p.rebateMaxNew();
        long rebate = totalIncome <= rebateCap ? Math.min(taxOnIncome, rebateMax) : 0;
        long afterRebate = taxOnIncome - rebate;
        long cess = Money.bps(afterRebate + s.surcharge(), p.cessBps());
        long totalTax = Money.sum(afterRebate, s.surcharge(), cess);
        long netTax = Math.max(0, totalTax - s.relief89());

        lines.add(Line.of("12", "Tax on total income (" + s.regime().label() + ")", taxOnIncome));
        lines.add(Line.of("13", "Less: rebate u/s 87A", rebate));
        lines.add(Line.of("14", "Add: surcharge, as entered", s.surcharge()));
        lines.add(Line.of("15", "Add: health and education cess", cess));
        lines.add(Line.total("16", "Total tax, surcharge and cess", totalTax));
        lines.add(Line.of("17", "Less: relief u/s 89", s.relief89()));
        lines.add(Line.total("18", "Net tax payable", netTax));

        // ---- 19 to 20: what was actually deducted, from this tool's register ----
        List<QuarterLine> quarters = new ArrayList<>();
        long deducted = 0;
        for (int n = 1; n <= 4; n++) {
            Quarter q = new Quarter(fyStartYear, n);
            long qDeducted = 0;
            long qDeposited = 0;
            boolean reconciled = true;
            for (Deduction d : book.deductions()) {
                if (d.form() != FormType.Q24 || !d.pan().equals(key) || !q.contains(d.deductionDate())) {
                    continue;
                }
                qDeducted += d.deducted();
                Challan c = d.challanId().isEmpty() ? null : book.challans().get(d.challanId());
                if (c == null) {
                    reconciled = false;
                } else {
                    qDeposited += d.deducted();
                }
            }
            deducted += qDeducted;
            quarters.add(new QuarterLine(q, qDeducted, qDeposited, reconciled));
            if (!reconciled) {
                findings.add(Finding.warning("", "some salary deductions in " + q.label() + " are not allocated to a"
                        + " challan. Part A on TRACES shows only what is credited against challans, so the"
                        + " certificate will not match until the statement reconciles."));
            }
        }
        lines.add(Line.of("19", "Less: tax deducted at source on salary, from this register", deducted));
        long shortfall = netTax - deducted;
        lines.add(Line.total("20", shortfall >= 0 ? "Shortfall still to be deducted" : "Excess deducted",
                Math.abs(shortfall)));

        // ---- findings ----
        if (s.isEmpty()) {
            findings.add(Finding.blocker("", "no salary detail is recorded for " + who.name() + " for "
                    + "FY " + fyStartYear + "-" + String.format("%02d", (fyStartYear + 1) % 100)
                    + ". Part B cannot be worked out without the year's salary, exemptions and deductions."));
        }
        if (who.kind() != Deductee.Kind.EMPLOYEE) {
            findings.add(Finding.blocker("", who.name() + " is recorded as a vendor. Form 16 certifies tax"
                    + " deducted from salary under s.192; a vendor's certificate is Form 16A."));
        }
        if (book.deductor().name().isEmpty() || !Deductor.validTan(book.deductor().tan())) {
            findings.add(Finding.blocker("", "the certificate carries the deductor's name and TAN; record them"
                    + " before issuing it."));
        }
        if (shortfall > 0 && !s.isEmpty()) {
            findings.add(Finding.warning("", "₹" + Money.rupees(shortfall) + " less has been deducted than the"
                    + " year's liability. s.192 requires the employer to deduct the balance from the remaining"
                    + " salary of the year."));
        } else if (shortfall < 0) {
            findings.add(Finding.warning("", "₹" + Money.rupees(-shortfall) + " more has been deducted than the"
                    + " year's liability on these figures. Check the figures before the employee claims a refund."));
        }
        if (s.regime() == Regime.NEW && s.exemptUnderSection10() > 0) {
            findings.add(Finding.warning("", "most allowances exempt u/s 10 are not available under the s.115BAC"
                    + " regime. ₹" + Money.rupees(s.exemptUnderSection10()) + " is being deducted at line 2 as"
                    + " entered — check which exemptions you have included."));
        }
        if (s.regime() == Regime.NEW && (s.entertainment16xii() > 0 || s.professionalTax16xiii() > 0)) {
            findings.add(Finding.warning("", "the s.115BAC regime does not generally allow the s.16(ii)"
                    + " entertainment allowance or the s.16(iii) tax on employment. They are being deducted as"
                    + " entered — check them."));
        }
        if (!viaAllowed && Money.sum(s.ded80c(), s.ded80ccd1b(), s.dedOtherChapterVia()) > 0) {
            findings.add(Finding.warning("", "₹"
                    + Money.rupees(Money.sum(s.ded80c(), s.ded80ccd1b(), s.dedOtherChapterVia()))
                    + " of Chapter VI-A deductions has been entered but is not allowed under the s.115BAC regime"
                    + " by the current parameters. Only the employer's NPS contribution u/s 80CCD(2) is allowed."));
        }
        LocalDate due = p.form16Due().atYear(fyStartYear + 1);
        if (today.isAfter(due)) {
            findings.add(Finding.warning("", "the certificate for " + "FY " + fyStartYear + "-"
                    + String.format("%02d", (fyStartYear + 1) % 100) + " was due on " + due
                    + " under rule 31. Check the current due date and the consequence of a late certificate."));
        }

        return new Form16(book.deductor(), key, who.name(), fyStartYear, s, List.copyOf(lines),
                List.copyOf(quarters), totalIncome, netTax, deducted, shortfall, due, today,
                List.copyOf(findings));
    }
}
