package openmsme.tds.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class SlabTest {

    private static final List<Slab> TABLE = Slab.parseTable("250000:0, 500000:5, 1000000:20, 0:30");

    @Test
    void aTableIsOneEditableField() {
        assertEquals(4, TABLE.size());
        assertEquals(Money.parse("250000"), TABLE.get(0).upToPaise());
        assertEquals(0, TABLE.get(0).rateBps());
        assertEquals(3000, TABLE.get(3).rateBps());
        assertEquals(0L, TABLE.get(3).upToPaise(), "the top slab is open-ended");
        assertEquals("250000:0, 500000:5, 1000000:20, 0:30", Slab.formatTable(TABLE));
        assertEquals(TABLE, Slab.parseTable(Slab.formatTable(TABLE)));
        assertEquals(TABLE, Slab.parseTable("250000:0\n500000:5%\n1000000:20\n0:30"));
    }

    @Test
    void aBrokenTableIsRefusedRatherThanGuessedAt() {
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable(""));
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable("250000"));
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable("250000:0, 100000:5, 0:30"));
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable("0:10, 500000:20"));
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable("250000:0, 500000:5"));
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable("250000:0, 0:130"));
        assertThrows(IllegalArgumentException.class, () -> Slab.parseTable("250000:0, 0:x"));
    }

    @Test
    void taxIsChargedSlabBySlab() {
        assertEquals(0L, Slab.taxOn(0L, TABLE));
        assertEquals(0L, Slab.taxOn(Money.parse("250000"), TABLE));
        // ₹4,00,000: nothing on the first 2.5 lakh, 5% on the next 1.5 lakh.
        assertEquals(Money.parse("7500"), Slab.taxOn(Money.parse("400000"), TABLE));
        // ₹10,00,000: 12,500 + 20% of 5 lakh.
        assertEquals(Money.parse("112500"), Slab.taxOn(Money.parse("1000000"), TABLE));
        // ₹12,00,000: 1,12,500 + 30% of 2 lakh.
        assertEquals(Money.parse("172500"), Slab.taxOn(Money.parse("1200000"), TABLE));
    }

    @Test
    void aFlatTableIsJustARate() {
        List<Slab> flat = Slab.parseTable("0:10");
        assertEquals(Money.parse("1000"), Slab.taxOn(Money.parse("10000"), flat));
        assertTrue(Slab.taxOn(1L, flat) >= 0);
    }
}
