package openmsme.tds.domain;

/**
 * The firm filing the statement. The TAN is the deduction account number the
 * statement is filed under; only its structure is checked (four letters, five
 * digits, one letter).
 */
public record Deductor(String name, String tan, String pan, String address,
                       String responsiblePerson, String designation) {

    public Deductor {
        name = name == null ? "" : name.trim();
        tan = tan == null ? "" : tan.trim().toUpperCase();
        pan = Pan.normalise(pan);
        address = address == null ? "" : address.trim();
        responsiblePerson = responsiblePerson == null ? "" : responsiblePerson.trim();
        designation = designation == null ? "" : designation.trim();
    }

    public static Deductor empty() {
        return new Deductor("", "", "", "", "", "");
    }

    public static boolean validTan(String tan) {
        if (tan == null || tan.length() != 10) {
            return false;
        }
        String s = tan.toUpperCase();
        for (int i = 0; i < 4; i++) {
            if (s.charAt(i) < 'A' || s.charAt(i) > 'Z') {
                return false;
            }
        }
        for (int i = 4; i < 9; i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return s.charAt(9) >= 'A' && s.charAt(9) <= 'Z';
    }
}
