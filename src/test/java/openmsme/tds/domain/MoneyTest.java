package openmsme.tds.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void rupeesBecomeExactPaise() {
        assertEquals(123456L, Money.parse("1234.56"));
        assertEquals(123456L, Money.parse("1,234.56"));
        assertEquals(123456L, Money.parse(" ₹1,234.56 "));
        assertEquals(100000L, Money.parse("1000"));
        assertEquals(0L, Money.parse(""));
        assertEquals(0L, Money.parse(null));
        // 0.1 + 0.2 is the classic float trap; paise make it exact.
        assertEquals(30L, Money.parse("0.10") + Money.parse("0.20"));
    }

    @Test
    void finerThanAPaisaOrNegativeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Money.parse("1.005"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("-5"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("ten"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("99999999999999999"));
    }

    @Test
    void formatsPlainlyAndWithIndianGrouping() {
        assertEquals("1234.56", Money.plain(123456L));
        assertEquals("0.00", Money.plain(0L));
        assertEquals("1,234.56", Money.rupees(123456L));
        assertEquals("1,00,000.00", Money.rupees(Money.parse("100000")));
        assertEquals("12,34,56,789.00", Money.rupees(Money.parse("123456789")));
        assertEquals("999.00", Money.rupees(Money.parse("999")));
        assertEquals("-500.00", Money.rupees(-Money.parse("500")));
    }

    @Test
    void sharesRoundHalfUpToThePaisa() {
        assertEquals(Money.parse("100"), Money.bps(Money.parse("10000"), 100));       // 1% of 10,000
        assertEquals(Money.parse("1.5"), Money.bps(Money.parse("100"), 150));          // 1.5% of 100
        assertEquals(1L, Money.bps(Money.parse("0.50"), 100));                         // half a paisa rounds up
        assertEquals(0L, Money.bps(Money.parse("0.49"), 100));                         // less than half rounds down
        assertEquals(0L, Money.bps(0L, 150));
    }

    @Test
    void totalIncomeRoundsToTheNearestStep() {
        assertEquals(Money.parse("523460"), Money.roundToRupees(Money.parse("523456.78"), 10));
        assertEquals(Money.parse("523460"), Money.roundToRupees(Money.parse("523455"), 10), "five goes up");
        // Paise are dropped before the last digit is looked at.
        assertEquals(Money.parse("523450"), Money.roundToRupees(Money.parse("523454.99"), 10));
        assertEquals(Money.parse("523460"), Money.roundToRupees(Money.parse("523460"), 10));
        assertEquals(Money.parse("10"), Money.roundToRupees(Money.parse("9"), 10));
        assertEquals(Money.parse("9"), Money.roundToRupees(Money.parse("9.99"), 1));
    }
}
