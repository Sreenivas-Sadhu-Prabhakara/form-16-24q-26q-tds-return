package openmsme.tds.domain;

/**
 * Something the statement or the certificate needs looking at. A
 * {@code BLOCKER} is something that would be a short payment, a mismatch or a
 * validation failure if the statement went out as it stands; a {@code WARNING}
 * costs money or a notice but does not stop the file.
 *
 * @param where the id of the deduction row or challan it is about, or "" for the statement as a whole
 */
public record Finding(Severity severity, String where, String message) {

    public enum Severity {
        BLOCKER, WARNING
    }

    public static Finding blocker(String where, String message) {
        return new Finding(Severity.BLOCKER, where, message);
    }

    public static Finding warning(String where, String message) {
        return new Finding(Severity.WARNING, where, message);
    }
}
