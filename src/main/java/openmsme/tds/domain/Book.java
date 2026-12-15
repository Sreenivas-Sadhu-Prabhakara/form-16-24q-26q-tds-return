package openmsme.tds.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the tool holds: who is filing, the deductees, the deduction
 * register, the challans, when each statement was filed, and the parameters it
 * all computes with. Pure state and rules — no files, no HTTP.
 */
public final class Book {

    private Deductor deductor = Deductor.empty();
    private Params params = Params.defaults();
    private final Map<String, Deductee> deductees = new LinkedHashMap<>();
    private final Map<String, Challan> challans = new LinkedHashMap<>();
    private final Map<String, Deduction> deductions = new LinkedHashMap<>();
    private final Map<String, LocalDate> filedOn = new LinkedHashMap<>();
    private int nextId = 1;

    public Deductor deductor() {
        return deductor;
    }

    public void setDeductor(Deductor value) {
        this.deductor = value == null ? Deductor.empty() : value;
    }

    public Params params() {
        return params;
    }

    public void setParams(Params value) {
        this.params = value;
    }

    public int nextId() {
        return nextId;
    }

    public Map<String, Deductee> deductees() {
        return Collections.unmodifiableMap(deductees);
    }

    public Map<String, Challan> challans() {
        return Collections.unmodifiableMap(challans);
    }

    public Collection<Deduction> deductions() {
        return Collections.unmodifiableCollection(deductions.values());
    }

    // ---------- deductees ----------

    public Deductee deductee(String pan) {
        Deductee d = deductees.get(Pan.normalise(pan));
        if (d == null) {
            throw new IllegalArgumentException("no deductee with PAN " + Pan.normalise(pan));
        }
        return d;
    }

    /** Adds a deductee, or updates the one already filed under that PAN. */
    public Deductee saveDeductee(String pan, String name, Deductee.Kind kind, String note) {
        String key = Pan.normalise(pan);
        Deductee existing = deductees.get(key);
        if (existing == null) {
            Deductee fresh = new Deductee(key, name, kind, note);
            deductees.put(key, fresh);
            return fresh;
        }
        if (existing.kind() != kind && !existing.salaries().isEmpty()) {
            throw new IllegalStateException(existing.name() + " has salary detail recorded; clear it before"
                    + " changing them to a vendor");
        }
        existing.setName(name);
        existing.setKind(kind);
        existing.setNote(note);
        return existing;
    }

    public void deleteDeductee(String pan) {
        String key = Pan.normalise(pan);
        long rows = deductions.values().stream().filter(d -> d.pan().equals(key)).count();
        if (rows > 0) {
            throw new IllegalStateException(rows + " row(s) in the register are for PAN " + key
                    + "; delete them first");
        }
        if (deductees.remove(key) == null) {
            throw new IllegalArgumentException("no deductee with PAN " + key);
        }
    }

    public void setSalary(String pan, int fyStartYear, SalaryDetail detail) {
        deductee(pan).setSalary(fyStartYear, detail);
    }

    // ---------- challans ----------

    public Challan challan(String id) {
        Challan c = challans.get(id);
        if (c == null) {
            throw new IllegalArgumentException("no challan " + id);
        }
        return c;
    }

    public Challan addChallan(FormType form, String bsr, String serial, LocalDate date, long tds,
                              long surcharge, long cess, long interest, long fee, long others, String note) {
        String id = "C" + nextId++;
        Challan c = new Challan(id, form, bsr, serial, date, tds, surcharge, cess, interest, fee, others, note);
        challans.put(id, c);
        return c;
    }

    public void updateChallan(String id, FormType form, String bsr, String serial, LocalDate date, long tds,
                              long surcharge, long cess, long interest, long fee, long others, String note) {
        challan(id).set(form, bsr, serial, date, tds, surcharge, cess, interest, fee, others, note);
    }

    public void deleteChallan(String id) {
        challan(id);
        long used = deductions.values().stream().filter(d -> d.challanId().equals(id)).count();
        if (used > 0) {
            throw new IllegalStateException(used + " row(s) are allocated to challan " + id
                    + "; move them to another challan first");
        }
        challans.remove(id);
    }

    // ---------- the deduction register ----------

    public Deduction deduction(String id) {
        Deduction d = deductions.get(id);
        if (d == null) {
            throw new IllegalArgumentException("no row " + id);
        }
        return d;
    }

    public Deduction addDeduction(String pan, String section, long amountPaid, long tds, long surcharge,
                                  long cess, LocalDate creditDate, LocalDate deductionDate,
                                  String challanId, String note) {
        Deductee who = deductee(pan);
        checkChallan(challanId);
        String id = "D" + nextId++;
        Deduction d = new Deduction(id, who.kind().form(), who.pan(), section, amountPaid, tds, surcharge,
                cess, creditDate, deductionDate, challanId, note);
        deductions.put(id, d);
        return d;
    }

    public void updateDeduction(String id, String pan, String section, long amountPaid, long tds,
                                long surcharge, long cess, LocalDate creditDate, LocalDate deductionDate,
                                String challanId, String note) {
        Deductee who = deductee(pan);
        checkChallan(challanId);
        deduction(id).set(who.kind().form(), who.pan(), section, amountPaid, tds, surcharge, cess,
                creditDate, deductionDate, challanId, note);
    }

    public void deleteDeduction(String id) {
        deduction(id);
        deductions.remove(id);
    }

    /** Puts a row under a challan, or takes it off one when {@code challanId} is blank. */
    public void allocate(String id, String challanId) {
        checkChallan(challanId);
        deduction(id).allocate(challanId);
    }

    private void checkChallan(String challanId) {
        if (challanId != null && !challanId.isBlank() && !challans.containsKey(challanId.trim())) {
            throw new IllegalArgumentException("no challan " + challanId);
        }
    }

    // ---------- filing dates ----------

    public LocalDate filedOn(Quarter quarter, FormType form) {
        return filedOn.get(filingKey(quarter, form));
    }

    public void setFiledOn(Quarter quarter, FormType form, LocalDate date) {
        String key = filingKey(quarter, form);
        if (date == null) {
            filedOn.remove(key);
        } else {
            if (date.isBefore(quarter.lastDay())) {
                throw new IllegalArgumentException("a statement cannot be filed before the quarter ends on "
                        + quarter.lastDay());
            }
            filedOn.put(key, date);
        }
    }

    public Map<String, LocalDate> filings() {
        return Collections.unmodifiableMap(filedOn);
    }

    public static String filingKey(Quarter quarter, FormType form) {
        return quarter.key() + "/" + form.code();
    }

    /** The quarters that have anything recorded against them, newest first. */
    public List<Quarter> quartersInUse() {
        return deductions.values().stream().map(Deduction::quarter).distinct()
                .sorted(Comparator.reverseOrder()).toList();
    }

    // ---------- loading ----------

    /** Replaces everything, for the store when it reads the data file. */
    public void restore(Deductor deductor, Params params, Collection<Deductee> people,
                        Collection<Challan> paid, Collection<Deduction> rows,
                        Map<String, LocalDate> filings, int nextId) {
        this.deductor = deductor;
        this.params = params;
        this.deductees.clear();
        for (Deductee d : people) {
            this.deductees.put(d.pan(), d);
        }
        this.challans.clear();
        for (Challan c : paid) {
            this.challans.put(c.id(), c);
        }
        this.deductions.clear();
        for (Deduction d : rows) {
            this.deductions.put(d.id(), d);
        }
        this.filedOn.clear();
        this.filedOn.putAll(filings);
        this.nextId = Math.max(1, nextId);
    }
}
