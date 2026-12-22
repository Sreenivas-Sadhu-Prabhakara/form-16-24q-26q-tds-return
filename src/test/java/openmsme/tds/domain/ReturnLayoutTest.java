package openmsme.tds.domain;

import static openmsme.tds.domain.Fixtures.EMPLOYEE;
import static openmsme.tds.domain.Fixtures.Q2;
import static openmsme.tds.domain.Fixtures.TODAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class ReturnLayoutTest {

    @Test
    void theWorksheetSaysWhoseLayoutItIs() {
        String csv = ReturnLayout.worksheetCsv(
                Statement.compile(Fixtures.reconciledQ2(), Q2, FormType.Q26, TODAY));
        assertTrue(csv.contains("this tool's own layout"));
        assertFalse(csv.toLowerCase().contains("fvu format"));
        assertTrue(ReturnLayout.DISCLAIMER.contains("not a file format published by NSDL/Protean"));
    }

    @Test
    void everyRecordKindIsTaggedInTheFirstColumn() {
        Book b = Fixtures.reconciledQ2();
        b.addDeduction(Fixtures.VENDOR, "1023", Money.parse("50000"), Money.parse("500"), 0, 0,
                LocalDate.parse("2026-07-20"), LocalDate.parse("2026-07-20"), "C1", "invoice 119");
        String csv = ReturnLayout.worksheetCsv(Statement.compile(b, Q2, FormType.Q26, TODAY));
        List<String> lines = csv.lines().toList();
        assertEquals(1, lines.stream().filter(l -> l.startsWith("STATEMENT,")).count());
        assertEquals(1, lines.stream().filter(l -> l.startsWith("CHALLAN,")).count());
        assertEquals(2, lines.stream().filter(l -> l.startsWith("ROW,")).count());
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("FINDING,blocker,C1,")), csv);
        assertTrue(csv.contains("\r\n"), "CRLF, so a spreadsheet on any platform reads it");
        // Money is written as exact decimals, never rounded away.
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("ROW,") && l.contains(",1000.00,")), csv);
    }

    @Test
    void aFormulaInANoteCannotRunInASpreadsheet() {
        Book b = Fixtures.book();
        b.addDeduction(Fixtures.VENDOR, "1023", Money.parse("1000"), Money.parse("10"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "",
                "=HYPERLINK(\"http://x\",\"click\")");
        String csv = ReturnLayout.worksheetCsv(Statement.compile(b, Q2, FormType.Q26, TODAY));
        assertTrue(csv.contains("\"'=HYPERLINK"), csv);
    }

    @Test
    void thePrintableCertificateEscapesEveryUserValue() {
        Book b = Fixtures.book();
        b.saveDeductee(EMPLOYEE, "<script>alert(1)</script>", Deductee.Kind.EMPLOYEE, "");
        b.setSalary(EMPLOYEE, 2026, Fixtures.salary(Regime.NEW, "720000", "0", "0"));
        String html = ReturnLayout.form16Html(List.of(Form16.compile(b, EMPLOYEE, 2026, TODAY)));
        assertFalse(html.contains("<script>alert"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("Part C — details of salary paid and tax deducted"));
        assertTrue(html.contains("s.395 of the Income-tax Act, 2025"));
        assertTrue(html.contains("Annexure to the certificate"));
        assertTrue(html.contains(ReturnLayout.esc(ReturnLayout.DISCLAIMER)));
    }

    @Test
    void manyEmployeesPrintAsOneJobWithAPageBreakBetween() {
        Book b = Fixtures.book();
        b.saveDeductee("AAAPA1111A", "Second Employee", Deductee.Kind.EMPLOYEE, "");
        b.setSalary(EMPLOYEE, 2026, Fixtures.salary(Regime.NEW, "720000", "0", "0"));
        b.setSalary("AAAPA1111A", 2026, Fixtures.salary(Regime.OLD, "500000", "0", "0"));
        String html = ReturnLayout.form16Html(List.of(Form16.compile(b, EMPLOYEE, 2026, TODAY),
                Form16.compile(b, "AAAPA1111A", 2026, TODAY)));
        assertEquals(2, html.split("<section class=\"page").length - 1);
        assertEquals(1, html.split("class=\"page brk\"").length - 1, "a break between, not after the last");
        assertTrue(html.contains("Second Employee"));
        assertEquals(1, html.split("<!DOCTYPE html>").length - 1);
    }

    @Test
    void anEmptyRunSaysSoRatherThanPrintingABlankCertificate() {
        assertTrue(ReturnLayout.form16Html(List.of()).contains("No employee has salary detail recorded"));
    }
}
