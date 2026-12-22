package openmsme.tds.domain;

/** Which set of slabs and deductions the employee's tax is worked out under. */
public enum Regime {
    /** The slabs and Chapter VI-A deductions outside s.115BAC. */
    OLD,
    /** The concessional slabs under s.115BAC of the 1961 Act, s.202 of the 2025 Act. */
    NEW;

    public String label(TdsLaw law) {
        return this == OLD ? "Old regime (with " + law.cite("Chapter VI-A") + " deductions)"
                : "s." + law.cite("115BAC") + " regime";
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
