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
import openmsme.tds.domain.Form16;
import openmsme.tds.domain.FormType;
import openmsme.tds.domain.Money;
import openmsme.tds.domain.Params;
import openmsme.tds.domain.Quarter;
import openmsme.tds.domain.Regime;
import openmsme.tds.domain.SalaryDetail;
import openmsme.tds.domain.Statement;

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
            b.addDeduction("AABCV5678G", "1023", Money.parse("100055"), Money.parse("1000.55"), 0, 0,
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
            b.addDeduction("AABCV5678G", "1023", Money.parse("1000"), Money.parse("10"), 0, 0,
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

    @Test
    void anEmptyFileIsRefusedNotOpenedAsANewRegister() throws IOException {
        Path f = Files.createFile(dir.resolve("data.json"));
        assertTrue(assertThrows(IOException.class, () -> Store.open(f)).getMessage().contains("is empty"));
    }

    /** saved-by-v1.json was written by the published version, with its wrong rebate defaults in it. */
    @Test
    void aFileFromTheEarlierVersionKeepsItsFiguresUntilTheUserTakesTheCurrentOnes() throws IOException {
        Path f = dir.resolve("data.json");
        try (var in = StoreTest.class.getResourceAsStream("/saved-by-v1.json")) {
            Files.write(f, in.readAllBytes());
        }
        LocalDate today = LocalDate.parse("2026-12-22");
        Store s = Store.open(f);
        // What the published version showed for this file: ₹54,600 in every year.
        for (int fy : new int[]{2024, 2025, 2026}) {
            Form16 was = s.read(b -> Form16.compile(b, "ABCPK1234F", fy, today));
            assertEquals(Money.parse("54600"), was.netTaxPayable(), "nothing saved changes by itself");
            assertFalse(was.ready(), "but it cannot be issued on another year's figures");
        }
        assertEquals(java.util.List.of("rebateIncomeCapNew", "rebateMaxNew", "slabsNew2024"),
                s.<java.util.List<String>>read(b -> b.params().outdated().stream()
                        .map(Params.Outdated::key).toList()));
        assertEquals(Money.parse("1000"), (long) s.read(b -> Statement.compile(b, new Quarter(2026, 2),
                FormType.Q26, today).totals().deducted()));
        assertEquals(LocalDate.parse("2026-05-20"),
                (LocalDate) s.read(b -> b.filedOn(new Quarter(2025, 4), FormType.Q26)));

        java.util.Map<String, String> take = new java.util.HashMap<>();
        s.<java.util.List<Params.Outdated>>read(b -> b.params().outdated()).forEach(o -> take.put(o.key(), o.current()));
        s.update(b -> b.setParams(b.params().edit(take)));
        Store again = Store.open(f);
        assertEquals(Params.defaults(), again.<Params>read(b -> b.params()));
        assertEquals(Money.parse("71500"), again.<Form16>read(b -> Form16.compile(b, "ABCPK1234F", 2024, today)).netTaxPayable());
        assertEquals(0L, again.<Form16>read(b -> Form16.compile(b, "ABCPK1234F", 2025, today)).netTaxPayable());
        assertEquals(0L, again.<Form16>read(b -> Form16.compile(b, "ABCPK1234F", 2026, today)).netTaxPayable());
    }

    @Test
    void aFigureTheUserAlreadyCorrectedIsNotReportedForItsOwnYear() {
        Params fixed = Codec.params(java.util.Map.of("rebateIncomeCapNew", "1200000", "rebateMaxNew", "60000",
                "slabsNew", "400000:0, 800000:5, 1200000:10, 1600000:15, 2000000:20, 2400000:25, 0:30"));
        assertTrue(fixed.outdatedFor(2025).isEmpty());
        assertEquals(3, fixed.outdatedFor(2024).size(), "carried to FY 2024-25, where they never applied");
        assertTrue(Params.defaults().outdated().isEmpty());
    }
}
