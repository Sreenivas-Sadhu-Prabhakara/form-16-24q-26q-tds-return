package openmsme.tds.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class InterestTest {

    private static final Params P = Params.defaults();

    private static Deduction row(String credit, String deducted, String tds) {
        return new Deduction("D1", FormType.Q26, "ABCPK1234F", "194C", Money.parse("100000"),
                Money.parse(tds), 0, 0, LocalDate.parse(credit), LocalDate.parse(deducted), "", "");
    }

    @Test
    void aMonthOrPartIsACalendarMonthTouched() {
        assertEquals(0, Interest.monthsOrPart(LocalDate.parse("2026-01-05"), LocalDate.parse("2026-01-05")));
        assertEquals(1, Interest.monthsOrPart(LocalDate.parse("2026-01-05"), LocalDate.parse("2026-01-31")));
        assertEquals(2, Interest.monthsOrPart(LocalDate.parse("2026-01-31"), LocalDate.parse("2026-02-01")));
        assertEquals(3, Interest.monthsOrPart(LocalDate.parse("2026-01-05"), LocalDate.parse("2026-03-01")));
        assertEquals(13, Interest.monthsOrPart(LocalDate.parse("2026-01-05"), LocalDate.parse("2027-01-05")));
        assertEquals(0, Interest.monthsOrPart(LocalDate.parse("2026-03-01"), LocalDate.parse("2026-01-05")));
    }

    @Test
    void theDepositDueDateIsTheSeventhExceptForMarch() {
        assertEquals(LocalDate.parse("2026-08-07"), Interest.depositDue(LocalDate.parse("2026-07-15"), P));
        assertEquals(LocalDate.parse("2027-01-07"), Interest.depositDue(LocalDate.parse("2026-12-31"), P));
        // March is the exception: 30 April of the same calendar year.
        assertEquals(LocalDate.parse("2027-04-30"), Interest.depositDue(LocalDate.parse("2027-03-31"), P));
        assertEquals(LocalDate.parse("2027-03-07"), Interest.depositDue(LocalDate.parse("2027-02-28"), P));
    }

    @Test
    void lateDeductionCarriesOnePerCentAMonth() {
        // Credited 20 June, deducted 5 July: June and July are each a month, so 2% of ₹10,000.
        assertEquals(Money.parse("200"), Interest.onLateDeduction(row("2026-06-20", "2026-07-05", "10000"), P));
        assertEquals(0L, Interest.onLateDeduction(row("2026-06-20", "2026-06-20", "10000"), P));
        // Same month, a few days late: still one month.
        assertEquals(Money.parse("100"), Interest.onLateDeduction(row("2026-06-02", "2026-06-20", "10000"), P));
    }

    @Test
    void lateDepositCarriesOneAndAHalfPerCentAMonthFromTheDateOfDeduction() {
        Deduction d = row("2026-07-05", "2026-07-05", "10000");
        assertEquals(0L, Interest.onLateDeposit(d, LocalDate.parse("2026-08-07"), P), "on the due date");
        // Deducted 5 July, deposited 8 August: July and August, 1.5% x 2 of ₹10,000.
        assertEquals(Money.parse("300"), Interest.onLateDeposit(d, LocalDate.parse("2026-08-08"), P));
        // Deposited 1 September: July, August and September.
        assertEquals(Money.parse("450"), Interest.onLateDeposit(d, LocalDate.parse("2026-09-01"), P));
        assertEquals(0L, Interest.onLateDeposit(d, null, P));
    }

    @Test
    void theLateFilingFeeAccruesDailyAndIsCappedAtTheTaxDeductible() {
        LocalDate due = LocalDate.parse("2026-07-31");
        assertEquals(0L, Interest.lateFilingFee(due, LocalDate.parse("2026-07-31"), Money.parse("100000"), P));
        assertEquals(Money.parse("2000"), Interest.lateFilingFee(due, LocalDate.parse("2026-08-10"),
                Money.parse("100000"), P));
        // 500 days at ₹200 would be ₹1,00,000, but the tax deductible is only ₹5,000.
        assertEquals(Money.parse("5000"), Interest.lateFilingFee(due, due.plusDays(500), Money.parse("5000"), P));
        assertEquals(0L, Interest.lateFilingFee(due, null, Money.parse("5000"), P));
        assertEquals(10L, Interest.daysLate(due, due.plusDays(10)));
    }

    @Test
    void everyRateComesFromTheParameters() {
        Params doubled = P.edit(java.util.Map.of("lateDepositBpsPerMonth", "3",
                "feePerDayPaise", "500", "depositByDayOfNextMonth", "10"));
        Deduction d = row("2026-07-05", "2026-07-05", "10000");
        assertEquals(LocalDate.parse("2026-08-10"), Interest.depositDue(d.deductionDate(), doubled));
        assertEquals(Money.parse("600"), Interest.onLateDeposit(d, LocalDate.parse("2026-08-11"), doubled));
        assertEquals(Money.parse("5000"), Interest.lateFilingFee(LocalDate.parse("2026-07-31"),
                LocalDate.parse("2026-08-10"), Money.parse("100000"), doubled));
    }
}
