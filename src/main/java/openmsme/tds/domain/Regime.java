package openmsme.tds.domain;

/** Which set of slabs and deductions the employee's tax is worked out under. */
public enum Regime {
    /** The slabs and Chapter VI-A deductions outside s.115BAC. */
    OLD("Old regime (with Chapter VI-A deductions)"),
    /** The concessional slabs under s.115BAC of the Income-tax Act, 1961. */
    NEW("s.115BAC regime");

    private final String label;

    Regime(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Regime parse(String s) {
        String v = s == null ? "" : s.trim().toUpperCase();
        return switch (v) {
            case "OLD" -> OLD;
            case "NEW", "115BAC", "" -> NEW;
            default -> throw new IllegalArgumentException("regime must be OLD or NEW, not " + s);
        };
    }
}
