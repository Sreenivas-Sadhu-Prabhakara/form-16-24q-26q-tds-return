package openmsme.tds.domain;

import java.time.LocalDate;
import java.time.MonthDay;

/**
 * A quarter of an Indian financial year, which runs 1 April to 31 March.
 * {@code fyStartYear} 2026 means tax year 2026-27: Q1 April-June 2026, Q2 July-September,
 * Q3 October-December, Q4 January-March 2027.
 */
public record Quarter(int fyStartYear, int number) implements Comparable<Quarter> {

    public Quarter {
        if (fyStartYear < 1961 || fyStartYear > 2200) {
            throw new IllegalArgumentException("financial year " + fyStartYear + " is out of range");
        }
        if (number < 1 || number > 4) {
            throw new IllegalArgumentException("quarter must be 1, 2, 3 or 4, not " + number);
        }
    }

    /** The quarter a date falls in. 1 January 2027 is Q4 of tax year 2026-27. */
    public static Quarter of(LocalDate d) {
        int fy = d.getMonthValue() >= 4 ? d.getYear() : d.getYear() - 1;
        int monthsIn = (d.getMonthValue() + 8) % 12;   // April -> 0, March -> 11
        return new Quarter(fy, monthsIn / 3 + 1);
    }

    /** "2026-1" — the key used in the data file and in query strings. */
    public static Quarter parse(String s) {
        String[] parts = (s == null ? "" : s.trim()).split("-");
        try {
            if (parts.length != 2) {
                throw new NumberFormatException();
            }
            return new Quarter(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("quarter must look like 2026-1 (April-June 2026), not " + s);
        }
    }

    public String key() {
        return fyStartYear + "-" + number;
    }

    /** "FY 2025-26", or "tax year 2026-27" from 1 April 2026. */
    public String financialYear() {
        return TdsLaw.yearLabel(fyStartYear);
    }

    /** The Act whose forms this quarter's statement is prepared on. */
    public TdsLaw law() {
        return TdsLaw.ofYear(fyStartYear);
    }

    /** "Q3 tax year 2026-27 (Oct-Dec 2026)" */
    public String label() {
        return "Q" + number + " " + financialYear() + " (" + shortMonths() + ")";
    }

    private String shortMonths() {
        LocalDate f = firstDay();
        LocalDate l = lastDay();
        return f.getMonth().toString().charAt(0) + f.getMonth().toString().substring(1, 3).toLowerCase()
                + "-" + l.getMonth().toString().charAt(0) + l.getMonth().toString().substring(1, 3).toLowerCase()
                + " " + l.getYear();
    }

    public LocalDate firstDay() {
        int month = (number - 1) * 3 + 4;          // Q1 -> 4, Q4 -> 13
        int year = fyStartYear + (month > 12 ? 1 : 0);
        return LocalDate.of(year, month > 12 ? month - 12 : month, 1);
    }

    public LocalDate lastDay() {
        return firstDay().plusMonths(2).withDayOfMonth(firstDay().plusMonths(2).lengthOfMonth());
    }

    public boolean contains(LocalDate d) {
        return d != null && !d.isBefore(firstDay()) && !d.isAfter(lastDay());
    }

    /** The last day of the financial year this quarter belongs to. */
    public LocalDate fyLastDay() {
        return LocalDate.of(fyStartYear + 1, 3, 31);
    }

    /**
     * The date the statement for this quarter is due, from the editable
     * parameters. Q4's date falls in the next financial year, so a due month
     * before April belongs to the calendar year after the quarter ends.
     */
    public LocalDate statementDue(Params params) {
        MonthDay md = params.statementDue().get(number - 1);
        int year = lastDay().getYear() + (md.getMonthValue() < lastDay().getMonthValue() ? 1 : 0);
        return md.atYear(year);
    }

    @Override
    public int compareTo(Quarter o) {
        return fyStartYear != o.fyStartYear ? Integer.compare(fyStartYear, o.fyStartYear)
                : Integer.compare(number, o.number);
    }
}
