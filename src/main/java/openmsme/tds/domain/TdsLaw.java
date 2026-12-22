package openmsme.tds.domain;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Which Income-tax Act a payment falls under, and what each Act calls the same
 * thing. Every form name, section number and payment code the tool prints comes
 * from this file.
 *
 * <p>The 2025 Act applies where the <em>earlier</em> of credit or payment is on
 * or after 1 April 2026. Quarters up to January-March 2026, and later
 * corrections to them, stay with the 1961 Act, its sections and its forms.
 * Rates and due dates were carried over, so {@link Params} serves both.
 *
 * <p>Sources, read 22 December 2026:
 * <ul>
 *   <li>Form 138, its s.397(3)(b), codes 1001-1003 and 1032, and the ss.123, 124(3),
 *       156, 157, 392(4) in its Annexure II:
 *       https://tinpan.proteantech.in/downloads/e-tds/FN%20138-24Q.pdf</li>
 *   <li>Payment codes for Form 140: https://help.tallysolutions.com/tds-nature-of-payment-income-tax-act/
 *       and, against the old sections, https://razorpay.com/payroll/new-tds-tcs-section-codes-india-2026/</li>
 *   <li>The changeover: https://www.incometax.gov.in/iec/foportal/help/all-topics/e-filing-services/tds-compliance</li>
 *   <li>ss.19, 109, 124, 156, 202, 398, 427 and 516, one page each: https://www.aubsp.com/income-tax-act-2025-section-156</li>
 *   <li>ss.11, 16-19, 123, 157, 202:
 *       https://www.aaptaxlaw.com/income-tax-act-2025/income-tax-act-1961-vs-2025-section-mapping-old-to-new.html</li>
 *   <li>Form 130 and s.392(4):
 *       https://www.taxmann.com/post/blog/tds-on-salary-section-392-income-tax-act-2025</li>
 *   <li>Rules 215 and 219: https://webtel.in/images/Webtel_Employee_IT_Forms_Checklist.pdf;
 *       rule 218: https://taxguru.in/income-tax/7-october-2026-tds-tcs-deposit-deadline-income-tax-act-2025-compliance-guide.html</li>
 * </ul>
 */
public enum TdsLaw {
    ACT_1961("Income-tax Act, 1961"),
    ACT_2025("Income-tax Act, 2025");

    /** First day of the 2025 Act, tested against the earlier of credit or payment. */
    public static final LocalDate SWITCH = LocalDate.of(2026, 4, 1);

    /** 1961 Act reference to the 2025 Act reference for the same rule. */
    private static final Map<String, String> CITES = new LinkedHashMap<>();
    /** Old section to the payment codes that replaced it. */
    private static final Map<String, String> CODES_FOR_SECTION = new LinkedHashMap<>();
    /** Every payment code this tool knows, with what it is for. */
    private static final Map<String, String> PAYMENT_CODES = new LinkedHashMap<>();
    private static final Pattern OLD_SECTION = Pattern.compile("(19|9)[2-5].*");
    private static final Pattern FOUR_DIGIT_CODE = Pattern.compile("10\\d\\d");
    private static final Pattern NEW_SECTION = Pattern.compile("39[23].*");
    /** The whole code list printed on Form 138 (note 1 to its Annexure I); none of the salary codes goes on Form 140. */
    private static final List<String> FORM_138_CODES = List.of("1001", "1002", "1003", "1032");

    static {
        CITES.put("10", "11");                      // read with Schedules II to VII
        CITES.put("16", "19");
        CITES.put("16(ia)", "19(1)");
        CITES.put("16(iii)", "19(1)");
        CITES.put("17(1)", "16");
        CITES.put("17(2)", "17");
        CITES.put("17(3)", "18");
        CITES.put("71(3A)", "109(1)(b)");
        CITES.put("80C", "123");
        CITES.put("80C, 80CCC and 80CCD(1)", "123");
        CITES.put("80CCE", "123");
        CITES.put("80CCD(1B)", "124(3)");
        CITES.put("80CCD(2)", "124(1)");
        CITES.put("87A", "156");
        CITES.put("89", "157");
        CITES.put("115BAC", "202");
        CITES.put("115BAC(2)", "202(2)");
        CITES.put("192", "392");
        CITES.put("192(2B)", "392(4)");
        CITES.put("201(1A)", "398");
        CITES.put("201(1A)(i)", "398");
        CITES.put("201(1A)(ii)", "398");
        CITES.put("203", "395");
        CITES.put("234E", "427");
        CITES.put("288A", "516");
        CITES.put("Chapter VI-A", "Chapter VIII");
        CITES.put("rule 31", "rule 215");
        CITES.put("Form 16", "Form 130");
        CITES.put("Form 16A", "Form 131");
        CITES.put("Part A", "Part B");              // the quarterly summary TRACES makes
        CITES.put("Part B", "Part C");              // the computation

        PAYMENT_CODES.put("1001", "Salary: government other than Union Government");
        PAYMENT_CODES.put("1002", "Salary: employer other than government");
        PAYMENT_CODES.put("1003", "Salary: Union Government");
        PAYMENT_CODES.put("1032", "Payment to a specified senior citizen");
        PAYMENT_CODES.put("1004", "Accumulated provident fund balance");
        PAYMENT_CODES.put("1005", "Insurance commission");
        PAYMENT_CODES.put("1006", "Commission or brokerage");
        PAYMENT_CODES.put("1008", "Rent of machinery");
        PAYMENT_CODES.put("1009", "Rent other than machinery");
        PAYMENT_CODES.put("1011", "Non-cash consideration, s.67(14)");
        PAYMENT_CODES.put("1012", "Compensation on acquiring immovable property");
        PAYMENT_CODES.put("1013", "Income from mutual fund units");
        PAYMENT_CODES.put("1014", "Business trust units: interest");
        PAYMENT_CODES.put("1015", "Business trust units: dividend");
        PAYMENT_CODES.put("1016", "Business trust units: rent");
        PAYMENT_CODES.put("1017", "Income from investment fund units");
        PAYMENT_CODES.put("1018", "Income from a securitisation trust");
        PAYMENT_CODES.put("1019", "Interest on securities");
        PAYMENT_CODES.put("1020", "Bank interest: senior citizen");
        PAYMENT_CODES.put("1021", "Bank interest: other than senior citizen");
        PAYMENT_CODES.put("1022", "Interest other than on securities, not paid by a bank");
        PAYMENT_CODES.put("1023", "Contractor: individual or HUF");
        PAYMENT_CODES.put("1024", "Contractor: other than individual or HUF");
        PAYMENT_CODES.put("1026", "Technical services");
        PAYMENT_CODES.put("1027", "Professional services");
        PAYMENT_CODES.put("1028", "Director's fees other than salary");
        PAYMENT_CODES.put("1029", "Dividend");
        PAYMENT_CODES.put("1030", "Life insurance policy payment");
        PAYMENT_CODES.put("1031", "Purchase of goods");
        PAYMENT_CODES.put("1033", "Business benefit or perquisite");
        PAYMENT_CODES.put("1034", "Business benefit or perquisite, in kind");
        PAYMENT_CODES.put("1035", "E-commerce participant");
        PAYMENT_CODES.put("1037", "Virtual digital asset");
        PAYMENT_CODES.put("1038", "Virtual digital asset, in kind");
        PAYMENT_CODES.put("1058", "Lottery or betting winnings");
        PAYMENT_CODES.put("1059", "Lottery or betting winnings, tax paid before release");
        PAYMENT_CODES.put("1060", "Online game winnings");
        PAYMENT_CODES.put("1061", "Online game winnings, tax paid before release");
        PAYMENT_CODES.put("1062", "Horse race winnings");
        PAYMENT_CODES.put("1063", "Lottery ticket commission");
        PAYMENT_CODES.put("1064", "Cash withdrawal: co-operative society");
        PAYMENT_CODES.put("1065", "Cash withdrawal: other");
        PAYMENT_CODES.put("1066", "National Savings Scheme deposit");
        PAYMENT_CODES.put("1067", "Payment to a partner of a firm");

        CODES_FOR_SECTION.put("192", "1002 (1001 or 1003 where the employer is a government)");
        CODES_FOR_SECTION.put("192A", "1004");
        CODES_FOR_SECTION.put("193", "1019");
        CODES_FOR_SECTION.put("194", "1029");
        CODES_FOR_SECTION.put("194A", "1022, or 1020 or 1021 for a bank");
        CODES_FOR_SECTION.put("194C", "1023 (paid to an individual or HUF) or 1024 (anyone else)");
        CODES_FOR_SECTION.put("194D", "1005");
        CODES_FOR_SECTION.put("194H", "1006");
        CODES_FOR_SECTION.put("194I", "1008 (machinery) or 1009 (other rent)");
        CODES_FOR_SECTION.put("194J", "1026 (technical), 1027 (professional) or 1028 (director)");
        CODES_FOR_SECTION.put("194K", "1013");
        CODES_FOR_SECTION.put("194O", "1035");
        CODES_FOR_SECTION.put("194Q", "1031");
        CODES_FOR_SECTION.put("194R", "1033 or 1034");
        CODES_FOR_SECTION.put("194T", "1067");
    }

    private final String title;

    TdsLaw(String title) {
        this.title = title;
    }

    /** The Act for a payment, from the earlier of its credit or payment date. */
    public static TdsLaw on(LocalDate creditOrPayment) {
        return creditOrPayment.isBefore(SWITCH) ? ACT_1961 : ACT_2025;
    }

    /** The Act for a year starting 1 April of {@code startYear}. */
    public static TdsLaw ofYear(int startYear) {
        return on(LocalDate.of(startYear, 4, 1));
    }

    public String title() {
        return title;
    }

    /** What this Act calls the rule the 1961 Act called {@code oldName}. */
    public String cite(String oldName) {
        String now = CITES.get(oldName);
        if (now == null) {
            throw new IllegalArgumentException("no reference recorded for " + oldName);
        }
        return this == ACT_1961 ? oldName : now;
    }

    /** Every reference under this Act, keyed by its 1961 name, for the interface. */
    public Map<String, String> cites() {
        Map<String, String> out = new LinkedHashMap<>();
        CITES.keySet().forEach(k -> out.put(k, cite(k)));
        return out;
    }

    /** "FY 2025-26" under the 1961 Act, "tax year 2026-27" under the 2025 Act. */
    public static String yearLabel(int startYear) {
        return (ofYear(startYear) == ACT_1961 ? "FY " : "tax year ") + startYear + "-"
                + String.format("%02d", (startYear + 1) % 100);
    }

    /** What a row is identified by: a section, or from 1 April 2026 a four-digit payment code. */
    public String sectionLabel() {
        return this == ACT_1961 ? "Section" : "Payment code";
    }

    /** What to offer for {@link #sectionLabel()} on a statement: value, then what it is for. */
    public Map<String, String> sectionChoices(FormType form) {
        Map<String, String> out = new LinkedHashMap<>();
        if (this == ACT_1961) {
            for (String s : form == FormType.Q24 ? List.of("192")
                    : List.of("194A", "194C", "194H", "194I", "194J", "194O", "194Q")) {
                out.put(s, "");
            }
            return out;
        }
        PAYMENT_CODES.forEach((code, what) -> {
            if (FORM_138_CODES.contains(code) == (form == FormType.Q24)) {
                out.put(code, what);
            }
        });
        return out;
    }

    /** What is wrong with a row's section or code under this Act, or null when nothing is. */
    Finding checkSection(String rowId, String entered, FormType form) {
        if (this == ACT_1961) {
            boolean code = FOUR_DIGIT_CODE.matcher(entered).matches();
            return !code && !NEW_SECTION.matcher(entered).matches() ? null
                    : Finding.blocker(rowId, (code ? entered + " is a payment code. Codes apply"
                    : "s." + entered + " is a section of the 2025 Act, which applies") + " to amounts paid or credited"
                    + " from 1 April 2026; before that, Form " + form.name(this) + " takes the section of the 1961 Act.");
        }
        if (PAYMENT_CODES.containsKey(entered)) {
            return FORM_138_CODES.contains(entered) == (form == FormType.Q24) ? null
                    : Finding.blocker(rowId, entered + " (" + PAYMENT_CODES.get(entered) + ") is not a code for Form "
                    + form.name(this) + ". " + (form == FormType.Q24 ? "That form lists 1001, 1002, 1003 and 1032 only."
                    : "It belongs on Form " + FormType.Q24.name(this) + ".") + " Edit the row.");
        }
        if (OLD_SECTION.matcher(entered).matches()) {
            String codes = CODES_FOR_SECTION.get(entered.replaceFirst("\\(.*", "").trim());
            return Finding.blocker(rowId, "s." + entered + " is a section of the 1961 Act. For amounts paid or credited"
                    + " from 1 April 2026, Form " + form.name(this) + " takes a payment code: "
                    + (codes == null ? "look it up in the form's notes" : codes) + ". Edit the row.");
        }
        return Finding.warning(rowId, "\"" + entered + "\" is not in this tool's list of payment codes for Form "
                + form.name(this) + ". Check it against the notes to the form.");
    }
}
