package openmsme.tds.domain;

import static openmsme.tds.domain.Fixtures.EMPLOYEE;
import static openmsme.tds.domain.Fixtures.Q2;
import static openmsme.tds.domain.Fixtures.TODAY;
import static openmsme.tds.domain.Fixtures.VENDOR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class StatementTest {

    private static Statement q2(Book b) {
        return Statement.compile(b, Q2, FormType.Q26, TODAY);
    }

    private static List<String> messages(Statement st, Finding.Severity severity) {
        return st.findings().stream().filter(f -> f.severity() == severity).map(Finding::message).toList();
    }

    @Test
    void aReconciledQuarterIsReadyAndAddsUp() {
        Statement st = q2(Fixtures.reconciledQ2());
        assertTrue(st.ready(), String.valueOf(messages(st, Finding.Severity.BLOCKER)));
        assertEquals(0, st.count(Finding.Severity.WARNING), String.valueOf(messages(st, Finding.Severity.WARNING)));
        assertEquals(1, st.rows().size());
        assertEquals(1, st.challans().size());
        assertEquals(Money.parse("1000"), st.totals().deducted());
        assertEquals(Money.parse("100000"), st.totals().amountPaid());
        assertEquals(0L, st.challans().get(0).balance());
        assertEquals(LocalDate.parse("2026-10-31"), st.due());
    }

    @Test
    void allocatingMoreThanTheChallanIsAShortPayment() {
        Book b = Fixtures.reconciledQ2();
        b.addDeduction(VENDOR, "1023", Money.parse("50000"), Money.parse("500"), 0, 0,
                LocalDate.parse("2026-07-20"), LocalDate.parse("2026-07-20"), "C1", "invoice 119");
        Statement st = q2(b);
        assertFalse(st.ready());
        assertTrue(messages(st, Finding.Severity.BLOCKER).stream()
                .anyMatch(m -> m.contains("short payment") && m.contains("500.00 short")), st.findings().toString());
        assertEquals(-Money.parse("500"), st.challans().get(0).balance());
    }

    @Test
    void aRowWithNoChallanBlocksAndAnUnusedChallanBalanceWarns() {
        Book b = Fixtures.book();
        b.addChallan(FormType.Q26, "0510308", "00042", LocalDate.parse("2026-08-07"),
                Money.parse("1000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(VENDOR, "1023", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "", "");
        Statement st = q2(b);
        assertFalse(st.ready());
        assertTrue(messages(st, Finding.Severity.BLOCKER).stream()
                .anyMatch(m -> m.contains("not allocated to any challan")));
        assertTrue(messages(st, Finding.Severity.WARNING).stream()
                .anyMatch(m -> m.contains("1,000.00 of challan") && m.contains("not allocated")));
    }

    @Test
    void aChallanIsReconciledOverEveryStatementThatUsesIt() {
        // The Q2 challan is fully used; a Q3 row put on it as well is a short payment, in both quarters.
        Book b = Fixtures.reconciledQ2();
        String used = b.challans().keySet().iterator().next();
        LocalDate oct = LocalDate.parse("2026-10-05");
        b.addDeduction(Fixtures.VENDOR, "1023", Money.parse("50000"), Money.parse("500"), 0, 0, oct, oct, used, "");
        for (int q : new int[]{2, 3}) {
            Statement st = Statement.compile(b, new Quarter(2026, q), FormType.Q26, Fixtures.TODAY);
            assertFalse(st.ready());
            assertTrue(st.findings().toString().contains("₹500.00 short"), st.findings().toString());
            assertEquals(-Money.parse("500"), st.challans().get(0).balance());
        }
    }

    @Test
    void marchTaxDepositedInAprilDoesNotCountInTheNextQuarter() {
        // March tax with ₹100 of interest, deposited in May; and a first-quarter row owing ₹45 of its own.
        Book b = Fixtures.book();
        LocalDate march = LocalDate.parse("2026-03-10");
        Challan old = b.addChallan(FormType.Q26, "0510308", "1", LocalDate.parse("2026-05-10"),
                Money.parse("1000"), 0, 0, Money.parse("100"), 0, 0, "");
        b.addDeduction(Fixtures.VENDOR, "194C", Money.parse("100000"), Money.parse("1000"), 0, 0, march, march, old.id(), "");
        LocalDate april = LocalDate.parse("2026-04-10");
        Challan late = b.addChallan(FormType.Q26, "0510308", "2", LocalDate.parse("2026-06-20"),
                Money.parse("1000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(Fixtures.VENDOR, "1023", Money.parse("100000"), Money.parse("1000"), 0, 0, april, april, late.id(), "");
        Statement st = Statement.compile(b, new Quarter(2026, 1), FormType.Q26, LocalDate.parse("2026-07-01"));
        assertEquals(1, st.challans().size(), "the March challan belongs to the statement its row is in");
        assertEquals(0L, st.totals().challanInterest());
        assertFalse(st.ready(), "₹45 of interest is not covered by the ₹100 paid for March");
        assertFalse(st.findings().toString().contains("not allocated to any row"));
    }

    @Test
    void aSalaryDeducteeCannotBeFiledInTwentySixQ() {
        Book b = Fixtures.book();
        Challan c = b.addChallan(FormType.Q24, "0510308", "1", LocalDate.parse("2026-08-07"),
                Money.parse("2000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(EMPLOYEE, "1002", Money.parse("60000"), Money.parse("2000"), 0, 0,
                LocalDate.parse("2026-07-31"), LocalDate.parse("2026-07-31"), c.id(), "July salary");
        assertTrue(Statement.compile(b, Q2, FormType.Q24, TODAY).ready());
        // The row is 24Q, so the 26Q statement for the same quarter simply has nothing in it.
        Statement st = q2(b);
        assertEquals(0, st.rows().size());
        assertTrue(messages(st, Finding.Severity.WARNING).stream().anyMatch(m -> m.contains("nothing is recorded")));
    }

    @Test
    void lateDeductionAndLateDepositBothRaiseInterestAndAShortfall() {
        Book b = Fixtures.book();
        Challan c = b.addChallan(FormType.Q26, "0510308", "00042", LocalDate.parse("2026-09-20"),
                Money.parse("1000"), 0, 0, 0, 0, 0, "paid late");
        b.addDeduction(VENDOR, "1023", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-08-05"), c.id(), "");
        Statement st = q2(b);
        // Late deduction: July and August, 1% each = ₹20. Late deposit: August and September, 1.5% each = ₹30.
        assertEquals(Money.parse("50"), st.totals().interestDue());
        assertEquals(Money.parse("20"), st.rows().get(0).lateDeductionInterest());
        assertEquals(Money.parse("30"), st.rows().get(0).lateDepositInterest());
        assertEquals(13L, st.rows().get(0).daysLate());
        assertFalse(st.ready());
        assertTrue(messages(st, Finding.Severity.BLOCKER).stream()
                .anyMatch(m -> m.contains("interest of ₹50.00") && m.contains("only ₹0.00")));

        // Put the interest in the challan and the blocker goes.
        b.updateChallan(c.id(), FormType.Q26, "0510308", "00042", LocalDate.parse("2026-09-20"),
                Money.parse("1000"), 0, 0, Money.parse("50"), 0, 0, "paid late");
        assertTrue(q2(b).ready(), String.valueOf(messages(q2(b), Finding.Severity.BLOCKER)));
    }

    @Test
    void aStatementFiledLateCarriesTheLateFee() {
        Book b = Fixtures.book();
        Challan c = b.addChallan(FormType.Q26, "0510308", "00042", LocalDate.parse("2026-08-07"),
                Money.parse("50000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(VENDOR, "1023", Money.parse("5000000"), Money.parse("50000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), c.id(), "");
        b.setFiledOn(Q2, FormType.Q26, LocalDate.parse("2026-11-10"));
        Statement st = q2(b);
        assertEquals(Money.parse("2000"), st.totals().feeDue(), "10 days at ₹200");
        assertTrue(messages(st, Finding.Severity.WARNING).stream()
                .anyMatch(m -> m.contains("s.427") && m.contains("2,000.00")));
        assertTrue(messages(st, Finding.Severity.WARNING).stream()
                .anyMatch(m -> m.contains("not yet in any challan")));
        // The fee can never exceed the tax deductible in the statement.
        b.setFiledOn(Q2, FormType.Q26, LocalDate.parse("2028-11-10"));
        assertEquals(Money.parse("50000"), q2(b).totals().feeDue());
    }

    @Test
    void anUnfiledStatementShowsTheFeeAccruingAsOfToday() {
        Book b = Fixtures.reconciledQ2();
        Statement st = Statement.compile(b, Q2, FormType.Q26, LocalDate.parse("2026-11-05"));
        assertEquals(Money.parse("1000"), st.totals().feeDue(), "5 days at ₹200, capped at the ₹1,000 deducted");
        assertTrue(messages(st, Finding.Severity.WARNING).stream().anyMatch(m -> m.contains("not filed yet")));
    }

    @Test
    void aBadPanAndAMissingDeductorBlockTheFile() {
        Book b = new Book();
        b.saveDeductee("PANNOTAVBL", "Unknown Vendor", Deductee.Kind.VENDOR, "");
        Challan c = b.addChallan(FormType.Q26, "051030", "", LocalDate.parse("2026-08-07"),
                Money.parse("1000"), 0, 0, 0, 0, 0, "");
        b.addDeduction("PANNOTAVBL", "1023", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), c.id(), "");
        Statement st = q2(b);
        assertFalse(st.ready());
        List<String> blockers = messages(st, Finding.Severity.BLOCKER);
        assertTrue(blockers.stream().anyMatch(m -> m.contains("not the structure of a PAN")));
        assertTrue(blockers.stream().anyMatch(m -> m.contains("deductor's name")));
        assertTrue(blockers.stream().anyMatch(m -> m.contains("not the structure of a TAN")));
        List<String> warnings = messages(st, Finding.Severity.WARNING);
        assertTrue(warnings.stream().anyMatch(m -> m.contains("seven-digit BSR code")));
        assertTrue(warnings.stream().anyMatch(m -> m.contains("no challan serial number")));
    }

    @Test
    void nothingDeductedOnAPaymentIsFlaggedButNotBlocked() {
        Book b = Fixtures.book();
        b.addDeduction(VENDOR, "1023", Money.parse("25000"), 0, 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "", "below the threshold");
        Statement st = q2(b);
        assertTrue(messages(st, Finding.Severity.WARNING).stream()
                .anyMatch(m -> m.contains("nothing was deducted") && m.contains("code 1023")));
        // Nothing to allocate, so no challan blocker either.
        assertTrue(messages(st, Finding.Severity.BLOCKER).stream().noneMatch(m -> m.contains("not allocated")));
    }

    @Test
    void depositingBeforeDeductingIsRefused() {
        Book b = Fixtures.book();
        Challan c = b.addChallan(FormType.Q26, "0510308", "1", LocalDate.parse("2026-07-05"),
                Money.parse("1000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(VENDOR, "1023", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), c.id(), "");
        assertTrue(messages(q2(b), Finding.Severity.BLOCKER).stream()
                .anyMatch(m -> m.contains("before tax was deducted")));
    }

    @Test
    void theFourthQuarterOfTwentyFourQNeedsEachEmployeesSalaryDetail() {
        Book b = Fixtures.book();
        Challan c = b.addChallan(FormType.Q24, "0510308", "1", LocalDate.parse("2027-02-07"),
                Money.parse("2000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(EMPLOYEE, "1002", Money.parse("60000"), Money.parse("2000"), 0, 0,
                LocalDate.parse("2027-01-31"), LocalDate.parse("2027-01-31"), c.id(), "January salary");
        Quarter q4 = new Quarter(2026, 4);
        Statement st = Statement.compile(b, q4, FormType.Q24, LocalDate.parse("2027-04-01"));
        assertTrue(messages(st, Finding.Severity.WARNING).stream()
                .anyMatch(m -> m.contains("no salary detail") && m.contains("Anita Rao")));

        b.setSalary(EMPLOYEE, 2026, Fixtures.salary(Regime.NEW, "720000", "0", "0"));
        assertTrue(Statement.compile(b, q4, FormType.Q24, LocalDate.parse("2027-04-01")).findings().stream()
                .noneMatch(f -> f.message().contains("no salary detail")));
    }

    @Test
    void aRowsQuarterIsTheQuarterTaxWasDeductedIn() {
        Book b = Fixtures.book();
        b.addDeduction(VENDOR, "1023", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-06-28"), LocalDate.parse("2026-07-02"), "", "");
        assertEquals(0, Statement.compile(b, new Quarter(2026, 1), FormType.Q26, TODAY).rows().size());
        assertEquals(1, q2(b).rows().size());
    }
}
