package openmsme.tds.domain;

import static openmsme.tds.domain.Fixtures.EMPLOYEE;
import static openmsme.tds.domain.Fixtures.VENDOR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 31 March 2026 is the last day of the 1961 Act, 1 April 2026 the first of the 2025 Act. */
class TdsLawTest {

    private static final Quarter LAST_OLD = new Quarter(2025, 4);
    private static final Quarter FIRST_NEW = new Quarter(2026, 1);

    private static Book row(String pan, String section, String credited, String deducted) {
        Book b = Fixtures.book();
        LocalDate on = LocalDate.parse(deducted);
        Challan c = b.addChallan(b.deductee(pan).kind().form(), "0510308", "42",
                Interest.depositDue(on, b.params()), Money.parse("1000"), 0, 0, Money.parse("500"), 0, 0, "");
        b.addDeduction(pan, section, Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse(credited), on, c.id(), "");
        return b;
    }

    private static Statement st(Book b, Quarter q, FormType form) {
        return Statement.compile(b, q, form, LocalDate.of(2026, 4, 15));
    }

    @Test
    void theActChangesOnTheFirstOfApril2026() {
        assertEquals(TdsLaw.ACT_1961, TdsLaw.on(LocalDate.of(2026, 3, 31)));
        assertEquals(TdsLaw.ACT_2025, TdsLaw.on(LocalDate.of(2026, 4, 1)));
        assertEquals("Q4 FY 2025-26 (Jan-Mar 2026)", LAST_OLD.label());
        assertEquals("Q1 tax year 2026-27 (Apr-Jun 2026)", FIRST_NEW.label());
        assertEquals("24Q", FormType.Q24.name(LAST_OLD.law()));
        assertEquals("138", FormType.Q24.name(FIRST_NEW.law()));
        assertEquals("26Q", FormType.Q26.name(LAST_OLD.law()));
        assertEquals("140", FormType.Q26.name(FIRST_NEW.law()));
        assertEquals(FormType.Q26, FormType.parse("140"));
        assertEquals("24Q", FormType.Q24.code(), "the key in saved files does not change");
    }

    @Test
    void theLastDayTakesASectionAndTheFirstDayAPaymentCode() {
        Statement old = st(row(VENDOR, "194C", "2026-03-31", "2026-03-31"), LAST_OLD, FormType.Q26);
        assertTrue(old.ready(), old.findings().toString());
        assertFalse(st(row(VENDOR, "1023", "2026-03-31", "2026-03-31"), LAST_OLD, FormType.Q26).ready());

        Statement now = st(row(VENDOR, "1023", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q26);
        assertTrue(now.ready(), now.findings().toString());
        Statement stale = st(row(VENDOR, "194C", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q26);
        assertFalse(stale.ready());
        assertTrue(stale.findings().toString().contains("1023 (paid to an individual or HUF) or 1024"));
        assertTrue(st(row(EMPLOYEE, "192", "2026-04-30", "2026-04-30"), FIRST_NEW, FormType.Q24)
                .findings().toString().contains("1002"));
    }

    @Test
    void variantsOfAnOldSectionAreCaughtAndAnUnknownCodeIsQueried() {
        for (String s : List.of("194J(b)", "s.194I", "94C", "194IA")) {
            assertFalse(st(row(VENDOR, s, "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q26).ready(), s);
        }
        Statement odd = st(row(VENDOR, "1099", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q26);
        assertTrue(odd.ready());
        assertTrue(odd.findings().toString().contains("not in this tool's list"));
    }

    @Test
    void aMarchPaymentDeductedInAprilStaysUnderTheOldAct() {
        Book b = row(VENDOR, "194C", "2026-03-31", "2026-04-02");
        assertTrue(st(b, FIRST_NEW, FormType.Q26).rows().isEmpty(), "a section row cannot sit on Form 140");
        Statement s = st(b, LAST_OLD, FormType.Q26);
        assertEquals(1, s.rows().size());
        String all = s.findings().toString();
        assertTrue(all.contains("goes on Form 26Q under its old section, not on Form 140"), all);
        assertTrue(all.contains("under s.201(1A)(i)"), "the row's own Act names its interest");
        assertFalse(all.contains("takes a payment code"), all);
        assertEquals(List.of(LAST_OLD), b.quartersInUse());
        // From 1 April both dates are the new Act's, and an ordinary late deduction still goes by its deduction.
        assertEquals(FIRST_NEW, st(row(VENDOR, "1023", "2026-04-01", "2026-04-02"), FIRST_NEW, FormType.Q26)
                .rows().get(0).deduction().quarter());
        assertEquals(new Quarter(2026, 2), row(VENDOR, "1023", "2026-06-30", "2026-07-02").quartersInUse().get(0));
    }

    @Test
    void salaryFollowsItsPaymentSoACreditDateIsQueried() {
        // March salary paid on 7 April: the date of payment is what the row asks for.
        assertTrue(st(row(EMPLOYEE, "1002", "2026-04-07", "2026-04-07"), FIRST_NEW, FormType.Q24).ready());
        String asked = st(row(EMPLOYEE, "192", "2026-03-31", "2026-04-07"), LAST_OLD, FormType.Q24).findings().toString();
        assertTrue(asked.contains("change it to the date it was paid"), asked);
    }

    @Test
    void aCodeOnTheWrongFormAndANewSectionOnAnOldPaymentBlock() {
        assertFalse(st(row(VENDOR, "1002", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q26).ready());
        assertFalse(st(row(EMPLOYEE, "1023", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q24).ready());
        assertTrue(st(row(EMPLOYEE, "1032", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q24).ready());
        for (String s : List.of("393(1)", "393")) {
            assertFalse(st(row(VENDOR, s, "2026-03-31", "2026-03-31"), LAST_OLD, FormType.Q26).ready(), s);
        }
        assertFalse(st(row(EMPLOYEE, "392", "2026-03-31", "2026-03-31"), LAST_OLD, FormType.Q24).ready());
    }

    @Test
    void interestAndFeeAreNamedByTheAct() {
        Book b = row(VENDOR, "1023", "2026-04-10", "2026-05-02");
        String now = Statement.compile(b, FIRST_NEW, FormType.Q26, LocalDate.of(2026, 8, 5)).findings().toString();
        assertTrue(now.contains("s.398") && now.contains("s.427"), now);
        assertFalse(now.contains("201(1A)") || now.contains("234E"), now);
        b = row(VENDOR, "194C", "2026-02-10", "2026-03-02");
        String old = Statement.compile(b, LAST_OLD, FormType.Q26, LocalDate.of(2026, 6, 5)).findings().toString();
        assertTrue(old.contains("s.201(1A)(i)") && old.contains("s.234E"), old);
    }

    @Test
    void theWorksheetNamesItsColumnsByTheAct() {
        String old = ReturnLayout.worksheetCsv(st(row(VENDOR, "194C", "2026-03-31", "2026-03-31"), LAST_OLD, FormType.Q26));
        assertTrue(old.contains("form,quarter,financial_year,") && old.contains("interest_due_201_1a,fee_due_234e"));
        assertTrue(old.contains("section_as_entered") && old.contains(",26Q,Q4,FY 2025-26,"));
        String now = ReturnLayout.worksheetCsv(st(row(VENDOR, "1023", "2026-04-01", "2026-04-01"), FIRST_NEW, FormType.Q26));
        assertTrue(now.contains("form,quarter,tax_year,") && now.contains("interest_due_398,fee_due_427"));
        assertTrue(now.contains("payment_code_as_entered") && now.contains(",140,Q1,tax year 2026-27,"));
        assertFalse(now.contains("26Q") || now.contains("234e") || now.contains("201_1a"));
        for (int i = 0; i < 9; i++) {
            assertEquals(old.lines().toList().get(i).split(",").length, now.lines().toList().get(i).split(",").length);
        }
    }

    @Test
    void everyReferenceAndChoiceExistsUnderBothActs() {
        assertEquals(TdsLaw.ACT_1961.cites().keySet(), TdsLaw.ACT_2025.cites().keySet());
        assertTrue(TdsLaw.ACT_2025.sectionChoices(FormType.Q24).containsKey("1002"));
        assertFalse(TdsLaw.ACT_2025.sectionChoices(FormType.Q26).containsKey("1002"));
        assertTrue(TdsLaw.ACT_1961.sectionChoices(FormType.Q26).containsKey("194C"));
    }
}
