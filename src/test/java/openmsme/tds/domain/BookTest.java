package openmsme.tds.domain;

import static openmsme.tds.domain.Fixtures.EMPLOYEE;
import static openmsme.tds.domain.Fixtures.Q2;
import static openmsme.tds.domain.Fixtures.VENDOR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class BookTest {

    @Test
    void aRowTakesItsFormFromTheDeductee() {
        Book b = Fixtures.book();
        Deduction salary = b.addDeduction(EMPLOYEE, "1002", Money.parse("60000"), Money.parse("2000"), 0, 0,
                LocalDate.parse("2026-07-31"), LocalDate.parse("2026-07-31"), "", "");
        Deduction vendor = b.addDeduction(VENDOR, "194c", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "", "");
        assertEquals(FormType.Q24, salary.form());
        assertEquals(FormType.Q26, vendor.form());
        assertEquals("194C", vendor.section(), "the section is upper-cased, never invented");
        assertEquals(Q2, vendor.quarter());
        assertEquals(100L, vendor.effectiveRateBps(), "₹1,000 on ₹1,00,000 is 1%, i.e. 100 basis points");
    }

    @Test
    void aRowCannotPointAtAChallanThatIsNotThere() {
        Book b = Fixtures.book();
        assertThrows(IllegalArgumentException.class, () -> b.addDeduction(VENDOR, "1023", Money.parse("1000"),
                Money.parse("10"), 0, 0, LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"),
                "C99", ""));
        assertThrows(IllegalArgumentException.class, () -> b.addDeduction("ZZZPZ9999Z", "194C",
                Money.parse("1000"), Money.parse("10"), 0, 0, LocalDate.parse("2026-07-10"),
                LocalDate.parse("2026-07-10"), "", ""));
    }

    @Test
    void aChallanWithRowsOnItCannotJustBeDeleted() {
        Book b = Fixtures.reconciledQ2();
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> b.deleteChallan("C1"));
        assertTrue(e.getMessage().contains("allocated to challan C1"));
        b.allocate("D2", "");
        b.deleteChallan("C1");
        assertEquals(0, b.challans().size());
    }

    @Test
    void aDeducteeWithRowsCannotJustBeDeleted() {
        Book b = Fixtures.reconciledQ2();
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> b.deleteDeductee(VENDOR));
        assertTrue(e.getMessage().contains("1 row(s)"));
        b.deleteDeductee(EMPLOYEE);
        assertEquals(1, b.deductees().size());
        assertThrows(IllegalArgumentException.class, () -> b.deleteDeductee(EMPLOYEE));
    }

    @Test
    void savingADeducteeAgainUpdatesTheOneAlreadyFiledUnderThatPan() {
        Book b = Fixtures.book();
        b.saveDeductee(" abcpk1234f ", "Anita Rao Shetty", Deductee.Kind.EMPLOYEE, "promoted");
        assertEquals(2, b.deductees().size());
        assertEquals("Anita Rao Shetty", b.deductee(EMPLOYEE).name());
        assertEquals("promoted", b.deductee(EMPLOYEE).note());
    }

    @Test
    void salaryDetailBelongsToAnEmployeeOnly() {
        Book b = Fixtures.book();
        assertThrows(IllegalStateException.class,
                () -> b.setSalary(VENDOR, 2026, Fixtures.salary(Regime.NEW, "100000", "0", "0")));
        b.setSalary(EMPLOYEE, 2026, Fixtures.salary(Regime.NEW, "720000", "0", "0"));
        assertTrue(b.deductee(EMPLOYEE).hasSalary(2026));
        // Changing them to a vendor while salary detail is on file is refused.
        assertThrows(IllegalStateException.class,
                () -> b.saveDeductee(EMPLOYEE, "Anita Rao", Deductee.Kind.VENDOR, ""));
        b.setSalary(EMPLOYEE, 2026, null);
        assertEquals(0, b.deductee(EMPLOYEE).salaries().size());
        b.saveDeductee(EMPLOYEE, "Anita Rao", Deductee.Kind.VENDOR, "");
        assertEquals(Deductee.Kind.VENDOR, b.deductee(EMPLOYEE).kind());
    }

    @Test
    void aStatementCannotBeFiledBeforeTheQuarterEnds() {
        Book b = Fixtures.reconciledQ2();
        assertThrows(IllegalArgumentException.class,
                () -> b.setFiledOn(Q2, FormType.Q26, LocalDate.parse("2026-09-29")));
        b.setFiledOn(Q2, FormType.Q26, LocalDate.parse("2026-10-20"));
        assertEquals(LocalDate.parse("2026-10-20"), b.filedOn(Q2, FormType.Q26));
        b.setFiledOn(Q2, FormType.Q26, null);
        assertEquals(null, b.filedOn(Q2, FormType.Q26));
    }

    @Test
    void aRowRefusesFiguresThatCannotBeTrue() {
        Book b = Fixtures.book();
        // Tax deducted before the amount was paid.
        assertThrows(IllegalArgumentException.class, () -> b.addDeduction(VENDOR, "1023", Money.parse("1000"),
                Money.parse("10"), 0, 0, LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-09"), "", ""));
        // More tax than the payment.
        assertThrows(IllegalArgumentException.class, () -> b.addDeduction(VENDOR, "1023", Money.parse("100"),
                Money.parse("200"), 0, 0, LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "", ""));
        // No section.
        assertThrows(IllegalArgumentException.class, () -> b.addDeduction(VENDOR, " ", Money.parse("100"),
                Money.parse("10"), 0, 0, LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "", ""));
        assertEquals(0, b.deductions().size());
    }

    @Test
    void quartersInUseComeBackNewestFirst() {
        Book b = Fixtures.book();
        b.addDeduction(VENDOR, "1023", Money.parse("1000"), Money.parse("10"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "", "");
        b.addDeduction(VENDOR, "1023", Money.parse("1000"), Money.parse("10"), 0, 0,
                LocalDate.parse("2027-01-10"), LocalDate.parse("2027-01-10"), "", "");
        assertEquals(java.util.List.of(new Quarter(2026, 4), Q2), b.quartersInUse());
    }

    @Test
    void theParametersAreEditedAsTextAndKeepWhatIsNotSent() {
        Book b = Fixtures.book();
        Params edited = b.params().edit(java.util.Map.of("feePerDayPaise", "250", "cessBps", "5"));
        assertEquals(Money.parse("250"), edited.feePerDayPaise());
        assertEquals(500, edited.cessBps());
        assertEquals(Params.defaults().slabsOld(), edited.slabsOld(), "untouched parameters stay put");
        assertThrows(IllegalArgumentException.class, () -> b.params().edit(java.util.Map.of("cessBps", "x")));
        assertThrows(IllegalArgumentException.class,
                () -> b.params().edit(java.util.Map.of("statementDue", "07-31, 10-31")));
        assertEquals(24, b.params().describe().size());
    }
}
