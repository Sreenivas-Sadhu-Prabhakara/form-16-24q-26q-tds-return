package openmsme.tds.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class QuarterTest {

    @Test
    void theFinancialYearStartsInApril() {
        assertEquals(new Quarter(2026, 1), Quarter.of(LocalDate.of(2026, 4, 1)));
        assertEquals(new Quarter(2026, 1), Quarter.of(LocalDate.of(2026, 6, 30)));
        assertEquals(new Quarter(2026, 2), Quarter.of(LocalDate.of(2026, 7, 1)));
        assertEquals(new Quarter(2026, 3), Quarter.of(LocalDate.of(2026, 12, 31)));
        assertEquals(new Quarter(2026, 4), Quarter.of(LocalDate.of(2027, 1, 1)));
        assertEquals(new Quarter(2026, 4), Quarter.of(LocalDate.of(2027, 3, 31)));
        assertEquals(new Quarter(2027, 1), Quarter.of(LocalDate.of(2027, 4, 1)));
    }

    @Test
    void boundariesAndLabels() {
        Quarter q4 = new Quarter(2026, 4);
        assertEquals(LocalDate.of(2027, 1, 1), q4.firstDay());
        assertEquals(LocalDate.of(2027, 3, 31), q4.lastDay());
        assertEquals("tax year 2026-27", q4.financialYear());
        assertEquals("Q4 tax year 2026-27 (Jan-Mar 2027)", q4.label());
        assertEquals(LocalDate.of(2027, 3, 31), q4.fyLastDay());
        assertTrue(q4.contains(LocalDate.of(2027, 2, 14)));
        assertFalse(q4.contains(LocalDate.of(2026, 12, 31)));
        // February in a leap financial year still ends on the last day of March.
        assertEquals(LocalDate.of(2026, 6, 30), new Quarter(2026, 1).lastDay());
    }

    @Test
    void parsesAndRefusesNonsense() {
        assertEquals(new Quarter(2026, 3), Quarter.parse("2026-3"));
        assertEquals("2026-3", Quarter.parse("2026-3").key());
        assertThrows(IllegalArgumentException.class, () -> Quarter.parse("2026"));
        assertThrows(IllegalArgumentException.class, () -> Quarter.parse("2026-5"));
        assertThrows(IllegalArgumentException.class, () -> new Quarter(2026, 0));
    }

    @Test
    void theStatementDueDateFollowsTheQuarterEvenAcrossTheYear() {
        Params p = Params.defaults();
        assertEquals(LocalDate.of(2026, 7, 31), new Quarter(2026, 1).statementDue(p));
        assertEquals(LocalDate.of(2026, 10, 31), new Quarter(2026, 2).statementDue(p));
        // Q3 ends in December and is due the following January.
        assertEquals(LocalDate.of(2027, 1, 31), new Quarter(2026, 3).statementDue(p));
        assertEquals(LocalDate.of(2027, 5, 31), new Quarter(2026, 4).statementDue(p));
    }
}
