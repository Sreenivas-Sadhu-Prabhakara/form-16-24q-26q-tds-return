package openmsme.tds.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerTest {

    @TempDir
    Path dir;

    private Server server;
    private String base;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void start() throws IOException {
        Clock clock = Clock.fixed(Instant.parse("2026-10-15T06:00:00Z"), ZoneOffset.UTC);
        server = new Server(Store.open(dir.resolve("data.json")), clock, new InetSocketAddress("127.0.0.1", 0));
        server.start();
        base = "http://127.0.0.1:" + server.address().getPort();
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        HttpRequest.Builder r = HttpRequest.newBuilder(URI.create(base + path));
        r.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        return client.send(r.build(), HttpResponse.BodyHandlers.ofString());
    }

    private Map<String, Object> json(HttpResponse<String> r) {
        assertEquals(200, r.statusCode(), r.body());
        return Json.parseObject(r.body());
    }

    @Test
    void servesTheInterface() throws Exception {
        HttpResponse<String> r = call("GET", "/", null);
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("<title>Form 16 &amp; 24Q/26Q TDS Return Prep"));
        assertEquals(200, call("GET", "/assets/app.js", null).statusCode());
        assertEquals(404, call("GET", "/../pom.xml", null).statusCode());
        assertEquals(404, call("GET", "/nothing.html", null).statusCode());
    }

    @Test
    void reconcilesAQuarterEndToEnd() throws Exception {
        assertEquals(200, call("PUT", "/api/deductor",
                "{\"name\":\"Sunrise Fabricators\",\"tan\":\"BLRS12345B\",\"pan\":\"AABCS1234K\"}").statusCode());
        assertEquals(200, call("POST", "/api/deductee",
                "{\"pan\":\"aabcv5678g\",\"name\":\"Vinay Transport\",\"kind\":\"VENDOR\"}").statusCode());

        Map<String, Object> st = json(call("POST", "/api/challan?q=2026-2&form=26Q",
                "{\"form\":\"26Q\",\"bsrCode\":\"0510308\",\"serial\":\"00042\",\"depositDate\":\"2026-08-07\","
                + "\"tds\":\"1000\"}"));
        assertEquals(1, ((List<?>) st.get("challans")).size());

        st = json(call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"1023\",\"amountPaid\":\"100000\",\"tds\":\"1000\","
                + "\"creditDate\":\"2026-07-10\",\"deductionDate\":\"2026-07-10\",\"challanId\":\"C1\","
                + "\"note\":\"invoice 118\"}"));
        assertEquals(Boolean.TRUE, st.get("ready"), String.valueOf(st.get("findings")));
        assertEquals("1000.00", ((Map<?, ?>) st.get("totals")).get("deducted"));
        assertEquals("2026-10-31", st.get("due"));

        // The worksheet names its own layout and carries every record kind.
        HttpResponse<String> csv = call("GET", "/api/worksheet.csv?q=2026-2&form=26Q", null);
        assertEquals(200, csv.statusCode());
        assertTrue(csv.headers().firstValue("Content-Disposition").orElse("")
                .contains("tds-worksheet-140-2026-2.csv"));
        assertTrue(csv.body().contains("this tool's own layout"));
        assertTrue(csv.body().contains("ROW,D2,140"));

        // One row too many for the challan is a short payment.
        st = json(call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"1023\",\"amountPaid\":\"50000\",\"tds\":\"500\","
                + "\"creditDate\":\"2026-07-20\",\"deductionDate\":\"2026-07-20\",\"challanId\":\"C1\"}"));
        assertEquals(Boolean.FALSE, st.get("ready"));
        assertTrue(r(st).contains("short payment"), r(st));

        // Taking it off the challan swaps one problem for the other.
        st = json(call("PUT", "/api/allocate?id=D3&challan=&q=2026-2&form=26Q", null));
        assertTrue(r(st).contains("not allocated to any challan"));
        assertFalse(r(st).contains("short payment"));

        st = json(call("DELETE", "/api/deduction?id=D3&q=2026-2&form=26Q", null));
        assertEquals(Boolean.TRUE, st.get("ready"), r(st));
        assertFalse(st.containsKey("rowWentTo"));

        // A row whose dates put it in another statement is not on this screen: the answer says where it went.
        st = json(call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"194C\",\"amountPaid\":\"50000\",\"tds\":\"500\","
                + "\"creditDate\":\"2026-03-31\",\"deductionDate\":\"2026-07-20\"}"));
        assertEquals("Form 26Q · Q4 FY 2025-26 (Jan-Mar 2026)", st.get("rowWentTo"));
        json(call("DELETE", "/api/deduction?id=D4&q=2026-2&form=26Q", null));

        Map<String, Object> state = json(call("GET", "/api/state", null));
        assertEquals("2026-10-15", state.get("today"));
        assertEquals(Boolean.TRUE, state.get("tanValid"));
        assertEquals(1, ((List<?>) state.get("statements")).size());
        assertEquals(24, ((List<?>) state.get("params")).size());
    }

    @SuppressWarnings("unchecked")
    private static String r(Map<String, Object> statement) {
        return String.valueOf(statement.get("findings"));
    }

    @Test
    void worksOutAndPrintsTheSalaryCertificate() throws Exception {
        call("PUT", "/api/deductor", "{\"name\":\"Sunrise Fabricators\",\"tan\":\"BLRS12345B\"}");
        call("POST", "/api/deductee", "{\"pan\":\"ABCPK1234F\",\"name\":\"Anita Rao\",\"kind\":\"EMPLOYEE\"}");
        call("POST", "/api/challan?q=2026-2&form=24Q",
                "{\"form\":\"24Q\",\"bsrCode\":\"0510308\",\"serial\":\"1\",\"depositDate\":\"2026-10-07\","
                + "\"tds\":\"7000\"}");
        call("POST", "/api/deduction?q=2026-2&form=24Q",
                "{\"pan\":\"ABCPK1234F\",\"section\":\"1002\",\"amountPaid\":\"225000\",\"tds\":\"7000\","
                + "\"creditDate\":\"2026-09-30\",\"deductionDate\":\"2026-09-30\",\"challanId\":\"C1\"}");

        Map<String, Object> f = json(call("PUT", "/api/salary?pan=ABCPK1234F&fy=2026",
                "{\"regime\":\"OLD\",\"salary17x1\":\"900000\",\"exemptUnderSection10\":\"120000\","
                + "\"professionalTax16xiii\":\"2400\",\"ded80c\":\"150000\"}"));
        assertEquals("577600.00", f.get("totalIncome"));
        assertEquals("29140.80", f.get("netTaxPayable"));
        assertEquals("7000.00", f.get("taxDeducted"));
        assertEquals("22140.80", f.get("shortfall"));
        assertEquals("2027-06-15", f.get("due"));

        f = json(call("GET", "/api/form16?fy=2026&pan=ABCPK1234F", null));
        assertEquals("29140.80", f.get("netTaxPayable"));

        HttpResponse<String> html = call("GET", "/api/form16.html?fy=2026&pan=ALL", null);
        assertEquals(200, html.statusCode());
        assertTrue(html.body().contains("Part C — details of salary paid and tax deducted"));
        assertTrue(html.body().contains("Anita Rao"));
        assertTrue(html.body().contains("not a file format published by NSDL/Protean"));
    }

    @Test
    void everyParameterCanBeChangedAndEverythingRecomputes() throws Exception {
        call("POST", "/api/deductee", "{\"pan\":\"AABCV5678G\",\"name\":\"Vinay\",\"kind\":\"VENDOR\"}");
        call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"1023\",\"amountPaid\":\"100000\",\"tds\":\"1000\","
                + "\"creditDate\":\"2026-07-10\",\"deductionDate\":\"2026-08-20\"}");
        Map<String, Object> st = json(call("GET", "/api/statement?q=2026-2&form=26Q", null));
        assertEquals("20.00", ((Map<?, ?>) st.get("totals")).get("interestDue"), "1% for July and August");

        assertEquals(200, call("PUT", "/api/params", "{\"lateDeductionBpsPerMonth\":\"2\"}").statusCode());
        st = json(call("GET", "/api/statement?q=2026-2&form=26Q", null));
        assertEquals("40.00", ((Map<?, ?>) st.get("totals")).get("interestDue"));

        assertEquals(400, call("PUT", "/api/params", "{\"slabsOld\":\"nonsense\"}").statusCode());
        // The refused edit changed nothing.
        st = json(call("GET", "/api/statement?q=2026-2&form=26Q", null));
        assertEquals("40.00", ((Map<?, ?>) st.get("totals")).get("interestDue"));
    }

    @Test
    void reportsRuleViolationsAsClientErrors() throws Exception {
        call("POST", "/api/deductee", "{\"pan\":\"AABCV5678G\",\"name\":\"Vinay\",\"kind\":\"VENDOR\"}");
        HttpResponse<String> noChallan = call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"1023\",\"amountPaid\":\"1000\",\"tds\":\"10\","
                + "\"creditDate\":\"2026-07-10\",\"deductionDate\":\"2026-07-10\",\"challanId\":\"C9\"}");
        assertEquals(400, noChallan.statusCode());
        assertTrue(noChallan.body().contains("no challan C9"));

        HttpResponse<String> tooMuch = call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"1023\",\"amountPaid\":\"100\",\"tds\":\"200\","
                + "\"creditDate\":\"2026-07-10\",\"deductionDate\":\"2026-07-10\"}");
        assertEquals(400, tooMuch.statusCode());
        assertTrue(tooMuch.body().contains("more than the amount paid"));

        assertEquals(400, call("POST", "/api/challan?q=2026-2&form=26Q",
                "{\"form\":\"26Q\",\"depositDate\":\"2026-08-07\"}").statusCode(), "an empty challan");
        assertEquals(400, call("GET", "/api/statement?q=2026-9&form=26Q", null).statusCode());
        assertEquals(400, call("GET", "/api/statement?q=2026-2&form=27Q", null).statusCode());
        assertEquals(400, call("GET", "/api/form16?fy=notayear&pan=X", null).statusCode());
        assertEquals(400, call("POST", "/api/deductee", "{not json").statusCode());
        assertEquals(404, call("GET", "/api/nothing", null).statusCode());

        call("POST", "/api/challan?q=2026-2&form=26Q",
                "{\"form\":\"26Q\",\"bsrCode\":\"0510308\",\"serial\":\"1\",\"depositDate\":\"2026-08-07\","
                + "\"tds\":\"10\"}");
        call("POST", "/api/deduction?q=2026-2&form=26Q",
                "{\"pan\":\"AABCV5678G\",\"section\":\"1023\",\"amountPaid\":\"1000\",\"tds\":\"10\","
                + "\"creditDate\":\"2026-07-10\",\"deductionDate\":\"2026-07-10\",\"challanId\":\"C1\"}");
        HttpResponse<String> busy = call("DELETE", "/api/challan?id=C1&q=2026-2&form=26Q", null);
        assertEquals(409, busy.statusCode(), busy.body());
        assertTrue(busy.body().contains("allocated to challan C1"));
        HttpResponse<String> owed = call("DELETE", "/api/deductee?pan=AABCV5678G", null);
        assertEquals(409, owed.statusCode());
    }

    @Test
    void refusesCrossOriginWrites() throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create(base + "/api/deductee"))
                .header("Origin", "https://evil.example")
                .POST(HttpRequest.BodyPublishers.ofString("{\"pan\":\"AABCV5678G\",\"name\":\"x\"}")).build();
        assertEquals(403, client.send(r, HttpResponse.BodyHandlers.ofString()).statusCode());
    }
}
