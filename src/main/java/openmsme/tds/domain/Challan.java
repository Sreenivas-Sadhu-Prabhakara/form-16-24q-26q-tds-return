package openmsme.tds.domain;

import java.time.LocalDate;

/**
 * One challan already paid into the government account, as it appears on the
 * counterfoil: the BSR code of the bank branch, the challan serial number, the
 * date of deposit, and the breakup the challan was paid under.
 *
 * <p>The statement's deductee rows are allocated against these challans, and
 * what is allocated must not exceed what was paid — that mismatch is the
 * "short payment" a TRACES default is raised for.
 */
public final class Challan {

    private final String id;
    private FormType form;
    private String bsrCode;
    private String serial;
    private LocalDate depositDate;
    private long tds;
    private long surcharge;
    private long cess;
    private long interest;
    private long fee;
    private long others;
    private String note;

    public Challan(String id, FormType form, String bsrCode, String serial, LocalDate depositDate,
                   long tds, long surcharge, long cess, long interest, long fee, long others, String note) {
        this.id = id;
        set(form, bsrCode, serial, depositDate, tds, surcharge, cess, interest, fee, others, note);
    }

    public void set(FormType form, String bsrCode, String serial, LocalDate depositDate,
                    long tds, long surcharge, long cess, long interest, long fee, long others, String note) {
        if (depositDate == null) {
            throw new IllegalArgumentException("a challan needs its date of deposit");
        }
        for (long v : new long[]{tds, surcharge, cess, interest, fee, others}) {
            if (v < 0) {
                throw new IllegalArgumentException("a challan amount cannot be negative");
            }
        }
        this.form = form;
        this.bsrCode = bsrCode == null ? "" : bsrCode.trim();
        this.serial = serial == null ? "" : serial.trim();
        this.depositDate = depositDate;
        this.tds = tds;
        this.surcharge = surcharge;
        this.cess = cess;
        this.interest = interest;
        this.fee = fee;
        this.others = others;
        this.note = note == null ? "" : note.trim();
        if (total() == 0) {
            throw new IllegalArgumentException("a challan with nothing in it cannot be recorded");
        }
    }

    public String id() {
        return id;
    }

    public FormType form() {
        return form;
    }

    public String bsrCode() {
        return bsrCode;
    }

    public String serial() {
        return serial;
    }

    public LocalDate depositDate() {
        return depositDate;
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

    public long interest() {
        return interest;
    }

    public long fee() {
        return fee;
    }

    public long others() {
        return others;
    }

    public String note() {
        return note;
    }

    /** What the deductee rows may be allocated against: tax, surcharge and cess only. */
    public long deductionPart() {
        return Money.sum(tds, surcharge, cess);
    }

    public long total() {
        return Money.sum(tds, surcharge, cess, interest, fee, others);
    }

    /** "0510308 / 00042 / 2026-07-05" — how a challan is identified in a statement. */
    public String reference() {
        return bsrCode + " / " + serial + " / " + depositDate;
    }

    /** A BSR code is the seven-digit code of the collecting bank branch. */
    public boolean bsrLooksValid() {
        return bsrCode.length() == 7 && bsrCode.chars().allMatch(Character::isDigit);
    }
}
