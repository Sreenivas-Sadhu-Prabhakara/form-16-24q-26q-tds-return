package openmsme.tds.domain;

import java.time.LocalDate;

/** A small register: one employer, one employee, one vendor, Q2 of tax year 2026-27. */
final class Fixtures {

    static final LocalDate TODAY = LocalDate.of(2026, 10, 15);
    static final String EMPLOYEE = "ABCPK1234F";
    static final String VENDOR = "AABCV5678G";
    static final Quarter Q2 = new Quarter(2026, 2);

    private Fixtures() {
    }

    static Book book() {
        Book b = new Book();
        b.setDeductor(new Deductor("Sunrise Fabricators", "BLRS12345B", "AABCS1234K",
                "12 Industrial Estate, Bengaluru 560058", "R Kumar", "Partner"));
        b.saveDeductee(EMPLOYEE, "Anita Rao", Deductee.Kind.EMPLOYEE, "");
        b.saveDeductee(VENDOR, "Vinay Transport Pvt Ltd", Deductee.Kind.VENDOR, "");
        return b;
    }

    /** A reconciled Q2 Form 140: one vendor row of ₹1,000 tax under a challan that covers exactly that. */
    static Book reconciledQ2() {
        Book b = book();
        Challan c = b.addChallan(FormType.Q26, "0510308", "00042", LocalDate.parse("2026-08-07"),
                Money.parse("1000"), 0, 0, 0, 0, 0, "");
        b.addDeduction(VENDOR, "1023", Money.parse("100000"), Money.parse("1000"), 0, 0,
                LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-10"), c.id(), "invoice 118");
        return b;
    }

    static SalaryDetail salary(Regime regime, String gross, String exempt, String eightyC) {
        return new SalaryDetail(regime, Money.parse(gross), 0, 0, Money.parse(exempt), "HRA",
                0, Money.parse("2400"), 0, 0, Money.parse(eightyC), 0, 0, 0, "", 0, 0);
    }
}
