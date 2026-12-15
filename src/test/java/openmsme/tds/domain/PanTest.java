package openmsme.tds.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PanTest {

    @Test
    void fiveLettersFourDigitsOneLetter() {
        assertTrue(Pan.valid("ABCPK1234F"));
        assertFalse(Pan.valid("ABCP1234F"));       // nine characters
        assertFalse(Pan.valid("ABCPK12345"));      // last character must be a letter
        assertFalse(Pan.valid("ABC1K1234F"));      // first five must be letters
        assertFalse(Pan.valid("ABCPKI234F"));      // a letter where a digit belongs
        assertFalse(Pan.valid(null));
        assertFalse(Pan.valid("PANNOTAVBL"));      // ten characters, but not a PAN structure
    }

    @Test
    void normalisingUppercasesAndTrims() {
        assertEquals("ABCPK1234F", Pan.normalise("  abcpk1234f "));
        assertEquals("", Pan.normalise(null));
    }

    @Test
    void theFourthLetterNamesTheHolderStatus() {
        assertEquals("individual", Pan.status("ABCPK1234F"));
        assertEquals("company", Pan.status("AABCK1234F"));
        assertEquals("firm", Pan.status("AABFK1234F"));
        assertEquals("Hindu undivided family", Pan.status("AABHK1234F"));
        assertEquals("", Pan.status("AABXK1234F"));
        assertEquals("", Pan.status("rubbish"));
    }

    @Test
    void tanIsFourLettersFiveDigitsOneLetter() {
        assertTrue(Deductor.validTan("BLRA12345B"));
        assertFalse(Deductor.validTan("BLRA1234B"));
        assertFalse(Deductor.validTan("ABCPK1234F"));
        assertFalse(Deductor.validTan(""));
        assertEquals("BLRA12345B", new Deductor("x", " blra12345b ", "", "", "", "").tan());
    }
}
