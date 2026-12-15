package openmsme.tds.domain;

/**
 * A Permanent Account Number: five letters, four digits, one letter. The fourth
 * letter is the holder's status (P individual, C company, F firm, H HUF,
 * A association of persons, T trust, B body of individuals, L local authority,
 * J artificial juridical person, G government) and the fifth is the first
 * letter of the surname or entity name.
 *
 * <p>Only the <em>structure</em> is checked. Whether a PAN exists, is active or
 * belongs to the person named is something only the department can say, so the
 * tool never claims it does.
 */
public final class Pan {

    private Pan() {
    }

    public static boolean valid(String pan) {
        if (pan == null || pan.length() != 10) {
            return false;
        }
        String s = pan.toUpperCase();
        for (int i = 0; i < 5; i++) {
            if (s.charAt(i) < 'A' || s.charAt(i) > 'Z') {
                return false;
            }
        }
        for (int i = 5; i < 9; i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return s.charAt(9) >= 'A' && s.charAt(9) <= 'Z';
    }

    /** Upper-cased and trimmed; the form the register stores. */
    public static String normalise(String pan) {
        return pan == null ? "" : pan.trim().toUpperCase().replace(" ", "");
    }

    /** The holder status the fourth letter stands for, or "" when unknown. */
    public static String status(String pan) {
        if (!valid(pan)) {
            return "";
        }
        return switch (normalise(pan).charAt(3)) {
            case 'P' -> "individual";
            case 'C' -> "company";
            case 'F' -> "firm";
            case 'H' -> "Hindu undivided family";
            case 'A' -> "association of persons";
            case 'T' -> "trust";
            case 'B' -> "body of individuals";
            case 'L' -> "local authority";
            case 'J' -> "artificial juridical person";
            case 'G' -> "government";
            default -> "";
        };
    }
}
