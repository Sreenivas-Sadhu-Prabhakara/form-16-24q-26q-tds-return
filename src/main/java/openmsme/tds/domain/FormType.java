package openmsme.tds.domain;

/**
 * The two quarterly statements this tool prepares. Up to the January-March 2026
 * quarter they are Forms 24Q and 26Q (s.200(3) of the 1961 Act, rule 31A); from
 * April-June 2026 they are Forms 138 and 140 (s.397(3)(b) of the 2025 Act,
 * rule 219). The data file keeps the old numbers as keys, so files saved
 * earlier still open; {@link #name(TdsLaw)} is what a person is shown.
 */
public enum FormType {
    /** Salary. */
    Q24("24Q", "138"),
    /** Payments to residents other than salary. */
    Q26("26Q", "140");

    private final String code;
    private final String name2025;

    FormType(String code, String name2025) {
        this.code = code;
        this.name2025 = name2025;
    }

    /** The key used in the data file, the API and the filing record. Not for display. */
    public String code() {
        return code;
    }

    /** The number of the form under an Act. */
    public String name(TdsLaw law) {
        return law == TdsLaw.ACT_1961 ? code : name2025;
    }

    /** Both numbers, where no quarter is in view: "138 (24Q up to March 2026)". */
    public String bothNames() {
        return name2025 + " (" + code + " up to March 2026)";
    }

    public static FormType parse(String s) {
        String v = s == null ? "" : s.trim().toUpperCase().replace("FORM", "").trim();
        return switch (v) {
            case "24Q", "Q24", "24", "138" -> Q24;
            case "26Q", "Q26", "26", "140" -> Q26;
            default -> throw new IllegalArgumentException("form must be 138 or 140 (24Q or 26Q up to March 2026), not " + s);
        };
    }
}
