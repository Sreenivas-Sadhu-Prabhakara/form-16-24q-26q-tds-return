package openmsme.tds.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import openmsme.tds.domain.Book;
import openmsme.tds.domain.Challan;
import openmsme.tds.domain.Deductee;
import openmsme.tds.domain.Deduction;
import openmsme.tds.domain.Deductor;
import openmsme.tds.domain.Finding;
import openmsme.tds.domain.Form16;
import openmsme.tds.domain.FormType;
import openmsme.tds.domain.Money;
import openmsme.tds.domain.Pan;
import openmsme.tds.domain.Params;
import openmsme.tds.domain.Quarter;
import openmsme.tds.domain.Regime;
import openmsme.tds.domain.SalaryDetail;
import openmsme.tds.domain.Statement;
import openmsme.tds.domain.TdsLaw;

/**
 * Converts the register to and from the plain maps and lists {@link Json} reads
 * and writes, and builds the views the interface is drawn from.
 *
 * <p>Money crosses this boundary as a plain decimal string of rupees
 * ("1234.56") and is held as integer paise on both sides of it. No amount is
 * ever a floating-point number.
 */
final class Codec {

    static final int FORMAT = 1;

    private Codec() {
    }

    // ---------- the data file ----------

    static Map<String, Object> book(Book book) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("nextId", book.nextId());
        m.put("deductor", deductor(book.deductor()));
        m.put("params", params(book.params()));
        List<Object> people = new ArrayList<>();
        for (Deductee d : book.deductees().values()) {
            people.add(deductee(d));
        }
        m.put("deductees", people);
        List<Object> paid = new ArrayList<>();
        for (Challan c : book.challans().values()) {
            paid.add(challan(c));
        }
        m.put("challans", paid);
        List<Object> rows = new ArrayList<>();
        for (Deduction d : book.deductions()) {
            rows.add(deduction(d));
        }
        m.put("deductions", rows);
        Map<String, Object> filings = new LinkedHashMap<>();
        book.filings().forEach((k, v) -> filings.put(k, v.toString()));
        m.put("filings", filings);
        return m;
    }

    static Book book(Map<String, Object> m) {
        Book book = new Book();
        List<Deductee> people = new ArrayList<>();
        for (Object o : list(m, "deductees")) {
            people.add(deductee(asMap(o)));
        }
        List<Challan> paid = new ArrayList<>();
        for (Object o : list(m, "challans")) {
            paid.add(challan(asMap(o)));
        }
        List<Deduction> rows = new ArrayList<>();
        for (Object o : list(m, "deductions")) {
            rows.add(deduction(asMap(o)));
        }
        Map<String, LocalDate> filings = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : asMap(m.getOrDefault("filings", new LinkedHashMap<>())).entrySet()) {
            filings.put(e.getKey(), LocalDate.parse(String.valueOf(e.getValue())));
        }
        book.restore(deductor(asMap(m.getOrDefault("deductor", new LinkedHashMap<>()))),
                params(asMap(m.getOrDefault("params", new LinkedHashMap<>()))),
                people, paid, rows, filings, integer(m, "nextId", 1));
        return book;
    }

    static Map<String, Object> deductor(Deductor d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", d.name());
        m.put("tan", d.tan());
        m.put("pan", d.pan());
        m.put("address", d.address());
        m.put("responsiblePerson", d.responsiblePerson());
        m.put("designation", d.designation());
        return m;
    }

    static Deductor deductor(Map<String, Object> m) {
        return new Deductor(str(m, "name"), str(m, "tan"), str(m, "pan"), str(m, "address"),
                str(m, "responsiblePerson"), str(m, "designation"));
    }

    /** Parameters travel as their editable text form, which is also what the data file holds. */
    static Map<String, Object> params(Params p) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (Params.Entry e : p.describe()) {
            m.put(e.key(), e.value());
        }
        return m;
    }

    static Params params(Map<String, Object> m) {
        Map<String, String> text = new LinkedHashMap<>();
        m.forEach((k, v) -> text.put(k, v == null ? "" : String.valueOf(v)));
        // A file from before the figures were split by year used one set for every year: carry it to
        // both, so nothing saved changes by itself. Params.outdated() then says what is out of date.
        for (String key : List.of("rebateIncomeCapNew", "rebateMaxNew", "slabsNew")) {
            if (text.containsKey(key)) {
                text.putIfAbsent(key + "2024", text.get(key));
            }
        }
        return Params.defaults().edit(text);
    }

    static Map<String, Object> deductee(Deductee d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pan", d.pan());
        m.put("name", d.name());
        m.put("kind", d.kind().name());
        m.put("note", d.note());
        Map<String, Object> salaries = new LinkedHashMap<>();
        d.salaries().forEach((fy, s) -> salaries.put(String.valueOf(fy), salary(s)));
        m.put("salaries", salaries);
        return m;
    }

    static Deductee deductee(Map<String, Object> m) {
        Deductee d = new Deductee(str(m, "pan"), str(m, "name"),
                Deductee.Kind.parse(str(m, "kind")), str(m, "note"));
        for (Map.Entry<String, Object> e : asMap(m.getOrDefault("salaries", new LinkedHashMap<>())).entrySet()) {
            d.setSalary(Integer.parseInt(e.getKey()), salary(asMap(e.getValue())));
        }
        return d;
    }

    static Map<String, Object> salary(SalaryDetail s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("regime", s.regime().name());
        m.put("salary17x1", Money.plain(s.salary17x1()));
        m.put("perquisites17x2", Money.plain(s.perquisites17x2()));
        m.put("profitsInLieu17x3", Money.plain(s.profitsInLieu17x3()));
        m.put("exemptUnderSection10", Money.plain(s.exemptUnderSection10()));
        m.put("exemptNote", s.exemptNote());
        m.put("entertainment16xii", Money.plain(s.entertainment16xii()));
        m.put("professionalTax16xiii", Money.plain(s.professionalTax16xiii()));
        m.put("otherIncome192x2B", Money.plain(s.otherIncome192x2B()));
        m.put("housePropertyLoss", Money.plain(s.housePropertyLoss()));
        m.put("ded80c", Money.plain(s.ded80c()));
        m.put("ded80ccd1b", Money.plain(s.ded80ccd1b()));
        m.put("ded80ccd2", Money.plain(s.ded80ccd2()));
        m.put("dedOtherChapterVia", Money.plain(s.dedOtherChapterVia()));
        m.put("chapterViaNote", s.chapterViaNote());
        m.put("surcharge", Money.plain(s.surcharge()));
        m.put("relief89", Money.plain(s.relief89()));
        return m;
    }

    static SalaryDetail salary(Map<String, Object> m) {
        return new SalaryDetail(Regime.parse(str(m, "regime")),
                money(m, "salary17x1"), money(m, "perquisites17x2"), money(m, "profitsInLieu17x3"),
                money(m, "exemptUnderSection10"), str(m, "exemptNote"),
                money(m, "entertainment16xii"), money(m, "professionalTax16xiii"),
                money(m, "otherIncome192x2B"), money(m, "housePropertyLoss"),
                money(m, "ded80c"), money(m, "ded80ccd1b"), money(m, "ded80ccd2"),
                money(m, "dedOtherChapterVia"), str(m, "chapterViaNote"),
                money(m, "surcharge"), money(m, "relief89"));
    }

    static Map<String, Object> challan(Challan c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.id());
        m.put("form", c.form().code());
        m.put("bsrCode", c.bsrCode());
        m.put("serial", c.serial());
        m.put("depositDate", c.depositDate().toString());
        m.put("tds", Money.plain(c.tds()));
        m.put("surcharge", Money.plain(c.surcharge()));
        m.put("cess", Money.plain(c.cess()));
        m.put("interest", Money.plain(c.interest()));
        m.put("fee", Money.plain(c.fee()));
        m.put("others", Money.plain(c.others()));
        m.put("note", c.note());
        return m;
    }

    static Challan challan(Map<String, Object> m) {
        return new Challan(str(m, "id"), FormType.parse(str(m, "form")), str(m, "bsrCode"), str(m, "serial"),
                date(m, "depositDate"), money(m, "tds"), money(m, "surcharge"), money(m, "cess"),
                money(m, "interest"), money(m, "fee"), money(m, "others"), str(m, "note"));
    }

    static Map<String, Object> deduction(Deduction d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.id());
        m.put("form", d.form().code());
        m.put("pan", d.pan());
        m.put("section", d.section());
        m.put("amountPaid", Money.plain(d.amountPaid()));
        m.put("tds", Money.plain(d.tds()));
        m.put("surcharge", Money.plain(d.surcharge()));
        m.put("cess", Money.plain(d.cess()));
        m.put("creditDate", d.creditDate().toString());
        m.put("deductionDate", d.deductionDate().toString());
        m.put("challanId", d.challanId());
        m.put("note", d.note());
        return m;
    }

    static Deduction deduction(Map<String, Object> m) {
        return new Deduction(str(m, "id"), FormType.parse(str(m, "form")), str(m, "pan"), str(m, "section"),
                money(m, "amountPaid"), money(m, "tds"), money(m, "surcharge"), money(m, "cess"),
                date(m, "creditDate"), date(m, "deductionDate"), str(m, "challanId"), str(m, "note"));
    }

    // ---------- views for the interface ----------

    static Map<String, Object> statement(Statement st) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("quarter", st.quarter().key());
        m.put("quarterLabel", st.quarter().label());
        m.put("financialYear", st.quarter().financialYear());
        m.put("form", st.form().code());
        TdsLaw law = st.quarter().law();
        m.put("formName", st.form().name(law));
        m.put("cites", new LinkedHashMap<String, Object>(law.cites()));
        m.put("sectionLabel", law.sectionLabel());
        List<Object> choices = new ArrayList<>();
        law.sectionChoices(st.form()).forEach((value, label) -> {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("value", value);
            cm.put("label", label);
            choices.add(cm);
        });
        m.put("sectionChoices", choices);
        m.put("compiledOn", st.compiledOn().toString());
        m.put("filedOn", st.filedOn() == null ? "" : st.filedOn().toString());
        m.put("due", st.due().toString());
        m.put("ready", st.ready());
        m.put("blockers", st.count(Finding.Severity.BLOCKER));
        m.put("warnings", st.count(Finding.Severity.WARNING));
        Statement.Totals t = st.totals();
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("amountPaid", Money.plain(t.amountPaid()));
        totals.put("tds", Money.plain(t.tds()));
        totals.put("surcharge", Money.plain(t.surcharge()));
        totals.put("cess", Money.plain(t.cess()));
        totals.put("deducted", Money.plain(t.deducted()));
        totals.put("challanDeductionPart", Money.plain(t.challanDeductionPart()));
        totals.put("challanInterest", Money.plain(t.challanInterest()));
        totals.put("challanFee", Money.plain(t.challanFee()));
        totals.put("interestDue", Money.plain(t.interestDue()));
        totals.put("feeDue", Money.plain(t.feeDue()));
        m.put("totals", totals);
        List<Object> rows = new ArrayList<>();
        for (Statement.Row r : st.rows()) {
            Map<String, Object> rm = deduction(r.deduction());
            rm.put("name", r.name());
            rm.put("panValid", Pan.valid(r.deduction().pan()));
            rm.put("deducted", Money.plain(r.deduction().deducted()));
            rm.put("effectiveRate", r.deduction().effectiveRateBps() < 0 ? ""
                    : Money.plain(r.deduction().effectiveRateBps()));
            rm.put("challanRef", r.challan() == null ? "" : r.challan().reference());
            rm.put("depositDue", r.depositDue().toString());
            rm.put("daysLate", r.daysLate());
            rm.put("interest", Money.plain(r.interest()));
            rows.add(rm);
        }
        m.put("rows", rows);
        List<Object> challans = new ArrayList<>();
        for (Statement.ChallanLine line : st.challans()) {
            Map<String, Object> cm = challan(line.challan());
            cm.put("reference", line.challan().reference());
            cm.put("total", Money.plain(line.challan().total()));
            cm.put("deductionPart", Money.plain(line.challan().deductionPart()));
            cm.put("rowCount", line.rowCount());
            cm.put("allocated", Money.plain(line.allocated()));
            cm.put("balance", Money.plain(line.balance()));
            challans.add(cm);
        }
        m.put("challans", challans);
        m.put("findings", findings(st.findings()));
        return m;
    }

    static Map<String, Object> form16(Form16 f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pan", f.pan());
        m.put("name", f.name());
        m.put("financialYear", f.financialYear());
        m.put("fyStartYear", f.fyStartYear());
        m.put("cites", new LinkedHashMap<String, Object>(f.law().cites()));
        m.put("regime", f.detail().regime().name());
        m.put("totalIncome", Money.plain(f.totalIncome()));
        m.put("netTaxPayable", Money.plain(f.netTaxPayable()));
        m.put("taxDeducted", Money.plain(f.taxDeducted()));
        m.put("shortfall", Money.plain(f.shortfall()));
        m.put("due", f.due().toString());
        m.put("ready", f.ready());
        List<Object> lines = new ArrayList<>();
        for (Form16.Line line : f.lines()) {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("number", line.number());
            lm.put("label", line.label());
            lm.put("amount", Money.plain(line.amount()));
            lm.put("level", line.level());
            lm.put("emphasis", line.emphasis());
            lm.put("note", line.note());
            lines.add(lm);
        }
        m.put("lines", lines);
        List<Object> quarters = new ArrayList<>();
        for (Form16.QuarterLine q : f.quarters()) {
            Map<String, Object> qm = new LinkedHashMap<>();
            qm.put("quarter", q.quarter().key());
            qm.put("number", q.quarter().number());
            qm.put("deducted", Money.plain(q.deducted()));
            qm.put("deposited", Money.plain(q.depositedUnderChallans()));
            qm.put("reconciled", q.reconciled());
            quarters.add(qm);
        }
        m.put("quarters", quarters);
        m.put("salary", salary(f.detail()));
        m.put("findings", findings(f.findings()));
        return m;
    }

    static List<Object> findings(List<Finding> findings) {
        List<Object> out = new ArrayList<>();
        for (Finding f : findings) {
            Map<String, Object> fm = new LinkedHashMap<>();
            fm.put("severity", f.severity().name().toLowerCase());
            fm.put("where", f.where());
            fm.put("message", f.message());
            out.add(fm);
        }
        return out;
    }

    // ---------- small readers ----------

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object o) {
        if (!(o instanceof Map)) {
            throw new IllegalArgumentException("expected a JSON object");
        }
        return (Map<String, Object>) o;
    }

    static List<Object> list(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) {
            return List.of();
        }
        if (!(v instanceof List)) {
            throw new IllegalArgumentException(key + " must be a JSON array");
        }
        return (List<Object>) v;
    }

    static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    static boolean bool(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Boolean b ? b : Boolean.parseBoolean(str(m, key));
    }

    static int integer(Map<String, Object> m, String key, int fallback) {
        Object v = m.get(key);
        if (v == null || String.valueOf(v).isBlank()) {
            return fallback;
        }
        if (v instanceof BigDecimal d) {
            return d.intValueExact();
        }
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a whole number, not " + v);
        }
    }

    static long money(Map<String, Object> m, String key) {
        return Money.parse(str(m, key));
    }

    static LocalDate date(Map<String, Object> m, String key) {
        String s = str(m, key).trim();
        if (s.isEmpty()) {
            throw new IllegalArgumentException(key + " is needed, as a date like 2026-07-05");
        }
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(key + " must be a date like 2026-07-05, not " + s);
        }
    }

    static LocalDate optionalDate(Map<String, Object> m, String key) {
        return str(m, key).trim().isEmpty() ? null : date(m, key);
    }

    static Quarter quarter(String s) {
        return Quarter.parse(s);
    }
}
