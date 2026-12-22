package openmsme.tds.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One quarter's statement, compiled: its deductee rows, the challans they are
 * allocated against, what reconciles and what does not, and the interest and
 * fee the figures imply.
 *
 * <p>The reconciliation is the point of it. A statement is accepted and then
 * processed against the challans actually credited to the deductor's account;
 * when the rows allocated to a challan add up to more than the challan, that is
 * a short payment and comes back as a demand. The tool refuses to call a
 * statement ready while that is true.
 */
public record Statement(
        Deductor deductor,
        Quarter quarter,
        FormType form,
        LocalDate compiledOn,
        LocalDate filedOn,
        LocalDate due,
        List<Row> rows,
        List<ChallanLine> challans,
        Totals totals,
        List<Finding> findings) {

    /** One deductee row with the challan it sits under and the interest it carries. */
    public record Row(Deduction deduction, String name, Challan challan, LocalDate depositDue,
                      long lateDeductionInterest, long lateDepositInterest, long daysLate) {

        public long interest() {
            return lateDeductionInterest + lateDepositInterest;
        }
    }

    /** One challan with what has been allocated against it. */
    public record ChallanLine(Challan challan, int rowCount, long allocated, long allocatedElsewhere) {

        /** What is left of the challan's tax, surcharge and cess, over every statement; negative is a short payment. */
        public long balance() {
            return challan.deductionPart() - allocated - allocatedElsewhere;
        }
    }

    public record Totals(long amountPaid, long tds, long surcharge, long cess, long deducted,
                         long challanDeductionPart, long challanInterest, long challanFee,
                         long interestDue, long feeDue) {
    }

    public boolean ready() {
        return count(Finding.Severity.BLOCKER) == 0;
    }

    public int count(Finding.Severity severity) {
        return (int) findings.stream().filter(f -> f.severity() == severity).count();
    }

    public static Statement compile(Book book, Quarter quarter, FormType form, LocalDate today) {
        Params params = book.params();
        TdsLaw law = quarter.law();
        String formName = form.name(law);
        List<Finding> findings = new ArrayList<>();
        List<Row> rows = new ArrayList<>();

        List<Deduction> mine = book.deductions().stream()
                .filter(d -> d.form() == form && d.quarter().equals(quarter))
                .sorted(Comparator.comparing(Deduction::deductionDate).thenComparing(Deduction::id))
                .toList();

        Map<String, long[]> allocated = new LinkedHashMap<>();   // challan id -> {sum, count}
        long amountPaid = 0;
        long tds = 0;
        long surcharge = 0;
        long cess = 0;
        long interestDue = 0;

        for (Deduction d : mine) {
            TdsLaw rowLaw = d.law();
            Deductee who = book.deductees().get(d.pan());
            Challan challan = d.challanId().isEmpty() ? null : book.challans().get(d.challanId());
            long lateDeduction = Interest.onLateDeduction(d, params);
            long lateDeposit = challan == null ? 0 : Interest.onLateDeposit(d, challan.depositDate(), params);
            LocalDate depositDue = Interest.depositDue(d.deductionDate(), params);
            long days = challan == null ? 0 : Interest.daysLate(depositDue, challan.depositDate());
            rows.add(new Row(d, who == null ? "" : who.name(), challan, depositDue,
                    lateDeduction, lateDeposit, days));

            amountPaid += d.amountPaid();
            tds += d.tds();
            surcharge += d.surcharge();
            cess += d.cess();
            interestDue += lateDeduction + lateDeposit;

            if (who == null) {
                findings.add(Finding.blocker(d.id(), "no deductee is recorded for PAN " + d.pan() + "."));
            } else if (who.kind().form() != form) {
                findings.add(Finding.blocker(d.id(), who.name() + " is recorded as a "
                        + who.kind().name().toLowerCase() + ", whose deductions belong in Form "
                        + who.kind().form().name(law) + ", not " + formName + "."));
            }
            if (!Pan.valid(d.pan())) {
                findings.add(Finding.blocker(d.id(), "\"" + d.pan() + "\" is not the structure of a PAN"
                        + " (five letters, four digits, one letter). The statement will not validate without one."));
            }
            Finding section = rowLaw.checkSection(d.id(), d.section(), form);
            if (section != null) {
                findings.add(section);
            }
            if (d.deductedAfterItsActEnded()) {
                findings.add(Finding.warning(d.id(), "deducted on " + d.deductionDate() + ", after this quarter, but"
                        + " paid or credited on " + d.creditDate() + ". The " + law.title() + " still applies to it, so it"
                        + " goes on Form " + formName + " under its old section, not on Form "
                        + form.name(TdsLaw.ACT_2025) + ", and this is the last quarter Form " + formName + " covers."
                        + " Check that your utility accepts that date of deduction. If this statement has been filed, it needs"
                        + " a correction."));
            }
            if (challan == null) {
                if (d.deducted() > 0) {
                    findings.add(Finding.blocker(d.id(), "₹" + Money.rupees(d.deducted())
                            + " is not allocated to any challan. Every rupee in the statement has to sit"
                            + " under one."));
                }
            } else {
                if (challan.form() != form) {
                    findings.add(Finding.blocker(d.id(), "challan " + challan.reference()
                            + " is recorded against Form " + challan.form().name(law) + ", not " + formName + "."));
                }
                if (challan.depositDate().isBefore(d.deductionDate())) {
                    findings.add(Finding.blocker(d.id(), "the challan was deposited on " + challan.depositDate()
                            + ", before tax was deducted on " + d.deductionDate() + "."));
                }
                long[] agg = allocated.computeIfAbsent(challan.id(), k -> new long[2]);
                agg[0] += d.deducted();
                agg[1]++;
            }
            if (d.amountPaid() > 0 && d.deducted() == 0) {
                findings.add(Finding.warning(d.id(), "nothing was deducted from ₹" + Money.rupees(d.amountPaid())
                        + " under " + (rowLaw == TdsLaw.ACT_1961 ? "s." : "code ") + d.section()
                        + ". Record the reason in the note — a certificate, a"
                        + " declaration, or a threshold not yet crossed."));
            }
            if (lateDeduction > 0) {
                findings.add(Finding.warning(d.id(), "paid or credited on " + d.creditDate() + " but deducted on "
                        + d.deductionDate() + ": interest of ₹" + Money.rupees(lateDeduction)
                        + " under s." + rowLaw.cite("201(1A)(i)") + " (" + Interest.monthsOrPart(d.creditDate(), d.deductionDate())
                        + " month(s) or part)." + (form == FormType.Q24 ? " Tax on salary is deducted when the salary is paid: if "
                        + d.creditDate() + " is only the date it was credited, change it to the date it was paid." : "")));
            }
            if (lateDeposit > 0) {
                findings.add(Finding.warning(d.id(), "deposited " + days + " day(s) after the due date of "
                        + depositDue + ": interest of ₹"
                        + Money.rupees(lateDeposit) + " under s." + rowLaw.cite("201(1A)(ii)") + " ("
                        + Interest.monthsOrPart(d.deductionDate(), challan.depositDate())
                        + " month(s) or part, from the date of deduction)."));
            }
        }

        List<ChallanLine> lines = new ArrayList<>();
        long challanDeductionPart = 0;
        long challanInterest = 0;
        long challanFee = 0;
        for (Challan c : book.challans().values()) {
            long[] agg = allocated.get(c.id());
            boolean used = agg != null;
            if (!used && (c.form() != form || !quarterOwnsChallan(c, quarter, params))) {
                continue;   // a challan for another form or another quarter, with nothing of ours on it
            }
            long sum = used ? agg[0] : 0;
            long elsewhere = book.deductions().stream().filter(d -> d.challanId().equals(c.id()))
                    .mapToLong(Deduction::deducted).sum() - sum;
            if (!used && elsewhere > 0) {
                continue;   // paid in these months for another quarter's rows, like March tax on 30 April
            }
            long all = sum + elsewhere;
            String also = elsewhere == 0 ? "" : " (₹" + Money.rupees(elsewhere) + " of it in other statements)";
            lines.add(new ChallanLine(c, used ? (int) agg[1] : 0, sum, elsewhere));
            challanDeductionPart += c.deductionPart();
            challanInterest += c.interest();
            challanFee += c.fee();
            if (all > c.deductionPart()) {
                findings.add(Finding.blocker(c.id(), "short payment: rows allocated to challan " + c.reference()
                        + " add up to ₹" + Money.rupees(all) + also + " but only ₹" + Money.rupees(c.deductionPart())
                        + " was deposited as tax, surcharge and cess — ₹" + Money.rupees(all - c.deductionPart())
                        + " short."));
            } else if (all < c.deductionPart()) {
                findings.add(Finding.warning(c.id(), "₹" + Money.rupees(c.deductionPart() - all) + " of challan "
                        + c.reference() + " is not allocated to any row."));
            }
            if (!c.bsrLooksValid()) {
                findings.add(Finding.warning(c.id(), "\"" + c.bsrCode()
                        + "\" is not a seven-digit BSR code. Take it from the challan counterfoil."));
            }
            if (c.serial().isEmpty()) {
                findings.add(Finding.warning(c.id(), "challan deposited on " + c.depositDate()
                        + " has no challan serial number."));
            }
        }
        lines.sort(Comparator.comparing((ChallanLine l) -> l.challan().depositDate())
                .thenComparing(l -> l.challan().id()));

        long deducted = tds + surcharge + cess;
        LocalDate due = quarter.statementDue(params);
        LocalDate feeAsOf = book.filedOn(quarter, form) != null ? book.filedOn(quarter, form) : today;
        long feeDue = deducted == 0 ? 0 : Interest.lateFilingFee(due, feeAsOf, deducted, params);

        if (interestDue > challanInterest) {
            findings.add(Finding.blocker("", "interest of ₹" + Money.rupees(interestDue)
                    + " arises under s." + law.cite("201(1A)") + " on these rows, but the challans in this statement carry only ₹"
                    + Money.rupees(challanInterest) + " of interest. Deposit the difference before filing."));
        }
        if (feeDue > 0) {
            String when = book.filedOn(quarter, form) != null
                    ? "filed on " + book.filedOn(quarter, form) : "not filed yet, as of " + today;
            findings.add(Finding.warning("", "the statement was due on " + due + " and is " + when + ": a fee of ₹"
                    + Money.rupees(feeDue) + " arises under s." + law.cite("234E") + " (₹" + Money.rupees(params.feePerDayPaise())
                    + " a day, capped at the tax deductible). A late statement is usually not accepted until the"
                    + " fee is deposited — confirm with the utility you file with."));
            if (feeDue > challanFee) {
                findings.add(Finding.warning("", "₹" + Money.rupees(feeDue - challanFee)
                        + " of the s." + law.cite("234E") + " fee is not yet in any challan in this statement."));
            }
        }
        if (mine.isEmpty()) {
            findings.add(Finding.warning("", "nothing is recorded for " + quarter.label() + " in Form "
                    + formName + " yet."));
        }
        Deductor deductor = book.deductor();
        if (deductor.name().isEmpty()) {
            findings.add(Finding.blocker("", "the deductor's name has not been recorded."));
        }
        if (!Deductor.validTan(deductor.tan())) {
            findings.add(Finding.blocker("", "\"" + deductor.tan() + "\" is not the structure of a TAN"
                    + " (four letters, five digits, one letter). The statement is filed under the TAN."));
        }
        if (form == FormType.Q24 && quarter.number() == 4) {
            for (String pan : panOfFy(book, quarter.fyStartYear())) {
                Deductee who = book.deductees().get(pan);
                if (who != null && !who.hasSalary(quarter.fyStartYear())) {
                    findings.add(Finding.warning("", "no salary detail is recorded for " + who.name() + " (" + pan
                            + ") for " + quarter.financialYear() + ". The fourth-quarter statement carries the"
                            + " year-end salary breakup, and " + law.cite("Form 16") + " cannot be worked out without it."));
                }
            }
        }

        Totals totals = new Totals(amountPaid, tds, surcharge, cess, deducted, challanDeductionPart,
                challanInterest, challanFee, interestDue, feeDue);
        return new Statement(deductor, quarter, form, today, book.filedOn(quarter, form), due,
                List.copyOf(rows), List.copyOf(lines), totals, List.copyOf(findings));
    }

    /** PANs with any salary deduction in the financial year the quarter belongs to. */
    private static List<String> panOfFy(Book book, int fyStartYear) {
        return book.deductions().stream()
                .filter(d -> d.form() == FormType.Q24 && d.quarter().fyStartYear() == fyStartYear)
                .map(Deduction::pan).distinct().sorted().toList();
    }

    /** Whether an unallocated challan plausibly belongs to this quarter: paid for a deduction month in it. */
    private static boolean quarterOwnsChallan(Challan c, Quarter quarter, Params params) {
        LocalDate deposited = c.depositDate();
        return quarter.contains(deposited)
                || quarter.contains(deposited.minusMonths(1))
                || deposited.equals(Interest.depositDue(quarter.lastDay(), params));
    }
}
