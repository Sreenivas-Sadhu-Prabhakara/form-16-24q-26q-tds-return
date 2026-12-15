package openmsme.tds.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import openmsme.tds.domain.Challan;
import openmsme.tds.domain.Deductee;
import openmsme.tds.domain.Deductor;
import openmsme.tds.domain.FormType;
import openmsme.tds.domain.Money;
import openmsme.tds.domain.Quarter;
import openmsme.tds.domain.Regime;
import openmsme.tds.domain.SalaryDetail;

class StoreTest {

    @TempDir
    Path dir;

    @Test
    void openingAMissingFileCreatesNothing() throws IOException {
        Path f = dir.resolve("data.json");
        Store s = Store.open(f);
        assertEquals(0, (int) s.read(b -> b.deductees().size()));
        assertFalse(Files.exists(f));
    }

    @Test
    void everythingSurvivesASaveAndReload() throws IOException {
        Path f = dir.resolve("data.json");
        Store s = Store.open(f);
        s.update(b -> {
            b.setDeductor(new Deductor("Sunrise Fabricators", "BLRS12345B", "AABCS1234K", "Bengaluru",
                    "R Kumar", "Partner"));
            b.setParams(b.params().edit(java.util.Map.of("feePerDayPaise", "250",
                    "slabsOld", "300000:0, 700000:5, 0:20")));
            b.saveDeductee("ABCPK1234F", "Anita Rao", Deductee.Kind.EMPLOYEE, "payroll 7");
            b.saveDeductee("AABCV5678G", "Vinay Transport", Deductee.Kind.VENDOR, "");
            b.setSalary("ABCPK1234F", 2026, new SalaryDetail(Regime.OLD, Money.parse("900000"),
                    Money.parse("15000"), 0, Money.parse("120000"), "HRA", 0, Money.parse("2400"),
                    0, Money.parse("150000"), Money.parse("150000"), Money.parse("50000"), 0, 0, "80D",
                    0, 0));
            Challan c = b.addChallan(FormType.Q26, "0510308", "00042", LocalDate.parse("2026-08-07"),
                    Money.parse("1000.55"), 0, 0, Money.parse("20"), 0, 0, "counterfoil in the file");
            b.addDeduction("AABCV5678G", "194C", Money.parse("100055"), Money.parse("1000.55"), 0, 0,
                    LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), c.id(), "invoice 118");
            b.setFiledOn(new Quarter(2026, 2), FormType.Q26, LocalDate.parse("2026-10-20"));
        });

        Store again = Store.open(f);
        assertEquals((String) s.read(b -> Json.write(Codec.book(b))),
                (String) again.read(b -> Json.write(Codec.book(b))));
        assertEquals("Anita Rao", (String) again.read(b -> b.deductee("ABCPK1234F").name()));
        assertEquals(Money.parse("250"), (long) again.read(b -> b.params().feePerDayPaise()));
        assertEquals(3, (int) again.read(b -> b.params().slabsOld().size()));
        // Money survives as exact paise, not as a rounded or floating figure.
        assertEquals(Money.parse("1000.55"), (long) again.read(b -> b.challan("C1").tds()));
        assertEquals(Money.parse("1000.55"), (long) again.read(b -> b.deduction("D2").tds()));
        assertEquals(Money.parse("50000"),
                (long) again.read(b -> b.deductee("ABCPK1234F").salary(2026).ded80ccd1b()));
        assertEquals(Regime.OLD,
                (Regime) again.read(b -> b.deductee("ABCPK1234F").salary(2026).regime()));
        assertEquals(LocalDate.parse("2026-10-20"),
                (LocalDate) again.read(b -> b.filedOn(new Quarter(2026, 2), FormType.Q26)));
        assertEquals(3, (int) again.read(b -> b.nextId()));
        assertTrue(Files.readString(f).contains("\"tds\": \"1000.55\""), "readable in a text editor");
    }

    @Test
    void aRefusedChangeLeavesMemoryAndDiskUntouched() throws IOException {
        Path f = dir.resolve("data.json");
        Store s = Store.open(f);
        s.update(b -> b.saveDeductee("ABCPK1234F", "Anita Rao", Deductee.Kind.EMPLOYEE, ""));
        String disk = Files.readString(f);
        assertThrows(IllegalArgumentException.class, () -> s.update(b -> {
            b.saveDeductee("AABCV5678G", "Vinay Transport", Deductee.Kind.VENDOR, "");
            b.addDeduction("AABCV5678G", "194C", Money.parse("1000"), Money.parse("10"), 0, 0,
                    LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), "C99", "");
        }));
        assertEquals(1, (int) s.read(b -> b.deductees().size()));
        assertEquals(disk, Files.readString(f));
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count(), "no temporary file left behind");
        }
    }

    @Test
    void aCorruptFileIsReportedNotOverwritten() throws IOException {
        Path f = dir.resolve("data.json");
        Files.writeString(f, "{ not json");
        IOException e = assertThrows(IOException.class, () -> Store.open(f));
        assertTrue(e.getMessage().contains("could not be read"));
        assertEquals("{ not json", Files.readString(f));
    }
}
