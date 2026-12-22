package openmsme.tds.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import openmsme.tds.domain.Book;
import openmsme.tds.domain.Challan;
import openmsme.tds.domain.Deductee;
import openmsme.tds.domain.Deduction;
import openmsme.tds.domain.Form16;
import openmsme.tds.domain.FormType;
import openmsme.tds.domain.Money;
import openmsme.tds.domain.Pan;
import openmsme.tds.domain.Params;
import openmsme.tds.domain.Quarter;
import openmsme.tds.domain.ReturnLayout;
import openmsme.tds.domain.Statement;

/**
 * The local web interface and its JSON API, on the JDK's built-in HTTP server.
 * Same-origin only: the interface is served from the jar's resources and talks
 * to /api on the same loopback address. No outbound request of any kind.
 */
final class Server {

    private static final int MAX_BODY = 1 << 20;

    private final Store store;
    private final Clock clock;
    private final HttpServer http;

    Server(Store store, Clock clock, InetSocketAddress addr) throws IOException {
        this.store = store;
        this.clock = clock;
        this.http = HttpServer.create(addr, 0);
        http.createContext("/api/", this::api);
        http.createContext("/", this::asset);
    }

    void start() {
        http.start();
    }

    void stop() {
        http.stop(0);
    }

    InetSocketAddress address() {
        return http.getAddress();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    // ---------- static files ----------

    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html; charset=utf-8", "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8", "svg", "image/svg+xml");

    private void asset(HttpExchange ex) throws IOException {
        try (ex) {
            if (!"GET".equals(ex.getRequestMethod()) && !"HEAD".equals(ex.getRequestMethod())) {
                send(ex, 405, "text/plain; charset=utf-8", "method not allowed");
                return;
            }
            String p = ex.getRequestURI().getPath();
            if (p.equals("/")) {
                p = "/index.html";
            }
            // Only plain names under web/ are served; nothing with .. or a backslash.
            if (p.contains("..") || p.contains("\\") || !p.matches("/[A-Za-z0-9_./-]+")) {
                send(ex, 404, "text/plain; charset=utf-8", "not found");
                return;
            }
            String ext = p.substring(p.lastIndexOf('.') + 1);
            String type = TYPES.get(ext);
            try (InputStream in = Server.class.getResourceAsStream("/web" + p)) {
                if (in == null || type == null) {
                    send(ex, 404, "text/plain; charset=utf-8", "not found");
                    return;
                }
                send(ex, 200, type, in.readAllBytes());
            }
        }
    }

    // ---------- API ----------

    private void api(HttpExchange ex) throws IOException {
        try (ex) {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            Map<String, String> q = query(ex.getRequestURI().getRawQuery());
            try {
                if (!"GET".equals(method) && !sameOrigin(ex)) {
                    sendError(ex, 403, "cross-origin request refused");
                    return;
                }
                route(ex, method, path, q);
            } catch (IllegalArgumentException e) {
                sendError(ex, 400, e.getMessage());
            } catch (IllegalStateException e) {
                sendError(ex, 409, e.getMessage());
            }
        }
    }

    private void route(HttpExchange ex, String method, String path, Map<String, String> q) throws IOException {
        switch (method + " " + path) {
            case "GET /api/state" -> sendJson(ex, 200, state());
            case "GET /api/statement" -> sendJson(ex, 200, statementView(q));
            case "GET /api/form16" -> sendJson(ex, 200, store.read(b ->
                    Codec.form16(Form16.compile(b, q.getOrDefault("pan", ""), fy(q), today()))));
            case "GET /api/worksheet.csv" -> {
                String csv = store.read(b -> ReturnLayout.worksheetCsv(statement(b, q)));
                ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"tds-worksheet-"
                        + form(q).name(quarter(q).law()) + "-" + quarter(q).key() + ".csv\"");
                send(ex, 200, "text/csv; charset=utf-8", csv);
            }
            case "GET /api/form16.html" -> {
                String html = store.read(b -> ReturnLayout.form16Html(certificates(b, q)));
                send(ex, 200, "text/html; charset=utf-8", html);
            }
            case "PUT /api/deductor" -> {
                Map<String, Object> body = body(ex);
                store.update(b -> b.setDeductor(Codec.deductor(body)));
                sendJson(ex, 200, state());
            }
            case "PUT /api/params" -> {
                Map<String, Object> body = body(ex);
                Map<String, String> text = new LinkedHashMap<>();
                body.forEach((k, v) -> text.put(k, v == null ? "" : String.valueOf(v)));
                store.update(b -> b.setParams(b.params().edit(text)));
                sendJson(ex, 200, state());
            }
            case "POST /api/deductee" -> {
                Map<String, Object> body = body(ex);
                store.update(b -> b.saveDeductee(Codec.str(body, "pan"), Codec.str(body, "name"),
                        Deductee.Kind.parse(Codec.str(body, "kind")), Codec.str(body, "note")));
                sendJson(ex, 200, state());
            }
            case "DELETE /api/deductee" -> {
                store.update(b -> b.deleteDeductee(q.getOrDefault("pan", "")));
                sendJson(ex, 200, state());
            }
            case "PUT /api/salary" -> {
                Map<String, Object> body = body(ex);
                store.update(b -> b.setSalary(q.getOrDefault("pan", ""), fy(q), Codec.salary(body)));
                sendJson(ex, 200, store.read(b ->
                        Codec.form16(Form16.compile(b, q.getOrDefault("pan", ""), fy(q), today()))));
            }
            case "POST /api/challan" -> {
                Map<String, Object> body = body(ex);
                store.update(b -> addChallan(b, body));
                sendJson(ex, 200, statementView(q));
            }
            case "PUT /api/challan" -> {
                Map<String, Object> body = body(ex);
                store.update(b -> updateChallan(b, id(q), body));
                sendJson(ex, 200, statementView(q));
            }
            case "DELETE /api/challan" -> {
                store.update(b -> b.deleteChallan(id(q)));
                sendJson(ex, 200, statementView(q));
            }
            case "POST /api/deduction" -> {
                Map<String, Object> body = body(ex);
                String id = store.write(b -> addDeduction(b, body).id());
                sendJson(ex, 200, rowView(q, id));
            }
            case "PUT /api/deduction" -> {
                Map<String, Object> body = body(ex);
                store.update(b -> updateDeduction(b, id(q), body));
                sendJson(ex, 200, rowView(q, id(q)));
            }
            case "DELETE /api/deduction" -> {
                store.update(b -> b.deleteDeduction(id(q)));
                sendJson(ex, 200, statementView(q));
            }
            case "PUT /api/allocate" -> {
                store.update(b -> b.allocate(id(q), q.getOrDefault("challan", "")));
                sendJson(ex, 200, statementView(q));
            }
            case "PUT /api/filed" -> {
                Map<String, Object> body = body(ex);
                LocalDate on = Codec.optionalDate(body, "date");
                store.update(b -> b.setFiledOn(quarter(q), form(q), on));
                sendJson(ex, 200, statementView(q));
            }
            default -> sendError(ex, 404, "no such endpoint: " + method + " " + path);
        }
    }

    // ---------- the pieces the routes use ----------

    private static Challan addChallan(Book b, Map<String, Object> m) {
        return b.addChallan(FormType.parse(Codec.str(m, "form")), Codec.str(m, "bsrCode"),
                Codec.str(m, "serial"), Codec.date(m, "depositDate"), Codec.money(m, "tds"),
                Codec.money(m, "surcharge"), Codec.money(m, "cess"), Codec.money(m, "interest"),
                Codec.money(m, "fee"), Codec.money(m, "others"), Codec.str(m, "note"));
    }

    private static Object updateChallan(Book b, String id, Map<String, Object> m) {
        b.updateChallan(id, FormType.parse(Codec.str(m, "form")), Codec.str(m, "bsrCode"),
                Codec.str(m, "serial"), Codec.date(m, "depositDate"), Codec.money(m, "tds"),
                Codec.money(m, "surcharge"), Codec.money(m, "cess"), Codec.money(m, "interest"),
                Codec.money(m, "fee"), Codec.money(m, "others"), Codec.str(m, "note"));
        return null;
    }

    private static Deduction addDeduction(Book b, Map<String, Object> m) {
        return b.addDeduction(Codec.str(m, "pan"), Codec.str(m, "section"), Codec.money(m, "amountPaid"),
                Codec.money(m, "tds"), Codec.money(m, "surcharge"), Codec.money(m, "cess"),
                Codec.date(m, "creditDate"), Codec.date(m, "deductionDate"), Codec.str(m, "challanId"),
                Codec.str(m, "note"));
    }

    private static Object updateDeduction(Book b, String id, Map<String, Object> m) {
        b.updateDeduction(id, Codec.str(m, "pan"), Codec.str(m, "section"), Codec.money(m, "amountPaid"),
                Codec.money(m, "tds"), Codec.money(m, "surcharge"), Codec.money(m, "cess"),
                Codec.date(m, "creditDate"), Codec.date(m, "deductionDate"), Codec.str(m, "challanId"),
                Codec.str(m, "note"));
        return null;
    }

    private Map<String, Object> statementView(Map<String, String> q) {
        return store.read(b -> Codec.statement(statement(b, q)));
    }

    /** The open statement after a row is saved, naming the statement the row went to when that is another one. */
    private Map<String, Object> rowView(Map<String, String> q, String rowId) {
        Map<String, Object> m = statementView(q);
        Deduction d = store.read(b -> b.deduction(rowId));
        if (d.form() != form(q) || !d.quarter().equals(quarter(q))) {
            m.put("rowWentTo", "Form " + d.form().name(d.quarter().law()) + " · " + d.quarter().label());
        }
        return m;
    }

    private Statement statement(Book b, Map<String, String> q) {
        return Statement.compile(b, quarter(q), form(q), today());
    }

    private List<Form16> certificates(Book b, Map<String, String> q) {
        String pan = q.getOrDefault("pan", "").trim();
        int fy = fy(q);
        List<Form16> out = new ArrayList<>();
        if (!pan.isEmpty() && !pan.equalsIgnoreCase("ALL")) {
            out.add(Form16.compile(b, pan, fy, today()));
            return out;
        }
        for (Deductee d : b.deductees().values()) {
            if (d.kind() == Deductee.Kind.EMPLOYEE && d.hasSalary(fy)) {
                out.add(Form16.compile(b, d.pan(), fy, today()));
            }
        }
        return out;
    }

    private Map<String, Object> state() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("today", today().toString());
        m.put("dataFile", store.path().toString());
        m.put("disclaimer", ReturnLayout.DISCLAIMER);
        return store.read(book -> {
            m.put("deductor", Codec.deductor(book.deductor()));
            m.put("tanValid", openmsme.tds.domain.Deductor.validTan(book.deductor().tan()));
            List<Object> params = new ArrayList<>();
            for (Params.Entry e : book.params().describe()) {
                Map<String, Object> pm = new LinkedHashMap<>();
                pm.put("key", e.key());
                pm.put("label", e.label());
                pm.put("value", e.value());
                pm.put("note", e.note());
                params.add(pm);
            }
            m.put("params", params);
            List<Object> outdated = new ArrayList<>();
            for (Params.Outdated o : book.params().outdated()) {
                Map<String, Object> om = new LinkedHashMap<>();
                om.put("key", o.key());
                om.put("label", o.label());
                om.put("saved", o.saved());
                om.put("current", o.current());
                om.put("why", o.why());
                outdated.add(om);
            }
            m.put("outdated", outdated);

            List<Object> people = new ArrayList<>();
            for (Deductee d : book.deductees().values()) {
                Map<String, Object> dm = new LinkedHashMap<>();
                dm.put("pan", d.pan());
                dm.put("name", d.name());
                dm.put("kind", d.kind().name());
                dm.put("form", d.kind().form().code());
                dm.put("formNames", d.kind().form().bothNames());
                dm.put("note", d.note());
                dm.put("panValid", Pan.valid(d.pan()));
                dm.put("panStatus", Pan.status(d.pan()));
                dm.put("salaryYears", new ArrayList<Object>(d.salaries().keySet()));
                long rows = book.deductions().stream().filter(x -> x.pan().equals(d.pan())).count();
                dm.put("rows", rows);
                long deducted = book.deductions().stream().filter(x -> x.pan().equals(d.pan()))
                        .mapToLong(Deduction::deducted).sum();
                dm.put("deducted", Money.plain(deducted));
                people.add(dm);
            }
            m.put("deductees", people);

            List<Object> statements = new ArrayList<>();
            List<Integer> years = new ArrayList<>();
            for (Quarter quarter : book.quartersInUse()) {
                if (!years.contains(quarter.fyStartYear())) {
                    years.add(quarter.fyStartYear());
                }
                for (FormType form : FormType.values()) {
                    boolean any = book.deductions().stream()
                            .anyMatch(d -> d.form() == form && d.quarter().equals(quarter));
                    if (!any) {
                        continue;
                    }
                    Statement st = Statement.compile(book, quarter, form, today());
                    Map<String, Object> sm = new LinkedHashMap<>();
                    sm.put("quarter", quarter.key());
                    sm.put("label", quarter.label());
                    sm.put("form", form.code());
                    sm.put("formName", form.name(quarter.law()));
                    sm.put("rows", st.rows().size());
                    sm.put("deducted", Money.plain(st.totals().deducted()));
                    sm.put("ready", st.ready());
                    sm.put("blockers", st.count(openmsme.tds.domain.Finding.Severity.BLOCKER));
                    sm.put("warnings", st.count(openmsme.tds.domain.Finding.Severity.WARNING));
                    sm.put("due", st.due().toString());
                    sm.put("filedOn", st.filedOn() == null ? "" : st.filedOn().toString());
                    statements.add(sm);
                }
            }
            m.put("statements", statements);
            m.put("financialYears", years);
            m.put("currentQuarter", Quarter.of(today()).key());
            List<Object> challans = new ArrayList<>();
            for (Challan c : book.challans().values()) {
                Map<String, Object> cm = new LinkedHashMap<>();
                cm.put("id", c.id());
                cm.put("form", c.form().code());
                cm.put("reference", c.reference());
                cm.put("deductionPart", Money.plain(c.deductionPart()));
                challans.add(cm);
            }
            m.put("allChallans", challans);
            return m;
        });
    }

    private static String id(Map<String, String> q) {
        String id = q.getOrDefault("id", "").trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("which record? the id is missing");
        }
        return id;
    }

    private static Quarter quarter(Map<String, String> q) {
        return Quarter.parse(q.getOrDefault("q", ""));
    }

    private static FormType form(Map<String, String> q) {
        return FormType.parse(q.getOrDefault("form", ""));
    }

    private static int fy(Map<String, String> q) {
        try {
            return Integer.parseInt(q.getOrDefault("fy", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("fy must be the year the financial or tax year starts in, e.g. 2026");
        }
    }

    // A page on another site could otherwise POST to this loopback port from the owner's browser.
    private static boolean sameOrigin(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        String host = ex.getRequestHeaders().getFirst("Host");
        if (origin == null) {
            return true;
        }
        return host != null && (origin.equals("http://" + host) || origin.equals("https://" + host));
    }

    private static Map<String, Object> body(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BODY) {
                    throw new IllegalArgumentException("request body too large");
                }
            }
            String s = out.toString(StandardCharsets.UTF_8);
            return s.isBlank() ? new HashMap<>() : Json.parseObject(s);
        }
    }

    static Map<String, String> query(String raw) {
        Map<String, String> q = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return q;
        }
        for (String part : raw.split("&")) {
            int eq = part.indexOf('=');
            String k = eq < 0 ? part : part.substring(0, eq);
            String v = eq < 0 ? "" : part.substring(eq + 1);
            q.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return q;
    }

    private static void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        send(ex, status, "application/json; charset=utf-8", Json.write(body));
    }

    private static void sendError(HttpExchange ex, int status, String message) throws IOException {
        sendJson(ex, status, Map.of("error", message == null ? "error" : message));
    }

    private static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        send(ex, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Cache-Control", "no-store");
        h.set("X-Frame-Options", "DENY");
        boolean head = "HEAD".equals(ex.getRequestMethod());
        ex.sendResponseHeaders(status, head ? -1 : body.length);
        if (!head) {
            try (OutputStream out = ex.getResponseBody()) {
                out.write(body);
            }
        }
    }
}
