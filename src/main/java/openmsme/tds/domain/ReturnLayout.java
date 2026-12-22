package openmsme.tds.domain;

import java.util.List;

/**
 * <h2>Every field layout this tool emits lives in this one file.</h2>
 *
 * <p><strong>These layouts are this tool's own.</strong> They are a working
 * paper — a worksheet you read, check and key into the utility you actually
 * file with. They are <em>not</em> the file format of the Return Preparation
 * Utility, the File Validation Utility, or anything published by NSDL/Protean
 * or the Income Tax Department, and the printable certificate is not the
 * notified Form 16 or Form 130 layout either. This tool does not know those formats and
 * does not claim to; nothing it writes can be uploaded anywhere.
 *
 * <p>Keeping all of it here means that when a column has to change, one file
 * changes.
 *
 * <h3>What this tool emits</h3>
 * <ul>
 *   <li>{@link #worksheetCsv} — one CSV with three kinds of record, each tagged
 *       in the first column: {@code STATEMENT} (one header row), {@code CHALLAN}
 *       (one per challan, with what is allocated against it) and {@code ROW}
 *       (one per deductee row, with its challan, lateness and interest).</li>
 *   <li>{@link #form16Html} — the salary certificate's computation and this tool's own
 *       quarterly summary, each employee starting on a new page.</li>
 * </ul>
 *
 * <p>Column names follow the Act of the quarter: a statement from April 2026 has
 * {@code tax_year}, {@code payment_code_as_entered} and the s.398 and s.427
 * columns where an earlier one has {@code financial_year},
 * {@code section_as_entered}, s.201(1A) and s.234E. The order does not change.
 */
public final class ReturnLayout {

    /** Said on the worksheet, on the certificate, and in this class's own documentation. */
    public static final String DISCLAIMER =
            "This is a working paper in this tool's own layout, not a file format published by NSDL/Protean or"
            + " the Income Tax Department. Check every figure and key it into the utility you file with.";

    private ReturnLayout() {
    }

    // ---------- the worksheet ----------

    public static String worksheetCsv(Statement st) {
        boolean old = st.quarter().law() == TdsLaw.ACT_1961;
        String formName = st.form().name(st.quarter().law());
        StringBuilder b = new StringBuilder(4096);
        b.append("record_type,field,value\r\n");
        b.append("NOTE,layout,").append(cell(DISCLAIMER)).append("\r\n");
        b.append("\r\n");

        b.append("record_type,deductor_name,deductor_tan,deductor_pan,form,quarter,")
                .append(old ? "financial_year," : "tax_year,")
                .append("quarter_from,quarter_to,statement_due,filed_on,compiled_on,rows,")
                .append("amount_paid,tds,surcharge,cess,total_deducted,challan_tax_surcharge_cess,")
                .append("challan_interest,challan_fee,")
                .append(old ? "interest_due_201_1a,fee_due_234e," : "interest_due_398,fee_due_427,")
                .append("blockers,warnings\r\n");
        Statement.Totals t = st.totals();
        b.append("STATEMENT,")
                .append(cell(st.deductor().name())).append(',')
                .append(cell(st.deductor().tan())).append(',')
                .append(cell(st.deductor().pan())).append(',')
                .append(formName).append(',')
                .append("Q").append(st.quarter().number()).append(',')
                .append(cell(st.quarter().financialYear())).append(',')
                .append(st.quarter().firstDay()).append(',')
                .append(st.quarter().lastDay()).append(',')
                .append(st.due()).append(',')
                .append(st.filedOn() == null ? "" : st.filedOn()).append(',')
                .append(st.compiledOn()).append(',')
                .append(st.rows().size()).append(',')
                .append(Money.plain(t.amountPaid())).append(',')
                .append(Money.plain(t.tds())).append(',')
                .append(Money.plain(t.surcharge())).append(',')
                .append(Money.plain(t.cess())).append(',')
                .append(Money.plain(t.deducted())).append(',')
                .append(Money.plain(t.challanDeductionPart())).append(',')
                .append(Money.plain(t.challanInterest())).append(',')
                .append(Money.plain(t.challanFee())).append(',')
                .append(Money.plain(t.interestDue())).append(',')
                .append(Money.plain(t.feeDue())).append(',')
                .append(st.count(Finding.Severity.BLOCKER)).append(',')
                .append(st.count(Finding.Severity.WARNING)).append("\r\n");
        b.append("\r\n");

        b.append("record_type,challan_id,form,bsr_code,challan_serial,deposit_date,tds,surcharge,cess,")
                .append("interest,fee,others,challan_total,rows_allocated,allocated_tax_surcharge_cess,")
                .append("unallocated_balance,note\r\n");
        for (Statement.ChallanLine line : st.challans()) {
            Challan c = line.challan();
            b.append("CHALLAN,")
                    .append(cell(c.id())).append(',')
                    .append(c.form().name(st.quarter().law())).append(',')
                    .append(cell(c.bsrCode())).append(',')
                    .append(cell(c.serial())).append(',')
                    .append(c.depositDate()).append(',')
                    .append(Money.plain(c.tds())).append(',')
                    .append(Money.plain(c.surcharge())).append(',')
                    .append(Money.plain(c.cess())).append(',')
                    .append(Money.plain(c.interest())).append(',')
                    .append(Money.plain(c.fee())).append(',')
                    .append(Money.plain(c.others())).append(',')
                    .append(Money.plain(c.total())).append(',')
                    .append(line.rowCount()).append(',')
                    .append(Money.plain(line.allocated())).append(',')
                    .append(Money.plain(line.balance())).append(',')
                    .append(cell(c.note())).append("\r\n");
        }
        b.append("\r\n");

        b.append("record_type,row_id,form,quarter,deductee_pan,deductee_name,pan_status,")
                .append(old ? "section_as_entered," : "payment_code_as_entered,")
                .append("amount_paid,tds,surcharge,cess,total_deducted,effective_rate_pct,")
                .append("date_paid_or_credited,date_of_deduction,deposit_due_date,challan_id,challan_bsr,")
                .append("challan_serial,challan_deposit_date,days_late,")
                .append(old ? "interest_201_1a_i,interest_201_1a_ii," : "interest_398_late_deduction,interest_398_late_deposit,")
                .append("note\r\n");
        for (Statement.Row r : st.rows()) {
            Deduction d = r.deduction();
            b.append("ROW,")
                    .append(cell(d.id())).append(',')
                    .append(formName).append(',')
                    .append("Q").append(st.quarter().number()).append(',')
                    .append(cell(d.pan())).append(',')
                    .append(cell(r.name())).append(',')
                    .append(cell(Pan.status(d.pan()))).append(',')
                    .append(cell(d.section())).append(',')
                    .append(Money.plain(d.amountPaid())).append(',')
                    .append(Money.plain(d.tds())).append(',')
                    .append(Money.plain(d.surcharge())).append(',')
                    .append(Money.plain(d.cess())).append(',')
                    .append(Money.plain(d.deducted())).append(',')
                    .append(d.effectiveRateBps() < 0 ? "" : Money.plain(d.effectiveRateBps())).append(',')
                    .append(d.creditDate()).append(',')
                    .append(d.deductionDate()).append(',')
                    .append(r.depositDue()).append(',')
                    .append(r.challan() == null ? "" : cell(r.challan().id())).append(',')
                    .append(r.challan() == null ? "" : cell(r.challan().bsrCode())).append(',')
                    .append(r.challan() == null ? "" : cell(r.challan().serial())).append(',')
                    .append(r.challan() == null ? "" : r.challan().depositDate().toString()).append(',')
                    .append(r.daysLate()).append(',')
                    .append(Money.plain(r.lateDeductionInterest())).append(',')
                    .append(Money.plain(r.lateDepositInterest())).append(',')
                    .append(cell(d.note())).append("\r\n");
        }
        if (!st.findings().isEmpty()) {
            b.append("\r\n").append("record_type,severity,about,message\r\n");
            for (Finding f : st.findings()) {
                b.append("FINDING,").append(f.severity().name().toLowerCase()).append(',')
                        .append(cell(f.where())).append(',').append(cell(f.message())).append("\r\n");
            }
        }
        return b.toString();
    }

    // ---------- the printable certificate working ----------

    public static String form16Html(List<Form16> certificates) {
        StringBuilder b = new StringBuilder(8192);
        String title = (certificates.isEmpty() ? "Form 130 (Form 16)" : partName(certificates.get(0).law()))
                + " · " + (certificates.size() == 1 ? esc(certificates.get(0).name())
                : certificates.size() + " employees");
        b.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'self'; ")
                .append("style-src 'self'; script-src 'self'\">\n")
                .append("<title>").append(title).append("</title>\n")
                .append("<link rel=\"stylesheet\" href=\"/assets/style.css\">\n")
                .append("<link rel=\"stylesheet\" href=\"/assets/accent.css\">\n")
                .append("<link rel=\"stylesheet\" href=\"/assets/app.css\">\n")
                .append("</head>\n<body class=\"sheet\">\n<main class=\"wrap\">\n");
        if (certificates.isEmpty()) {
            b.append("<p>No employee has salary detail recorded for that year.</p>\n");
        }
        for (int i = 0; i < certificates.size(); i++) {
            sheet(b, certificates.get(i), i < certificates.size() - 1);
        }
        b.append("</main>\n</body>\n</html>\n");
        return b.toString();
    }

    /** "Form 16 Part B" up to FY 2025-26, "Form 130 Part C" from tax year 2026-27. */
    static String partName(TdsLaw law) {
        return law.cite("Form 16") + " " + law.cite("Part B");
    }

    private static void sheet(StringBuilder b, Form16 f, boolean pageBreak) {
        TdsLaw law = f.law();
        b.append("<section class=\"page").append(pageBreak ? " brk" : "").append("\">\n");
        b.append("<h1>").append(law.cite("Part B")).append(" — details of salary paid and tax deducted</h1>\n")
                .append("<p class=\"legend\">Annexure to the certificate in ").append(law.cite("Form 16"))
                .append(" under s.").append(law.cite("203")).append(" of the ").append(law.title())
                .append(" read with ").append(law.cite("rule 31")).append(", for tax deducted from salary under s.")
                .append(law.cite("192")).append(", for ")
                .append(esc(f.financialYear() + f.assessmentYearNote())).append(".</p>\n");

        b.append("<table class=\"meta\">\n");
        meta(b, "Employer", f.deductor().name());
        meta(b, "TAN of the employer", f.deductor().tan());
        meta(b, "PAN of the employer", f.deductor().pan());
        meta(b, "Address", f.deductor().address());
        meta(b, "Employee", f.name());
        meta(b, "PAN of the employee", f.pan());
        meta(b, law == TdsLaw.ACT_1961 ? "Financial year" : "Year", f.financialYear() + f.assessmentYearNote());
        meta(b, "Regime applied", (f.detail().regime() == Regime.NEW ? "New regime: " : "") + f.detail().regime().label(law));
        meta(b, "Certificate due by", f.due() + " (" + law.cite("rule 31") + ")");
        meta(b, "Worked out on", String.valueOf(f.compiledOn()));
        b.append("</table>\n");

        b.append("<table class=\"index\">\n<thead><tr><th>#</th><th>Particulars</th><th class=\"num\">Amount (₹)</th>")
                .append("</tr></thead>\n<tbody>\n");
        for (Form16.Line line : f.lines()) {
            boolean head = line.number().isEmpty() || line.level() == 0 && line.number().length() <= 2
                    && line.amount() == 0 && !line.emphasis();
            b.append("<tr class=\"").append(line.emphasis() ? "tot" : (line.level() == 1 ? "sub" : ""))
                    .append("\"><td>").append(esc(line.number())).append("</td><td>").append(esc(line.label()));
            if (!line.note().isEmpty()) {
                b.append("<br><small>").append(esc(line.note())).append("</small>");
            }
            b.append("</td><td class=\"num\">").append(head ? "" : Money.rupees(line.amount()))
                    .append("</td></tr>\n");
        }
        b.append("</tbody>\n</table>\n");

        b.append("<h2>Tax deducted, quarter by quarter</h2>\n")
                .append("<p class=\"legend\">From this tool's own register. The quarterly summary, ").append(law.cite("Part A"))
                .append(" of ").append(law.cite("Form 16")).append(", is generated by TRACES from the accepted")
                .append(" statements — check these figures against the certificate you download.</p>\n")
                .append("<table class=\"index\">\n<thead><tr><th>Quarter</th><th class=\"num\">Deducted (₹)</th>")
                .append("<th class=\"num\">Under a challan (₹)</th><th>Reconciled</th></tr></thead>\n<tbody>\n");
        for (Form16.QuarterLine q : f.quarters()) {
            b.append("<tr><td>Q").append(q.quarter().number()).append("</td><td class=\"num\">")
                    .append(Money.rupees(q.deducted())).append("</td><td class=\"num\">")
                    .append(Money.rupees(q.depositedUnderChallans())).append("</td><td>")
                    .append(q.deducted() == 0 ? "—" : (q.reconciled() ? "yes" : "NO")).append("</td></tr>\n");
        }
        b.append("<tr class=\"tot\"><td>Total</td><td class=\"num\">").append(Money.rupees(f.taxDeducted()))
                .append("</td><td class=\"num\"></td><td></td></tr>\n</tbody>\n</table>\n");

        if (!f.findings().isEmpty()) {
            b.append("<h2>Before you issue this</h2>\n<ul class=\"findings\">\n");
            for (Finding x : f.findings()) {
                b.append("<li class=\"").append(x.severity() == Finding.Severity.BLOCKER ? "bad" : "warn")
                        .append("\"><strong>").append(x.severity().name().toLowerCase()).append("</strong> ")
                        .append(esc(x.message())).append("</li>\n");
            }
            b.append("</ul>\n");
        }

        b.append("<p class=\"legend\">").append(esc(DISCLAIMER))
                .append(" Rates, slabs, limits and due dates are the editable parameters of this tool — verify")
                .append(" them against the Finance Act for the year certified and the utility you file with.")
                .append(" Prepared with TDS Return Prep (Open MSME).</p>\n")
                .append("</section>\n");
    }

    private static void meta(StringBuilder b, String k, String v) {
        b.append("<tr><th>").append(esc(k)).append("</th><td>").append(esc(v)).append("</td></tr>\n");
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(ch);
            }
        }
        return b.toString();
    }

    /** Quotes when needed, and defuses a leading = + - @ so a spreadsheet does not run it as a formula. */
    static String cell(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        String v = "=+-@".indexOf(s.charAt(0)) >= 0 ? "'" + s : s;
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
