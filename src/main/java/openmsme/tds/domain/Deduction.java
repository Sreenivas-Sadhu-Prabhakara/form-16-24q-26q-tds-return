package openmsme.tds.domain;

import java.time.LocalDate;

/**
 * One deductee row: a payment or credit to one person, the tax deducted from
 * it, and the challan that tax was deposited under.
 *
 * <p>The section is text as the user typed it: a section ("192", "194C") for
 * amounts paid or credited before 1 April 2026, a payment code ("1002",
 * "1023") from then on. {@link TdsLaw} checks which one belongs. The tool
 * neither picks the section nor the rate — that is a different job, and this
 * tool only reports the effective rate its figures imply.
 */
public final class Deduction {

    private final String id;
    private FormType form;
    private String pan;
    private String section;
    private long amountPaid;
    private long tds;
    private long surcharge;
    private long cess;
    private LocalDate creditDate;
    private LocalDate deductionDate;
    private String challanId;
    private String note;

    public Deduction(String id, FormType form, String pan, String section, long amountPaid, long tds,
                     long surcharge, long cess, LocalDate creditDate, LocalDate deductionDate,
                     String challanId, String note) {
        this.id = id;
        set(form, pan, section, amountPaid, tds, surcharge, cess, creditDate, deductionDate, challanId, note);
    }

    public void set(FormType form, String pan, String section, long amountPaid, long tds, long surcharge,
                    long cess, LocalDate creditDate, LocalDate deductionDate, String challanId, String note) {
        if (creditDate == null) {
            throw new IllegalArgumentException("a row needs the date the amount was paid or credited");
        }
        if (deductionDate == null) {
            throw new IllegalArgumentException("a row needs the date tax was deducted");
        }
        if (deductionDate.isBefore(creditDate)) {
            throw new IllegalArgumentException("tax cannot be deducted before the amount is paid or credited");
        }
        for (long v : new long[]{amountPaid, tds, surcharge, cess}) {
            if (v < 0) {
                throw new IllegalArgumentException("an amount cannot be negative");
            }
        }
        String s = section == null ? "" : section.trim().toUpperCase().replace("SECTION", "")
                .replace("SEC", "").replace("S.", "").replace("§", "").trim();
        if (s.isEmpty()) {
            throw new IllegalArgumentException("a row needs the section or payment code tax was deducted under");
        }
        this.form = form;
        this.pan = Pan.normalise(pan);
        this.section = s;
        this.amountPaid = amountPaid;
        this.tds = tds;
        this.surcharge = surcharge;
        this.cess = cess;
        this.creditDate = creditDate;
        this.deductionDate = deductionDate;
        this.challanId = challanId == null ? "" : challanId.trim();
        this.note = note == null ? "" : note.trim();
        if (deducted() > amountPaid) {
            throw new IllegalArgumentException("the tax deducted is more than the amount paid");
        }
    }

    public String id() {
        return id;
    }

    public FormType form() {
        return form;
    }

    public String pan() {
        return pan;
    }

    public String section() {
        return section;
    }

    public long amountPaid() {
        return amountPaid;
    }

    public long tds() {
        return tds;
    }

    public long surcharge() {
        return surcharge;
    }

    public long cess() {
        return cess;
    }

    public LocalDate creditDate() {
        return creditDate;
    }

    /**
     * The Act this payment falls under: the earlier of credit or payment decides, not the deduction. Salary goes
     * by its payment alone (s.192, now s.392), which is what the date of a salary row is.
     */
    public TdsLaw law() {
        return TdsLaw.on(creditDate);
    }

    public LocalDate deductionDate() {
        return deductionDate;
    }

    public String challanId() {
        return challanId;
    }

    public String note() {
        return note;
    }

    public void allocate(String challan) {
        this.challanId = challan == null ? "" : challan.trim();
    }

    /** Tax, surcharge and cess together: what has to be covered by a challan. */
    public long deducted() {
        return Money.sum(tds, surcharge, cess);
    }

    /** The rate the figures imply, in basis points, or -1 when nothing was paid. */
    public long effectiveRateBps() {
        return amountPaid == 0 ? -1 : Math.round(deducted() * 10_000.0 / amountPaid);
    }

    /**
     * The quarter the statement carrying this row covers: the quarter tax was deducted in. The exception is a
     * payment of the 1961 Act deducted after that Act ended. It goes on the old form, and the last quarter the old
     * forms cover is January-March 2026:
     * https://taxguru.in/income-tax/quarterly-tds-tcs-statements-forms-138-140-144-143-rpu-fvu.html
     */
    public Quarter quarter() {
        return deductedAfterItsActEnded() ? Quarter.of(TdsLaw.SWITCH.minusDays(1)) : Quarter.of(deductionDate);
    }

    /** Paid or credited by 31 March 2026, but tax was deducted from 1 April 2026 on. */
    public boolean deductedAfterItsActEnded() {
        return law() != TdsLaw.on(deductionDate);
    }
}
