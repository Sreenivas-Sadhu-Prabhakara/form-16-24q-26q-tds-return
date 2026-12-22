package openmsme.tds.domain;

/**
 * What one employee's Form 130 (Form 16 up to FY 2025-26) is worked out
 * from, for one year. Every figure is in paise and comes from the employer's own payroll —
 * the tool does not guess any of it.
 *
 * <p>Surcharge is entered rather than computed: it applies only well above the
 * MSME salary range and needs marginal relief, which this tool deliberately
 * does not attempt.
 */
public record SalaryDetail(
        Regime regime,
        long salary17x1,
        long perquisites17x2,
        long profitsInLieu17x3,
        long exemptUnderSection10,
        String exemptNote,
        long entertainment16xii,
        long professionalTax16xiii,
        long otherIncome192x2B,
        long housePropertyLoss,
        long ded80c,
        long ded80ccd1b,
        long ded80ccd2,
        long dedOtherChapterVia,
        String chapterViaNote,
        long surcharge,
        long relief89) {

    public SalaryDetail {
        for (long v : new long[]{salary17x1, perquisites17x2, profitsInLieu17x3, exemptUnderSection10,
                entertainment16xii, professionalTax16xiii, otherIncome192x2B, housePropertyLoss,
                ded80c, ded80ccd1b, ded80ccd2, dedOtherChapterVia, surcharge, relief89}) {
            if (v < 0) {
                throw new IllegalArgumentException("a salary figure cannot be negative");
            }
        }
        exemptNote = exemptNote == null ? "" : exemptNote.trim();
        chapterViaNote = chapterViaNote == null ? "" : chapterViaNote.trim();
    }

    public static SalaryDetail empty() {
        return new SalaryDetail(Regime.NEW, 0, 0, 0, 0, "", 0, 0, 0, 0, 0, 0, 0, 0, "", 0, 0);
    }

    public long grossSalary() {
        return Money.sum(salary17x1, perquisites17x2, profitsInLieu17x3);
    }

    public boolean isEmpty() {
        return grossSalary() == 0;
    }
}
