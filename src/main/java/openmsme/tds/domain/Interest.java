package openmsme.tds.domain;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;

/**
 * Interest on late deduction and late deposit, and the fee for a late statement,
 * computed from the editable {@link Params}. They are s.201(1A) and s.234E of the
 * 1961 Act, and s.398 and s.427 of the 2025 Act; the rates and dates are the same.
 *
 * <p><strong>How a "month or part of a month" is counted here.</strong> Both
 * limbs charge interest "for every month or part of a month". This
 * tool counts <em>calendar months touched</em>: tax deducted on 5 January and
 * deposited on 10 February is two months, because part of January and part of
 * February are each a month. That is the reckoning the department applies in
 * practice, and it is this tool's rule — if your assessing officer or the
 * utility computes it differently, the figure here is the one to question.
 *
 * <p>Interest on late deposit runs from the <em>date of deduction</em>, not
 * from the due date, once the due date has been missed.
 */
public final class Interest {

    private Interest() {
    }

    /** Calendar months touched between two dates, inclusive; 0 when {@code to} is not after {@code from}. */
    public static int monthsOrPart(LocalDate from, LocalDate to) {
        if (from == null || to == null || !to.isAfter(from)) {
            return 0;
        }
        long months = ChronoUnit.MONTHS.between(from.withDayOfMonth(1), to.withDayOfMonth(1));
        return (int) months + 1;
    }

    /** Rule 30, now rule 218: by the 7th of the following month, and for March by 30 April — both editable. */
    public static LocalDate depositDue(LocalDate deductionDate, Params params) {
        if (deductionDate.getMonthValue() == 3) {
            MonthDay md = params.marchDepositBy();
            return md.atYear(deductionDate.getYear() + (md.getMonthValue() <= 3 ? 1 : 0));
        }
        LocalDate nextMonth = deductionDate.withDayOfMonth(1).plusMonths(1);
        return nextMonth.withDayOfMonth(Math.min(params.depositByDayOfNextMonth(), nextMonth.lengthOfMonth()));
    }

    /** s.201(1A)(i), now s.398: the amount was paid or credited before tax was deducted from it. */
    public static long onLateDeduction(Deduction d, Params params) {
        int months = monthsOrPart(d.creditDate(), d.deductionDate());
        return months == 0 ? 0 : Money.bps(d.deducted(), (long) params.lateDeductionBpsPerMonth() * months);
    }

    /** s.201(1A)(ii), now s.398: the tax was deducted in time but deposited after the due date. */
    public static long onLateDeposit(Deduction d, LocalDate depositDate, Params params) {
        if (depositDate == null || !depositDate.isAfter(depositDue(d.deductionDate(), params))) {
            return 0;
        }
        int months = monthsOrPart(d.deductionDate(), depositDate);
        return Money.bps(d.deducted(), (long) params.lateDepositBpsPerMonth() * months);
    }

    /** Days a deposit is late by, for the row's explanation; 0 when it is in time. */
    public static long daysLate(LocalDate due, LocalDate actual) {
        return actual == null || !actual.isAfter(due) ? 0 : ChronoUnit.DAYS.between(due, actual);
    }

    /**
     * s.234E, now s.427: a fee for each day the statement is late, capped at the tax
     * deductible in that statement. The cap is part of the section itself.
     */
    public static long lateFilingFee(LocalDate due, LocalDate filedOn, long taxDeductible, Params params) {
        long days = daysLate(due, filedOn);
        if (days == 0) {
            return 0;
        }
        return Math.min(days * params.feePerDayPaise(), taxDeductible);
    }
}
