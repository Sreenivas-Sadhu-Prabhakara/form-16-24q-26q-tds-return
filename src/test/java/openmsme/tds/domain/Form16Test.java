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

    /** Salary paid monthly through tax year 2026-27, tax deducted and deposited each month. */
    private static Book withSalary(SalaryDetail detail, String tdsPerQuarter) {
        Book b = Fixtures.book();
        b.setSalary(EMPLOYEE, 2026, detail);
        String[] deducted = {"2026-06-30", "2026-09-30", "2026-12-31", "2027-03-31"};
        String[] deposited = {"2026-07-07", "2026-10-07", "2027-01-07", "2027-04-30"};
        long tds = Money.parse(tdsPerQuarter);
        for (int i = 0; i < 4; i++) {
            String challan = tds == 0 ? "" : b.addChallan(FormType.Q24, "0510308", "0000" + (i + 1),
                    LocalDate.parse(deposited[i]), tds, 0, 0, 0, 0, 0, "").id();
            b.addDeduction(EMPLOYEE, "1002", Money.parse("180000"), tds, 0, 0,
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
        assertEquals(Money.parse("645000"), line(f, "11"), "the ₹2,400 of tax on employment is not deducted");
        assertEquals(Money.parse("12250"), line(f, "12"));
        assertEquals(Money.parse("12250"), line(f, "13"), "s.87A wipes it out below the ceiling");
        assertEquals(0L, line(f, "15"));
        assertEquals(0L, line(f, "18"));
        assertEquals(0L, f.netTaxPayable());
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("2,400.00 of the deductions entered is left out")));
    }

    private static Form16 withLossAndEmploymentTax(Regime regime, int fy) {
        Book b = Fixtures.book();
        b.setSalary(EMPLOYEE, fy, new SalaryDetail(regime, Money.parse("1500000"), 0, 0, 0, "", Money.parse("5000"),
                Money.parse("2400"), 0, Money.parse("200000"), 0, 0, 0, 0, "", 0, 0));
        return Form16.compile(b, EMPLOYEE, fy, LocalDate.of(fy + 1, 5, 1));
    }

    @Test
    void theNewRegimeAllowsNoHouseLossAndNoTaxOnEmployment() {
        for (int fy : new int[]{2024, 2025, 2026}) {
            Form16 f = withLossAndEmploymentTax(Regime.NEW, fy);
            assertEquals(Money.parse("1425000"), f.totalIncome(), "only the ₹75,000 comes off, FY " + fy);
            assertEquals(0L, line(f, "4(c)"));
            assertEquals(0L, line(f, "7(a)"));
            assertTrue(warnings(f).stream().anyMatch(m -> m.contains("2,07,400.00")), warnings(f).toString());
        }
        // 20,000 + 30,000 + 30,000 + 20% of 2,25,000; then 20,000 + 40,000 + 15% of 2,25,000; each with 4% cess.
        assertEquals(Money.parse("130000"), withLossAndEmploymentTax(Regime.NEW, 2024).netTaxPayable());
        assertEquals(Money.parse("97500"), withLossAndEmploymentTax(Regime.NEW, 2025).netTaxPayable());
    }

    @Test
    void theOldRegimeKeepsThemButTheEntertainmentAllowanceEndsWithThe1961Act() {
        assertEquals(Money.parse("1242600"), withLossAndEmploymentTax(Regime.OLD, 2025).totalIncome());
        Form16 now = withLossAndEmploymentTax(Regime.OLD, 2026);
        assertEquals(Money.parse("1247600"), now.totalIncome(), "s.19(1) lists no entertainment allowance");
        assertTrue(warnings(now).stream().anyMatch(m -> m.contains("5,000.00 of the deductions entered")));
    }

    @Test
    void theCertificateSaysWhichSlabsAndWhoseAge() {
        assertTrue(withLossAndEmploymentTax(Regime.NEW, 2024).lines().toString().contains("slabs for FY 2024-25"));
        assertTrue(withLossAndEmploymentTax(Regime.NEW, 2026).lines().toString().contains("slabs for FY 2025-26 onward"));
        assertTrue(withLossAndEmploymentTax(Regime.OLD, 2026).lines().toString().contains("slabs for someone under 60"));
    }

    @Test
    void chapterSixAIsNotAllowedUnderTheConcessionalSlabsByDefault() {
        Book b = withSalary(Fixtures.salary(Regime.NEW, "1500000", "0", "150000"), "0");
        Form16 f = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertEquals(0L, line(f, "9(a)"), "80C is disallowed under the s.115BAC regime");
        assertEquals(0L, line(f, "10"));
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("not allowed under the s.202 regime")));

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
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("25,140.80") && m.contains("s.392")));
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
        assertTrue(warnings(f).stream().anyMatch(m -> m.contains("Part B on TRACES")));
    }

    @Test
    void itRefusesToCertifyWhatItCannotCertify() {
        Book b = Fixtures.book();
        Form16 none = Form16.compile(b, EMPLOYEE, 2026, MAY);
        assertFalse(none.ready());
        assertTrue(none.findings().stream().anyMatch(x -> x.message().contains("no salary detail is recorded")));

        Form16 vendor = Form16.compile(b, VENDOR, 2026, MAY);
        assertTrue(vendor.findings().stream().anyMatch(x -> x.message().contains("Form 131")));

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
                .anyMatch(m -> m.contains("exempt u/s 11 are not available")));
    }

    // ---------- the new-regime figures belong to a year ----------

    private static Form16 newRegime(int fy, String gross) {
        Book b = Fixtures.book();
        b.setSalary(EMPLOYEE, fy, new SalaryDetail(Regime.NEW, Money.parse(gross), 0, 0, 0, "", 0, 0, 0, 0,
                0, 0, 0, 0, "", 0, 0));
        return Form16.compile(b, EMPLOYEE, fy, LocalDate.of(fy + 1, 5, 1));
    }

    @Test
    void theRebateFollowsTheYearOfTheSalary() {
        // ₹12,00,000 salary, ₹75,000 standard deduction: total income ₹11,25,000.
        Form16 last = newRegime(2024, "1200000");
        assertEquals(Money.parse("1125000"), last.totalIncome());
        // FY 2024-25: 5% of 4 lakh + 10% of 3 lakh + 15% of 1.25 lakh, over the ₹7,00,000 ceiling.
        assertEquals(Money.parse("68750"), line(last, "12"));
        assertEquals(0L, line(last, "13"));
        assertEquals(Money.parse("71500"), last.netTaxPayable());

        for (int fy : new int[]{2025, 2026}) {
            Form16 now = newRegime(fy, "1200000");
            assertEquals(Money.parse("52500"), line(now, "12"));
            assertEquals(Money.parse("52500"), line(now, "13"));
            assertEquals(0L, now.netTaxPayable());
        }
    }

    @Test
    void theCeilingItselfGetsTheWholeRebate() {
        assertEquals(0L, newRegime(2025, "1275000").netTaxPayable(), "total income exactly ₹12,00,000");
        assertEquals(0L, newRegime(2024, "775000").netTaxPayable(), "total income exactly ₹7,00,000");
    }

    @Test
    void justAboveTheCeilingTheTaxIsHeldToTheIncomeAboveIt() {
        Form16 f = newRegime(2025, "1285000");
        assertEquals(Money.parse("61500"), line(f, "12"));
        assertEquals(Money.parse("51500"), line(f, "13"));
        assertEquals(Money.parse("10400"), f.netTaxPayable(), "₹10,000 and 4% cess");
        // ₹12,00,010: ₹10 of tax, not ₹60,001.50.
        assertEquals(Money.parse("10.40"), newRegime(2025, "1275010").netTaxPayable());
        // It ends where the slab tax is no more than the excess: 60,000 + 15% of x = x, x = 70,588.24.
        assertTrue(line(newRegime(2025, "1345580"), "13") > 0);
        assertEquals(0L, line(newRegime(2025, "1345590"), "13"));
        // FY 2024-25, ₹7,10,000: 21,000 of slab tax held to 10,000.
        assertEquals(Money.parse("10400"), newRegime(2024, "785000").netTaxPayable());
    }

    @Test
    void theOldRegimeHasNoMarginalRelief() {
        Book b = Fixtures.book();
        b.setSalary(EMPLOYEE, 2025, new SalaryDetail(Regime.OLD, Money.parse("550010"), 0, 0, 0, "", 0, 0, 0, 0,
                0, 0, 0, 0, "", 0, 0));
        Form16 f = Form16.compile(b, EMPLOYEE, 2025, MAY);
        assertEquals(Money.parse("500010"), f.totalIncome());
        assertEquals(Money.parse("12502"), line(f, "12"));
        assertEquals(0L, line(f, "13"));
    }

    @Test
    void yearsBeforeTheShippedFiguresAreNotCertified() {
        assertTrue(newRegime(2023, "900000").findings().stream()
                .anyMatch(x -> x.severity() == Finding.Severity.BLOCKER && x.message().contains("FY 2024-25 onward")));
        assertTrue(newRegime(2024, "900000").findings().stream()
                .noneMatch(x -> x.severity() == Finding.Severity.BLOCKER && x.message().contains("onward")));
    }

    @Test
    void theCertificateTakesItsNameFromTheYear() {
        String old = ReturnLayout.form16Html(List.of(newRegime(2025, "1500000")));
        assertTrue(old.contains("<title>Form 16 Part B"));
        assertTrue(old.contains("s.203 of the Income-tax Act, 1961 read with rule 31"));
        assertTrue(old.contains("FY 2025-26, assessment year 2026-27"));
        assertTrue(old.contains("rebate u/s 87A"));
        assertFalse(old.contains("Form 130"));
        String now = ReturnLayout.form16Html(List.of(newRegime(2026, "1500000")));
        assertTrue(now.contains("<title>Form 130 Part C"));
        assertTrue(now.contains("s.395 of the Income-tax Act, 2025 read with rule 215"));
        assertTrue(now.contains("tax year 2026-27"));
        assertTrue(now.contains("rebate u/s 156"));
        for (String gone : List.of("Form 16", "assessment year", "87A", "115BAC", "s.192", "VI-A", "80C", "1961")) {
            assertFalse(now.contains(gone), gone);
        }
    }
}
