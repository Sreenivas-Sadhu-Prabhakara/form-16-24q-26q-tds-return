package openmsme.tds.domain;

/**
 * The two quarterly statements this tool prepares, filed under s.200(3) of the
 * Income-tax Act, 1961 read with rule 31A.
 */
public enum FormType {
    /** Form 24Q — tax deducted from salary under s.192. */
    Q24("24Q", "Salary (s.192)"),
    /** Form 26Q — tax deducted from payments to residents other than salary. */
    Q26("26Q", "Non-salary payments to residents");

    private final String code;
    private final String label;

    FormType(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static FormType parse(String s) {
        String v = s == null ? "" : s.trim().toUpperCase().replace("FORM", "").trim();
        return switch (v) {
            case "24Q", "Q24", "24" -> Q24;
            case "26Q", "Q26", "26" -> Q26;
            default -> throw new IllegalArgumentException("form must be 24Q or 26Q, not " + s);
        };
    }
}
