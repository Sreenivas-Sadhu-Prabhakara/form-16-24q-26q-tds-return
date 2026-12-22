# Form 16 & 24Q/26Q TDS Return Prep

A free, local tool for small firms' accountants and payroll processors: keep the salary and vendor **TDS deduction register** and the **challans** you have paid, **reconcile the two challan by challan** before the statement goes out, see the **interest and late fee** your own figures imply, and work out the **salary certificate computation** for every employee.

Tax deducted from **1 April 2026** is reported under the Income-tax Act, 2025: **Form 138** (was 24Q), **Form 140** (was 26Q) and **Form 130** (was 16). Quarters up to January-March 2026, and corrections to them, stay on 24Q, 26Q and 16 under the 1961 Act. The tool does both and picks by the date.

Part of [Open MSME](https://sreenivas-sadhu-prabhakara.github.io/openmsme/) — open-source tools for micro and small businesses in India and the Philippines. Explainer: <https://sreenivas-sadhu-prabhakara.github.io/form-16-24q-26q-tds-return/>

> **This is a working paper, not a filing utility.** It does not write the file the Return Preparation Utility or the File Validation Utility reads, and the certificate it prints is **not** the notified Form 130 or Form 16 layout. Everything it exports is in **this tool's own layout**, labelled as such on the output itself, and all of that layout lives in one source file ([`ReturnLayout.java`](src/main/java/openmsme/tds/domain/ReturnLayout.java)) so a correction touches one place. It picks no section, payment code or rate. Every rate, slab, cap and due date is a parameter you edit and **must verify against the current FVU/RPU** and the Finance Act for the year you are working on.

## What it does

- **Keeps the register.** One row per payment or credit: deductee (by PAN), the section or payment code you are deducting under, amount paid, tax/surcharge/cess deducted, date paid or credited, date of deduction, and the challan it sits under. Employees go in **Form 138** (24Q before April 2026), vendors in **Form 140** (26Q before). A quarter's statement is the rows whose tax was deducted in that quarter, with one exception: an amount paid or credited by 31 March 2026 and deducted later goes in the January-March 2026 statement, on 24Q or 26Q, because the 1961 Act still applies to it. For salary the date that counts is the date it was **paid**, not the date it was credited.
- **Reconciles the challans.** Rows allocated to a challan must not add up to more than the tax, surcharge and cess in it. Rows in every statement count, so the same money cannot be used twice. When they do add up to more, the tool names the challan and the exact shortfall and refuses to call the statement ready — that is the short payment a demand is raised for. An unallocated challan balance is a warning; a row under no challan is a blocker.
- **Computes the interest and the fee your figures imply.** Per row, for late deduction and for late deposit (s.398, formerly s.201(1A)); then compares the total against the interest actually in this quarter's challans and blocks on the difference. If the statement is late, the late fee (s.427, formerly s.234E) against the due date, and how much of it is not yet in a challan.
- **Catches what will not validate.** A PAN or TAN that is not even the right structure, a challan deposited before tax was deducted, a BSR code that is not seven digits, a missing challan serial, a payment with nothing deducted, a salary row filed under the wrong form, an old section number on a payment from 1 April 2026 (or a payment code or a 2025 Act section on an earlier one), a salary code on Form 140 or any code but 1001, 1002, 1003 and 1032 on Form 138, and (in the fourth-quarter salary statement) an employee with no salary detail on file.
- **Works out the salary certificate.** Part C of Form 130, or Part B of Form 16 for FY 2025-26 and earlier. Gross salary → exemptions → standard deduction and tax on employment → other income → house-property loss → Chapter VIII (was VI-A) deductions → total income → slabs of that year → rebate, with marginal relief → surcharge → cess → arrears relief → net tax, against the tax actually deducted from the salary rows. The shortfall still to be deducted is the last line. A house-property loss and tax on employment are taken off under the old regime only. Every employee prints in one job, each starting on a new page.
- **Exports a worksheet.** One CSV per statement, with `STATEMENT`, `CHALLAN`, `ROW` and `FINDING` records tagged in the first column, to read, check and key into the utility you file with. Column names follow the Act of the quarter: `tax_year`, `payment_code_as_entered`, `interest_due_398` and `fee_due_427` from April 2026; `financial_year`, `section_as_entered`, `interest_due_201_1a` and `fee_due_234e` before. The order is the same.

## Who it's for

The accountant or payroll processor at a small firm in India who prepares the salary and non-salary TDS statements every quarter, issues the salary certificate in June, and keys the result into the Return Preparation Utility. This is for the checking that happens before that keying.

## The named rules it implements

Every figure below is an **editable parameter**, pre-filled only as a starting point.

The 2025 Act applies where the **earlier of credit or payment** is on or after 1 April 2026 ([Income Tax Department FAQ][sw]). An amount credited or paid by 31 March 2026 is reported on the old form even when tax is deducted later, and the last quarter the old forms cover is January-March 2026 ([TaxGuru, forms guide][tgf]); no official page read here says so in terms, so check that your utility accepts the date of deduction. Rates, limits and due dates were carried over; names and numbers changed. All of them sit in [`TdsLaw.java`](src/main/java/openmsme/tds/domain/TdsLaw.java) (names, sections, payment codes) and [`Params.java`](src/main/java/openmsme/tds/domain/Params.java) (figures). Sources read on 22 December 2026.

| From 1 April 2026 (2025 Act) | Before (1961 Act) | What the tool does with it | Source |
| --- | --- | --- | --- |
| s.392, Form 138, codes 1001-1003 and 1032 | s.192, Form 24Q | Employee rows, placed by the date salary was **paid** ([department FAQ][sw], questions 19 and 20); a shortfall against the year's liability is flagged as tax the employer still has to deduct | [Form 138][f138], [Taxmann][tm] |
| s.393, Form 140, four-digit payment codes | ss.193-194T, Form 26Q | Vendor rows. An old section on a new payment blocks the statement and the message names the code (194C is now 1023 or 1024) | [Tally][tally], [Razorpay][rzp] |
| s.397(3)(b), rule 219 | s.200(3), rule 31A | Statements due 31 July, 31 October, 31 January, 31 May; editable | [Form 138][f138], [Taxmann][tm] |
| rule 218 | rule 30 | Deposit due by the 7th of the following month, 30 April for March; editable | [TaxGuru][tg218] |
| s.398 | s.201(1A) | 1% a month or part, from credit or payment to deduction; 1.5% a month or part, from the **date of deduction** to deposit, once the due date is missed | [s.398][s398] |
| s.427 | s.234E | ₹200 a day for a late statement, **capped at the tax deductible in it** | [s.427][s427] |
| s.395, rule 215, Form 130 Part C | s.203, rule 31, Form 16 Part B | The computation, due 15 June | [Taxmann][tm], [forms checklist][wt], [Business Today][bt] |
| s.19(1) | s.16(ia) / (iii) | Standard deduction: the lower of the limit and the salary itself. Tax on employment: old regime only | [s.19][s19], [s.202][s202] |
| — | s.16(ii) | Entertainment allowance: old regime, up to FY 2025-26. The table in s.19(1) has no such deduction | [s.19][s19], [CBDT Circular 3/2025][c3] |
| s.109(1)(b) | s.71(3A) | The house-property loss set off against salary is capped at ₹2,00,000: old regime only | [s.109][s109], [s.202][s202] |
| s.202(2) | s.115BAC(2) | New regime: no tax on employment, no entertainment allowance and no house-property loss against salary. What you enter for them is left out, and the line says so | [s.202][s202], [Taxmann][tm]; before April 2026 [CBDT Circular 3/2025][c3] |
| s.123, s.124(3) | s.80CCE, s.80CCD(1B) | The 80C family and the additional NPS deduction are capped, and the capping is shown on the line | [section table][map], [s.124][s124] |
| s.202 | s.115BAC | New-regime slabs **by the year of the salary**: FY 2025-26 onward 4/8/12/16/20/24 lakh; FY 2024-25 3/7/10/12/15 lakh | FY 2025-26: [Income Tax Department][itd], [s.202][s202]. FY 2024-25: [CBDT Circular 3/2025][c3] of 20 February 2025, and the [department's page as it stood in February 2025][arch] |
| s.156 | s.87A | New-regime rebate: ₹60,000 up to ₹12,00,000 for FY 2025-26 onward; ₹25,000 up to ₹7,00,000 for FY 2024-25. Old regime: ₹12,500 up to ₹5,00,000 | [Income Tax Department][itd], [department FAQ][faq] |
| s.156(2)(b) | s.87A, first proviso (b) | **Marginal relief**, new regime only: just above the ceiling the tax is held to the income over it (total income ₹12,10,000: ₹10,000 before cess, not ₹61,500) | [s.156][s156], [department FAQ][faq] |
| s.516 | s.288A | Paise are dropped and total income is rounded to the **nearest** ₹10, ₹5 going up | [s.516][s516] |
| s.397(2) | s.206AA | Higher rate without a PAN: **not applied by this tool** | [s.397][s397] |
| — | — | PAN and TAN structure: five letters, four digits, one letter; four letters, five digits, one letter. Structure only | — |
| — | — | This tool's own rule, labelled as such: "a month or part of a month" is counted as **calendar months touched**, so deducted 5 January and deposited 10 February is two months | — |

[f138]: https://tinpan.proteantech.in/downloads/e-tds/FN%20138-24Q.pdf
[tm]: https://www.taxmann.com/post/blog/tds-on-salary-section-392-income-tax-act-2025
[tally]: https://help.tallysolutions.com/tds-nature-of-payment-income-tax-act/
[rzp]: https://razorpay.com/payroll/new-tds-tcs-section-codes-india-2026/
[map]: https://www.aaptaxlaw.com/income-tax-act-2025/income-tax-act-1961-vs-2025-section-mapping-old-to-new.html
[wt]: https://webtel.in/images/Webtel_Employee_IT_Forms_Checklist.pdf
[bt]: https://www.businesstoday.in/personal-finance/tax/story/what-is-form-130-the-successor-to-form-16-under-the-new-income-tax-act-2025-522899-2026-03-28
[itd]: https://www.incometax.gov.in/iec/foportal/help/individual-business-profession
[faq]: https://www.incometax.gov.in/iec/foportal/help/new-tax-vs-old-tax-regime-faqs
[sw]: https://www.incometax.gov.in/iec/foportal/help/all-topics/e-filing-services/tds-compliance
[tg218]: https://taxguru.in/income-tax/7-october-2026-tds-tcs-deposit-deadline-income-tax-act-2025-compliance-guide.html
[tgf]: https://taxguru.in/income-tax/quarterly-tds-tcs-statements-forms-138-140-144-143-rpu-fvu.html
[c3]: https://taxguru.in/income-tax/income-tax-tds-deduction-salaries-fy-2024-25.html
[arch]: https://web.archive.org/web/20250228113923/https://www.incometax.gov.in/iec/foportal/help/individual-business-profession
[s19]: https://www.aubsp.com/income-tax-act-2025-section-19
[s202]: https://www.aubsp.com/income-tax-act-2025-section-202
[s109]: https://www.aubsp.com/income-tax-act-2025-section-109
[s124]: https://www.aubsp.com/income-tax-act-2025-section-124
[s156]: https://www.aubsp.com/income-tax-act-2025-section-156
[s397]: https://www.aubsp.com/income-tax-act-2025-section-397
[s398]: https://www.aubsp.com/income-tax-act-2025-section-398
[s427]: https://www.aubsp.com/income-tax-act-2025-section-427
[s516]: https://www.aubsp.com/income-tax-act-2025-section-516

## If you used an earlier version

Your data file opens as before, and no saved figure changes by itself.

- Earlier versions saved the FY 2024-25 rebate (₹7,00,000 / ₹25,000) beside the FY 2025-26 slabs and used both for every year. The tool now lists the saved figures that are out of date and since when, and **Use the current figures** replaces them in one step. Until you do, new-regime certificates carry a blocker.
- **Check new-regime certificates you have already issued.** For FY 2025-26, and for salary so far in 2026-27, tax was overstated where total income is between ₹7,00,000 and about ₹12,70,000. For FY 2024-25 the slabs were the wrong year's, so the tax was wrong above ₹7,00,000.
- **Tax was understated for new-regime employees with a house-property loss or tax on employment.** Earlier versions took both off the income; the new regime allows neither. The figures you entered are kept and left out of the sum. Check certificates already issued.
- Rows from April 2026 saved with a section such as 194C are kept as typed and flagged, so you can enter the payment code.
- An amount paid or credited by 31 March 2026 but deducted later now shows in the January-March 2026 statement instead of April-June. If that statement has been filed, it needs a correction. For a salary row, first check that the date is the day salary was paid.
- Total income was rounded down to ₹10 and is now rounded to the nearest ₹10, so a certificate can differ by the tax on ₹10.

## Install and run

Java 21+ and Maven. No runtime dependencies — the JDK's built-in `com.sun.net.httpserver` only; JUnit 5 is test scope.

```sh
mvn -q package
java -jar target/form-16-24q-26q-tds-return.jar
# options
java -jar target/form-16-24q-26q-tds-return.jar -addr 127.0.0.1:8137 -data ~/tds.json
# tests
mvn -q test
```

Open <http://127.0.0.1:8080/>.

| Flag | Default | Meaning |
| --- | --- | --- |
| `-addr` | `127.0.0.1:8080` | Address to listen on (loopback only by default). |
| `-data` | `./form-16-24q-26q-tds-return-data.json` | The local data file. |

Data lives in that one JSON file, written atomically with owner-only permissions; a refused change is rolled back. Money is an integer count of **paise** throughout and travels as an exact decimal string, so ₹1,000.55 is never ₹1,000.5499999. **No outbound network calls of any kind** — no account, no telemetry, no connection to TRACES, the e-filing portal or any bank.

Layout: `src/main/java/openmsme/tds/domain` (pure rules, no I/O) · `src/main/java/openmsme/tds/app` (JSON, file store, HTTP server) · `src/main/resources/web` (UI) · `docs/` (GitHub Pages explainer). The emitted field layouts are confined to `domain/ReturnLayout.java`.

## Scope and accuracy

- It does **not** write an FVU or RPU file; nothing it exports can be uploaded anywhere. The statement still has to be prepared and validated in the utility you file with.
- It does **not** produce the quarterly summary in the certificate (Part B of Form 130, Part A of Form 16) — TRACES generates that from your accepted statements. The quarterly figures the tool prints come from your own register, to check against the certificate you download.
- It does not file, correct or revise a statement, does not read a conso file or justification report, and does not talk to any portal.
- **Forms 138 and 140 only (24Q and 26Q before April 2026)** — not payments to non-residents (formerly 27Q) or tax collected at source (Form 143, formerly 27EQ).
- New-regime certificates are worked out for **FY 2024-25 onward**; earlier years are blocked because their slabs are not in the tool. The rebate assumes a **resident** individual.
- **Old-regime slabs are those of someone under 60.** The tool does not ask the age. Above ₹5,00,000 of total income, tax is ₹2,500 less from the age of 60 and ₹12,500 less from 80, before cess ([department FAQ][faq]); the certificate says so on the tax line.
- It does not pick a section, a payment code or a rate, does not apply the higher rate for a missing PAN (s.397(2), formerly s.206AA; see the Open MSME [TDS section & rate picker](https://sreenivas-sadhu-prabhakara.github.io/tds-section-rate-picker-pan-206ab/)), does not check that the code you enter fits the payment, does not model lower-deduction certificates or their remark codes, and does not compute surcharge or the marginal relief on surcharge — enter the surcharge if it applies.
- It checks the **structure** of a PAN and a TAN only. Whether one exists, is active, or belongs to the person named is something only the department can say.
- Chapter VIII (formerly VI-A) sub-limits beyond the two ceilings above are not checked.
- **Every rate, slab, cap, ceiling and due date is a parameter you set.** What it ships with is a starting point, not an authority — verify each one against the current FVU/RPU and the Finance Act for the year you are certifying.
- One user on one machine; no multi-user locking beyond the single process. It knows only what you typed in. **Not tax advice.**

MIT licensed.
