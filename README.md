# Form 16 & 24Q/26Q TDS Return Prep

A free, local tool for small firms' accountants and payroll processors: keep the salary and vendor **TDS deduction register** and the **challans** you have paid, **reconcile the two challan by challan** before the statement goes out, see the **s.201(1A) interest** and **s.234E fee** your own figures imply, and work out **Form 16 Part-B** for every employee.

Part of [Open MSME](https://sreenivas-sadhu-prabhakara.github.io/openmsme/) — open-source tools for micro and small businesses in India and the Philippines. Explainer: <https://sreenivas-sadhu-prabhakara.github.io/form-16-24q-26q-tds-return/>

> **This is a working paper, not a filing utility.** It does not write the file the Return Preparation Utility or the File Validation Utility reads, and the certificate it prints is **not** the notified Form 16 layout. Everything it exports is in **this tool's own layout**, labelled as such on the output itself, and all of that layout lives in one source file ([`ReturnLayout.java`](src/main/java/openmsme/tds/domain/ReturnLayout.java)) so a correction touches one place. It picks no section and no rate. Every rate, slab, cap and due date is a parameter you edit and **must verify against the current FVU/RPU** and the Finance Act for the year you are working on.

## What it does

- **Keeps the register.** One row per payment or credit: deductee (by PAN), the section you are deducting under, amount paid, tax/surcharge/cess deducted, date paid or credited, date of deduction, and the challan it sits under. Employees go in **Form 24Q** (s.192), vendors in **Form 26Q**. A quarter's statement is the rows whose tax was deducted in that quarter.
- **Reconciles the challans.** Rows allocated to a challan must not add up to more than the tax, surcharge and cess in it. When they do, the tool names the challan and the exact shortfall and refuses to call the statement ready — that is the short payment a demand is raised for. An unallocated challan balance is a warning; a row under no challan is a blocker.
- **Computes the interest and the fee your figures imply.** Per row, under s.201(1A)(i) for late deduction and s.201(1A)(ii) for late deposit; then compares the total against the interest actually in this quarter's challans and blocks on the difference. If the statement is late, the s.234E fee against the due date, and how much of it is not yet in a challan.
- **Catches what will not validate.** A PAN or TAN that is not even the right structure, a challan deposited before tax was deducted, a BSR code that is not seven digits, a missing challan serial, a payment with nothing deducted, a salary row filed under the wrong form, and (in Q4 of 24Q) an employee with no salary detail on file.
- **Works out Form 16 Part-B.** Gross salary → exemptions u/s 10 → deductions u/s 16 → other income u/s 192(2B) → house-property loss → Chapter VI-A → total income → slabs → s.87A rebate → surcharge → cess → relief u/s 89 → net tax, against the tax actually deducted from the 24Q rows. The shortfall still to be deducted is the last line. Every employee prints in one job, one page each.
- **Exports a worksheet.** One CSV per statement, with `STATEMENT`, `CHALLAN`, `ROW` and `FINDING` records tagged in the first column, to read, check and key into the utility you file with.

## Who it's for

The accountant or payroll processor at a small firm in India who prepares 24Q and 26Q every quarter, issues Form 16 in June, and keys the result into the Return Preparation Utility. This is for the checking that happens before that keying.

## The named rules it implements

Every figure below is an **editable parameter**, pre-filled only as a starting point.

| Rule (Income-tax Act, 1961 and its rules) | What the tool does with it |
| --- | --- |
| s.192 | Employee rows go in Form 24Q and end in a Form 16; a shortfall against the year's liability is flagged as tax the employer still has to deduct |
| s.200(3) with rule 31A | Form 24Q (salary) and 26Q (non-salary, residents) per quarter, with editable due dates |
| rule 30 | Deposit due date per row: the 7th of the following month, and a later date for March — both editable |
| s.201(1A)(i) | Interest a month or part of a month, from the date paid or credited to the date of deduction |
| s.201(1A)(ii) | Interest a month or part of a month, from the **date of deduction** to the date of deposit, once the due date is missed |
| s.234E | A fee per day of delay in filing, **capped at the tax deductible in that statement** (the cap is part of the section) |
| s.203 with rule 31 | The Part-B computation and the certificate's own due date |
| s.16(ia) / (ii) / (iii) | Standard deduction (the lower of the limit and the salary itself), entertainment allowance, tax on employment |
| s.71(3A) | The house-property loss set off against salary is capped |
| s.80CCE, s.80CCD(1B) | The 80C family and the additional NPS deduction are capped, and the capping is shown on the line |
| s.115BAC | Its own slabs, standard deduction and s.87A figures; whether Chapter VI-A beyond the employer's NPS contribution applies is itself a parameter |
| s.87A | The lower of the tax and the maximum rebate, where total income is within the ceiling |
| s.288A | Total income rounded **down** to a step you set — confirm the rounding your utility applies |
| PAN and TAN structure | Five letters, four digits, one letter; four letters, five digits, one letter. Structure only |
| This tool's own rule, labelled as such | "A month or part of a month" is counted as **calendar months touched**: deducted 5 January, deposited 10 February is two months |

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
- It does **not** produce **Part A** of Form 16 — TRACES generates and signs that from your accepted 24Q statements. The quarterly figures the tool prints come from your own register, to check against the Part A you download before merging the two.
- It does not file, correct or revise a statement, does not read a conso file or justification report, and does not talk to any portal.
- **Form 24Q and 26Q only** — not 27Q (non-residents) or 27EQ (tax collected at source).
- It does not pick a section or a rate, does not apply s.206AA or s.206AB (see the Open MSME [TDS section & rate picker](https://sreenivas-sadhu-prabhakara.github.io/tds-section-rate-picker-pan-206ab/)), does not map your section to the department's nature-of-payment code, does not model lower-deduction certificates or their remark codes, and does not compute surcharge or marginal relief — enter the surcharge if it applies.
- It checks the **structure** of a PAN and a TAN only. Whether one exists, is active, or belongs to the person named is something only the department can say.
- Chapter VI-A sub-limits beyond the s.80CCE and s.80CCD(1B) ceilings are not checked.
- **Every rate, slab, cap, ceiling and due date is a parameter you set.** What it ships with is a starting point, not an authority — verify each one against the current FVU/RPU and the Finance Act for the year you are certifying.
- One user on one machine; no multi-user locking beyond the single process. It knows only what you typed in. **Not tax advice.**

MIT licensed.
