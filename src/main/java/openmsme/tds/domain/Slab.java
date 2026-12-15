package openmsme.tds.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * One income slab: everything up to {@code upToPaise} is taxed at
 * {@code rateBps} basis points, and {@code upToPaise == 0} means the top slab
 * with no ceiling.
 *
 * <p>A slab table is written as {@code "250000:0, 500000:5, 1000000:20, 0:30"} —
 * ceiling in rupees, rate in per cent — so the whole table is one editable
 * field. The figures that ship with the tool are a starting point to be checked
 * against the Finance Act for the year being certified, never an authority.
 */
public record Slab(long upToPaise, int rateBps) {

    public Slab {
        if (upToPaise < 0) {
            throw new IllegalArgumentException("a slab ceiling cannot be negative");
        }
        if (rateBps < 0 || rateBps > 10_000) {
            throw new IllegalArgumentException("a slab rate must be between 0 and 100 per cent");
        }
    }

    public static List<Slab> parseTable(String text) {
        List<Slab> slabs = new ArrayList<>();
        for (String part : (text == null ? "" : text).split("[,\n]")) {
            String s = part.trim();
            if (s.isEmpty()) {
                continue;
            }
            int colon = s.indexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("a slab must look like 500000:5, not " + s);
            }
            long upTo = Money.parse(s.substring(0, colon));
            String rate = s.substring(colon + 1).trim().replace("%", "");
            try {
                slabs.add(new Slab(upTo, new BigDecimal(rate).movePointRight(2).intValueExact()));
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException("the slab rate " + rate + " is not a percentage");
            }
        }
        if (slabs.isEmpty()) {
            throw new IllegalArgumentException("a slab table needs at least one slab");
        }
        for (int i = 0; i < slabs.size(); i++) {
            boolean last = i == slabs.size() - 1;
            if (slabs.get(i).upToPaise() == 0 && !last) {
                throw new IllegalArgumentException("only the last slab may be open-ended (0)");
            }
            if (!last && slabs.get(i).upToPaise() >= slabs.get(i + 1).upToPaise()
                    && slabs.get(i + 1).upToPaise() != 0) {
                throw new IllegalArgumentException("slab ceilings must increase");
            }
        }
        if (slabs.get(slabs.size() - 1).upToPaise() != 0) {
            throw new IllegalArgumentException("the last slab must be open-ended, written as 0:<rate>");
        }
        return List.copyOf(slabs);
    }

    public static String formatTable(List<Slab> slabs) {
        StringBuilder b = new StringBuilder();
        for (Slab s : slabs) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(s.upToPaise() == 0 ? "0" : Money.plain(s.upToPaise()).replace(".00", ""))
                    .append(':').append(BigDecimal.valueOf(s.rateBps(), 2).stripTrailingZeros().toPlainString());
        }
        return b.toString();
    }

    /** Tax on an income, slab by slab. Pure arithmetic over the table as given. */
    public static long taxOn(long incomePaise, List<Slab> slabs) {
        long tax = 0;
        long floor = 0;
        for (Slab s : slabs) {
            long ceiling = s.upToPaise() == 0 ? incomePaise : Math.min(s.upToPaise(), incomePaise);
            if (ceiling > floor) {
                tax += Money.bps(ceiling - floor, s.rateBps());
            }
            if (s.upToPaise() != 0 && incomePaise <= s.upToPaise()) {
                break;
            }
            floor = Math.max(floor, s.upToPaise());
        }
        return tax;
    }
}
