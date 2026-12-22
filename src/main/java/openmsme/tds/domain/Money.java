package openmsme.tds.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Money is a {@code long} count of paise everywhere in this tool. Nothing is
 * ever held in a binary floating-point type, so ₹1,234.56 is exactly 123456 and
 * a reconciliation that balances on paper balances here too.
 */
public final class Money {

    /** ₹99,99,99,99,999.99 — far above any MSME statement, and safe from overflow when summed. */
    private static final long MAX = 999_999_999_999_99L;

    private Money() {
    }

    /** Parses rupees as typed ("1234.5", "1,234.50", "₹1234") into paise. Blank is zero. */
    public static long parse(String text) {
        if (text == null) {
            return 0L;
        }
        String s = text.replace(",", "").replace("₹", "").replace("Rs.", "").replace("Rs", "").trim();
        if (s.isEmpty()) {
            return 0L;
        }
        try {
            BigDecimal rupees = new BigDecimal(s);
            BigDecimal paise = rupees.movePointRight(2);
            if (paise.stripTrailingZeros().scale() > 0) {
                throw new IllegalArgumentException("amount " + text + " is finer than a paisa");
            }
            long v = paise.longValueExact();
            if (v < 0) {
                throw new IllegalArgumentException("amount " + text + " is negative");
            }
            if (v > MAX) {
                throw new IllegalArgumentException("amount " + text + " is implausibly large");
            }
            return v;
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("amount " + text + " is not a number of rupees");
        }
    }

    /** "123456" paise as "1234.56" — two decimals, no grouping, for CSV and the API. */
    public static String plain(long paise) {
        return BigDecimal.valueOf(paise, 2).toPlainString();
    }

    /** "1,234.56" — Indian grouping (last three, then pairs), for printed sheets. */
    public static String rupees(long paise) {
        String s = plain(Math.abs(paise));
        int dot = s.indexOf('.');
        String whole = s.substring(0, dot);
        String frac = s.substring(dot);
        StringBuilder b = new StringBuilder();
        int n = whole.length();
        if (n <= 3) {
            b.append(whole);
        } else {
            b.append(whole, 0, n - 3);
            // Indian grouping: thousands, then every two digits.
            for (int i = b.length() - 2; i > 0; i -= 2) {
                b.insert(i, ',');
            }
            b.append(',').append(whole, n - 3, n);
        }
        return (paise < 0 ? "-" : "") + b + frac;
    }

    /** A share in basis points (100 bps = 1%), rounded half up to the paisa. */
    public static long bps(long paise, long basisPoints) {
        return BigDecimal.valueOf(paise).multiply(BigDecimal.valueOf(basisPoints))
                .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Drops the paise, then rounds to the nearest {@code step} rupees, half up — s.288A (now s.516), ₹10. */
    public static long roundToRupees(long paise, int step) {
        long rupees = paise / 100;
        return (rupees + step / 2) / step * step * 100;
    }

    /** Adds, refusing a total that cannot be money. */
    public static long sum(long... parts) {
        long total = 0;
        for (long p : parts) {
            total += p;
        }
        if (total < 0 || total > MAX) {
            throw new IllegalArgumentException("the amounts add up to something implausible");
        }
        return total;
    }
}
