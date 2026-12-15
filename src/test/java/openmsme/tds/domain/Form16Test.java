package openmsme.tds.domain;

import static openmsme.tds.domain.Fixtures.EMPLOYEE;
import static openmsme.tds.domain.Fixtures.VENDOR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class Form16Test {

    private static final LocalDate MAY = LocalDate.of(2027, 5, 20);

    private static long line(Form16 f, String number) {
        return f.lines().stream().filter(l -> l.number().equals(number)).findFirst().orElseThrow().amount();
    }

    private static List<String> warnings(Form16 f) {
        return f.findings().stream().filter(x -> x.severity() == Finding.Severity.WARNING)
                .map(Finding::message).toList();
    }

    /** Salary paid monthly through FY 2026-27, tax deducted and deposited each month. */
    private static Book withSalary(SalaryDetail detail, String tdsPerQuarter) {
        Book b = Fixtures.book();
        b.setSalary(EMPLOYEE, 2026, detail);
        String[] deducted = {"2026-06-30", "2026-09-30", "2026-12-31", "2027-03-31"};
        String[] deposited = {"2026-07-07", "2026-10-07", "2027-01-07", "2027-04-30"};
        long tds = Money.parse(tdsPerQuarter);
        for (int i = 0; i < 4; i++) {
            String challan = tds == 0 ? "" : b.addChallan(FormType.Q24, "0510308", "0000" + (i + 1),
                    LocalDate.parse(deposited[i]), tds, 0, 0, 0, 0, 0, "").id();
            b.addDeduction(EMPLOYEE, "192", Money.parse("180000"), tds, 0, 0,
                    LocalDate.parse(deducted[i]), LocalDate.parse(deducted[i]), challan, "quarter " + (i + 1));
        }
        return b;
    }

    private static String firstRow(Book b) {
        return b.deductions().stream().min(java.util.Comparator.comparing(Deduction::deductionDate))
                .orElseThrow().id();
    }

    @Test
    void theOldRegimeComputationRunsRightThrough() {
        // ₹9,00,000 salary, ₹1,20,000 exempt HRA, ₹2,400 professional tax, ₹1,50,000 under 80C.
        Book b = withSalary(Fixtures.salary(Regime.OLD, "900000", "120000", "150000"), "7285.20");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);

        assertEquals(Money.parse("900000"), line(f, "1(d)"));
        assertEquals(Money.parse("120000"), line(f, "2"));
        assertEquals(Money.parse("780000"), line(f, "3"));
        assertEquals(Money.parse("50000"), line(f, "4(a)"), "s.16(ia) standard deduction");
        assertEquals(Money.parse("2400"), line(f, "4(c)"));
        assertEquals(Money.parse("52400"), line(f, "5"));
        assertEquals(Money.parse("727600"), line(f, "6"));
        assertEquals(Money.parse("727600"), line(f, "8"));
        assertEquals(Money.parse("150000"), line(f, "9(a)"));
        assertEquals(Money.parse("577600"), line(f, "11"));
        // 0 on the first 2.5 lakh, 5% on the next 2.5 lakh, 20% on ₹77,600.
        assertEquals(Money.parse("28020"), line(f, "12"));
        assertEquals(0L, line(f, "13"), "above the s.87A ceiling");
        assertEquals(Money.parse("1120.80"), line(f, "15"), "4% cess");
        assertEquals(Money.parse("29140.80"), line(f, "18"));
        assertEquals(Money.parse("29140.80"), line(f, "19"), "four quarters of ₹7,285.20");
        assertEquals(0L, f.shortfall());
        assertEquals(Money.parse("577600"), f.totalIncome());
        assertTrue(f.ready(), String.valueOf(f.findings()));
    }

    @Test
    void theRebateWipesOutTheTaxUnderTheConcessionalSlabs() {
        Book b = withSalary(Fixtures.salary(Regime.NEW, "720000", "0", "0"), "0");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertEquals(Money.parse("75000"), line(f, "4(a)"), "the s.115BAC standard deduction");
        assertEquals(Money.parse("642600"), line(f, "11"));
        assertEquals(Money.parse("12130"), line(f, "12"));
        assertEquals(Money.parse("12130"), line(f, "13"), "s.87A wipes it out below the ceiling");
        assertEquals(0L, line(f, "15"));
        assertEquals(0L, line(f, "18"));
        assertEquals(0L, f.netTaxPayable());
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("s.16(iii) tax on employment")));
    }

    @Test
    void chapterSixAIsNotAllowedUnderTheConcessionalSlabsByDefault() {
        Book b = withSalary(Fixtures.salary(Regime.NEW, "1500000", "0", "150000"), "0");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertEquals(0L, line(f, "9(a)"), "80C is disallowed under the s.115BAC regime");
        assertEquals(0L, line(f, "10"));
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("not allowed under the s.115BAC regime")));

        // The parameter is editable, because the rule is not for this tool to insist on.
        b.setParams(b.params().edit(java.util.Map.of("newRegimeAllowsChapterVia", "true")));
        assertEquals(Money.parse("150000"), line(Form16.compile(b, EMPLOYEE, 2026, MAY), "9(a)"));
    }

    @Test
    void theCapsOnEightyCAndTheHousePropertyLossAreApplied() {
        SalaryDetail over = new SalaryDetail(Regime.OLD, Money.parse("1500000"), 0, 0, 0, "",
                0, 0, 0, Money.parse("350000"), Money.parse("250000"), Money.parse("90000"), 0, 0, "", 0, 0);
        Book b = withSalary(over, "0");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertEquals(Money.parse("200000"), line(f, "7(a)"), "s.71(3A) caps the set-off at ₹2,00,000");
        assertEquals(Money.parse("150000"), line(f, "9(a)"), "s.80CCE caps 80C at ₹1,50,000");
        assertEquals(Money.parse("50000"), line(f, "9(b)"), "s.80CCD(1B) caps the extra NPS at ₹50,000");
        assertEquals(Money.parse("1250000"), line(f, "8"));
        assertEquals(Money.parse("1050000"), line(f, "11"));
    }

    @Test
    void aShortfallIsNamedSoItCanStillBeDeducted() {
        Book b = withSalary(Fixtures.salary(Regime.OLD, "900000", "120000", "150000"), "1000");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertEquals(Money.parse("4000"), f.taxDeducted());
        assertEquals(Money.parse("25140.80"), f.shortfall());
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("25,140.80") && m.contains("s.192")));
        assertEquals(4, f.quarters().size());
        assertTrue(f.quarters().stream().allMatch(Form16.QuarterLine::reconciled));
        assertEquals(Money.parse("1000"), f.quarters().get(0).deducted());
    }

    @Test
    void anUnreconciledQuarterIsCalledOutBecauseTracesWillNotShowIt() {
        Book b = withSalary(Fixtures.salary(Regime.NEW, "720000", "0", "0"), "500");
        b.allocate(firstRow(b), "");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertFalse(f.quarters().get(0).reconciled());
        assertEquals(0L, f.quarters().get(0).depositedUnderChallans());
        assertEquals(Money.parse("500"), f.quarters().get(0).deducted());
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("Part A on TRACES")));
    }

    @Test
    void itRefusesToCertifyWhatItCannotCertify() {
        Book b = Fixtures.book();
        Form16 none = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertFalse(none.ready());
        assertTrue(none.findings().stream().anyMatch(x -> x.message().contains("no salary detail is recorded")));

        Form16 vendor = Form16.compile(b, VENDOR, 2026, MAY);
        assertTrue(vendor.findings().stream().anyMatch(x -> x.message().contains("Form 16A")));

        assertThrows(IllegalArgumentException.class, () -> Form16.compile(b, "ZZZPZ9999Z", 2026, MAY));
    }

    @Test
    void aLateCertificateIsFlaggedAgainstItsOwnDueDate() {
        Book b = withSalary(Fixtures.salary(Regime.NEW, "720000", "0", "0"), "0");
        assertEquals(LocalDate.of(2027, 6, 15), Form16.compile(b, EMPLOYEE, 2026, MAY).due());
        assertTrue(Form16.compile(b, EMPLOYEE, 2026, MAY).findings().stream()
                .noneMatch(x -> x.message().contains("was due on")));
        assertTrue(Form16.compile(b, EMPLOYEE, 2026, LocalDate.of(2027, 7, 1)).findings().stream()
                .anyMatch(x -> x.message().contains("was due on 2027-06-15")));
    }

    @Test
    void exemptionsUnderTheConcessionalRegimeAreQueried() {
        Book b = withSalary(Fixtures.salary(Regime.NEW, "900000", "120000", "0"), "0");
        assertTrue(warnings(Form16.compile(b, EMPLOYEE, 2026, MAY)).stream()
                .anyMatch(m -> m.contains("exempt u/s 10 are not available")));
    }
}
