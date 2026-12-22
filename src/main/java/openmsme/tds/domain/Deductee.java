package openmsme.tds.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Someone tax was deducted from: an employee whose deductions go in Form 138
 * (24Q up to March 2026), or a vendor, contractor or landlord whose deductions
 * go in Form 140 (26Q up to March 2026). Keyed by
 * PAN, which is how both statements identify a deductee.
 */
public final class Deductee {

    /** Which statement this deductee's payments belong in. */
    public enum Kind {
        EMPLOYEE(FormType.Q24), VENDOR(FormType.Q26);

        private final FormType form;

        Kind(FormType form) {
            this.form = form;
        }

        public FormType form() {
            return form;
        }

        public static Kind parse(String s) {
            String v = s == null ? "" : s.trim().toUpperCase();
            return switch (v) {
                case "EMPLOYEE", "SALARY", "24Q", "138" -> EMPLOYEE;
                case "VENDOR", "NON-SALARY", "26Q", "140" -> VENDOR;
                default -> throw new IllegalArgumentException("deductee must be EMPLOYEE or VENDOR, not " + s);
            };
        }
    }

    private final String pan;
    private String name;
    private Kind kind;
    private String note;
    /** Salary certificate inputs, by financial-year start year. */
    private final Map<Integer, SalaryDetail> salaries = new TreeMap<>();

    public Deductee(String pan, String name, Kind kind, String note) {
        String p = Pan.normalise(pan);
        if (p.isEmpty()) {
            throw new IllegalArgumentException("a deductee needs a PAN");
        }
        this.pan = p;
        setName(name);
        this.kind = kind;
        this.note = note == null ? "" : note.trim();
    }

    public String pan() {
        return pan;
    }

    public String name() {
        return name;
    }

    public Kind kind() {
        return kind;
    }

    public String note() {
        return note;
    }

    public void setName(String value) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            throw new IllegalArgumentException("a deductee needs a name");
        }
        this.name = v;
    }

    public void setKind(Kind value) {
        this.kind = value;
    }

    public void setNote(String value) {
        this.note = value == null ? "" : value.trim();
    }

    public Map<Integer, SalaryDetail> salaries() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(salaries));
    }

    /** The salary detail for a financial year, or an empty one. */
    public SalaryDetail salary(int fyStartYear) {
        return salaries.getOrDefault(fyStartYear, SalaryDetail.empty());
    }

    public boolean hasSalary(int fyStartYear) {
        return salaries.containsKey(fyStartYear);
    }

    public void setSalary(int fyStartYear, SalaryDetail detail) {
        if (kind != Kind.EMPLOYEE) {
            throw new IllegalStateException("salary detail belongs to an employee; "
                    + pan + " is recorded as a vendor");
        }
        if (detail == null || detail.isEmpty()) {
            salaries.remove(fyStartYear);
        } else {
            salaries.put(fyStartYear, detail);
        }
    }
}
