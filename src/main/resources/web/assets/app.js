/* TDS Return Prep — the local interface.
 *
 * Every rule and every rupee lives in the Java domain behind /api; this file
 * only draws the answers. All user text goes in with textContent, never as
 * markup. Money is sent and received as decimal strings and never parsed into
 * a JavaScript number. */
(function () {
  "use strict";

  var state = null;      // /api/state
  var open = null;       // the compiled statement on screen
  var f16 = null;        // the Form 16 on screen

  function el(tag, cls, text) {
    var n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text !== undefined && text !== null) n.textContent = String(text);
    return n;
  }
  function byId(id) { return document.getElementById(id); }
  function clear(n) { while (n.firstChild) n.removeChild(n.firstChild); }
  /* On a phone each row is stacked and every cell shows its column's name, so nothing falls off the right edge. */
  var heads = [];
  function row(cells, header) {
    var tr = el("tr", header ? "head" : "");
    if (header) heads = cells.map(function (c) { return c && typeof c === "object" ? c.text : c; });
    cells.forEach(function (c, i) {
      var td = el(header ? "th" : "td");
      if (!header && cells.length === heads.length) td.setAttribute("data-l", (c && c.label) || heads[i]);
      if (c instanceof Node) td.appendChild(c);
      else if (c && typeof c === "object") { td.className = c.cls || ""; td.textContent = c.text == null ? "" : String(c.text); }
      else td.textContent = c == null ? "" : String(c);
      tr.appendChild(td);
    });
    return tr;
  }
  function chip(text, colour) { return el("span", "chip " + colour, text); }
  function button(text, onClick, cls) {
    var b = el("button", cls || "", text);
    b.type = "button";
    b.addEventListener("click", onClick);
    return b;
  }
  function flash(msg, level) {
    var box = byId("flash");
    box.textContent = msg || "";
    if (level) box.setAttribute("data-level", level); else box.removeAttribute("data-level");
    box.hidden = !msg;
    if (msg) box.scrollIntoView({ block: "nearest" });
  }
  function fail(e) { flash(e.message, "bad"); }

  function api(method, path, body) {
    var opts = { method: method, headers: {} };
    if (body !== undefined) { opts.headers["Content-Type"] = "application/json"; opts.body = JSON.stringify(body); }
    return fetch(path, opts).then(function (r) {
      return r.json().then(function (j) {
        if (!r.ok) throw new Error(j && j.error ? j.error : "the tool returned " + r.status);
        return j;
      });
    });
  }
  function q(params) {
    return "?" + Object.keys(params).map(function (k) {
      return encodeURIComponent(k) + "=" + encodeURIComponent(params[k]);
    }).join("&");
  }
  /* "1234.56" as "1,234.56" — Indian grouping, done on the string the server sent. */
  function rupees(s) {
    if (s === "" || s == null) return "";
    var neg = String(s).charAt(0) === "-";
    var v = neg ? String(s).slice(1) : String(s);
    var dot = v.indexOf(".");
    var whole = dot < 0 ? v : v.slice(0, dot);
    var frac = dot < 0 ? "" : v.slice(dot);
    var out = whole;
    if (whole.length > 3) {
      out = whole.slice(0, -3);
      var pieces = [];
      while (out.length > 2) { pieces.unshift(out.slice(-2)); out = out.slice(0, -2); }
      if (out) pieces.unshift(out);
      out = pieces.join(",") + "," + whole.slice(-3);
    }
    return (neg ? "-" : "") + out + frac;
  }
  function fields(prefix, names) {
    var b = {};
    names.forEach(function (n) { b[n] = byId(prefix + n).value; });
    return b;
  }
  function fill(prefix, names, src) {
    names.forEach(function (n) { byId(prefix + n).value = src && src[n] != null ? src[n] : ""; });
  }

  /* Section numbers in labels follow the Act of the period on screen. */
  function applyCites(root, cites) {
    root.querySelectorAll("[data-cite]").forEach(function (n) {
      n.textContent = cites[n.getAttribute("data-cite")];
    });
  }

  /* ---------- state ---------- */

  function loadState() {
    return api("GET", "/api/state").then(function (s) {
      state = s;
      byId("data-file").textContent = s.dataFile;
      byId("disclaimer").textContent = s.disclaimer;
      fill("d-", DEDUCTOR, s.deductor);
      byId("tan-state").textContent = s.deductor.tan
        ? (s.tanValid ? "the TAN has the right structure" : "that is not the structure of a TAN")
        : "the statement is filed under the TAN; it is needed";
      drawDeductees();
      drawStatements();
      drawParams();
      drawOutdated();
      fillEmployees();
      if (!byId("o-fy").value) {
        var cur = s.currentQuarter.split("-");
        byId("o-fy").value = cur[0];
        byId("o-q").value = cur[1];
        byId("x-fy").value = cur[0];
      }
    });
  }

  var DEDUCTOR = ["name", "tan", "pan", "address", "responsiblePerson", "designation"];

  byId("deductor-form").addEventListener("submit", function (e) {
    e.preventDefault();
    api("PUT", "/api/deductor", fields("d-", DEDUCTOR))
      .then(function () { flash("Saved.", "ok"); return loadState(); }).catch(fail);
  });

  /* ---------- deductees ---------- */

  function drawDeductees() {
    var t = byId("deductees");
    clear(t);
    if (!state.deductees.length) {
      t.appendChild(row(["Nobody is on the register yet. Add an employee or a vendor below."]));
      return;
    }
    t.appendChild(row(["PAN", "Name", "Statement", "Rows", "Deducted (₹)", "Note", ""], true));
    state.deductees.forEach(function (d) {
      var pan = el("span", "", d.pan);
      t.appendChild(row([
        d.panValid ? pan : chip(d.pan + " — not a PAN", "red"),
        d.name,
        "Form " + d.formNames + (d.panStatus ? " · " + d.panStatus : ""),
        d.rows,
        { cls: "num", text: rupees(d.deducted) },
        d.note,
        button("Delete", function () { removeDeductee(d.pan); }, "danger")
      ]));
    });
  }

  function removeDeductee(pan) {
    api("DELETE", "/api/deductee" + q({ pan: pan }))
      .then(function () { flash("Removed " + pan + ".", "ok"); return loadState(); }).catch(fail);
  }

  byId("deductee-form").addEventListener("submit", function (e) {
    e.preventDefault();
    api("POST", "/api/deductee", fields("p-", ["pan", "name", "kind", "note"])).then(function () {
      flash("Saved.", "ok");
      byId("deductee-form").reset();
      return loadState();
    }).catch(fail);
  });

  /* ---------- statements ---------- */

  function drawStatements() {
    var t = byId("statements");
    clear(t);
    if (!state.statements.length) {
      t.appendChild(row(["No deduction rows yet. Open a quarter below and start entering them."]));
      return;
    }
    t.appendChild(row(["Quarter", "Form", "Rows", "Deducted (₹)", "Due", "Filed", "Status", ""], true));
    state.statements.forEach(function (s) {
      var status = s.ready ? chip("reconciles", "green")
        : chip(s.blockers + " to fix", "red");
      var tr = row([s.label, s.formName, s.rows, { cls: "num", text: rupees(s.deducted) }, s.due,
        s.filedOn || "—", status,
        button("Open", function () { openQuarter(s.quarter, s.form); })]);
      if (open && open.quarter === s.quarter && open.form === s.form) tr.className = "sel";
      t.appendChild(tr);
    });
  }

  byId("open-form").addEventListener("submit", function (e) {
    e.preventDefault();
    openQuarter(byId("o-fy").value + "-" + byId("o-q").value, byId("o-form").value);
  });

  function openQuarter(quarter, form) {
    return api("GET", "/api/statement" + q({ q: quarter, form: form })).then(function (s) {
      open = s;
      drawStatement();
      drawStatements();
      byId("statement-panel").scrollIntoView({ block: "start", behavior: "smooth" });
    }).catch(fail);
  }

  function refresh(s) {
    open = s;
    drawStatement();
    return loadState();
  }

  function drawStatement() {
    byId("statement-panel").hidden = false;
    byId("statement-title").textContent = "Form " + open.formName + " · " + open.quarterLabel;
    var v = byId("verdict");
    clear(v);
    v.className = "result-primary " + (open.ready ? "verdict-ok" : "verdict-bad");
    v.appendChild(el("span", "v", open.ready
      ? "The register and the challans agree."
      : open.blockers + " thing(s) would come back as a demand."));
    v.appendChild(el("span", "hint", " Due " + open.due + (open.filedOn ? " · filed " + open.filedOn : " · not filed")
      + " · " + open.warnings + " warning(s)"));

    var t = byId("totals");
    clear(t);
    t.appendChild(row(["", "Amount paid", "Tax", "Surcharge", "Cess", "Total deducted"], true));
    t.appendChild(row([{ text: "Register" }, { cls: "num", text: rupees(open.totals.amountPaid) },
      { cls: "num", text: rupees(open.totals.tds) }, { cls: "num", text: rupees(open.totals.surcharge) },
      { cls: "num", text: rupees(open.totals.cess) }, { cls: "num", text: rupees(open.totals.deducted) }]));
    t.appendChild(row([{ text: "Challans (tax + surcharge + cess)" }, "", "", "", "",
      { cls: "num", text: rupees(open.totals.challanDeductionPart) }]));
    t.appendChild(row([{ text: "Interest u/s " + open.cites["201(1A)"] + ": due / in challans" }, "", "", "",
      { cls: "num", label: "Due", text: rupees(open.totals.interestDue) },
      { cls: "num", label: "In challans", text: rupees(open.totals.challanInterest) }]));
    t.appendChild(row([{ text: "Fee u/s " + open.cites["234E"] + ": due / in challans" }, "", "", "",
      { cls: "num", label: "Due", text: rupees(open.totals.feeDue) },
      { cls: "num", label: "In challans", text: rupees(open.totals.challanFee) }]));

    applyCites(byId("statement-panel"), open.cites);
    byId("r-section-label").textContent = open.sectionLabel;
    var salary = open.form === "24Q";      // tax on salary follows the payment alone, never the credit
    byId("r-creditDate-label").textContent = salary ? "Date the salary was paid" : "Date paid or credited";
    byId("r-creditDate-hint").textContent = salary ? "not the date it was credited" : "the earlier of the two";
    var list = byId("sections");
    clear(list);
    open.sectionChoices.forEach(function (c) {
      var o = el("option", "", c.label);
      o.value = c.value;
      list.appendChild(o);
    });

    drawChallans();
    drawRows();
    drawFindings(byId("findings"), open.findings);
    byId("worksheet").href = "/api/worksheet.csv" + q({ q: open.quarter, form: open.form });
    byId("f-date").value = open.filedOn || "";
    byId("c-depositDate").value = byId("c-depositDate").value || state.today;
  }

  function drawFindings(list, findings) {
    clear(list);
    if (!findings.length) {
      list.appendChild(el("li", "", "Nothing to fix."));
      return;
    }
    findings.forEach(function (f) {
      var li = el("li", f.severity === "blocker" ? "bad" : "warn");
      li.appendChild(el("strong", "", f.severity));
      if (f.where) li.appendChild(el("span", "ref", f.where));
      li.appendChild(document.createTextNode(f.message));
      list.appendChild(li);
    });
  }

  /* ---------- challans ---------- */

  var CHALLAN = ["bsrCode", "serial", "depositDate", "tds", "surcharge", "cess", "interest", "fee", "others", "note"];

  function drawChallans() {
    var t = byId("challans");
    clear(t);
    if (!open.challans.length) {
      t.appendChild(row(["No challan for this quarter yet."]));
    } else {
      t.appendChild(row(["Id", "BSR / serial / date", "Tax+sur+cess (₹)", "Interest (₹)", "Fee (₹)",
        "Rows", "Allocated (₹)", "Balance (₹)", "Note", ""], true));
      open.challans.forEach(function (c) {
        var balance = Number(c.balance) < 0 ? chip(rupees(c.balance), "red")
          : (Number(c.balance) > 0 ? chip(rupees(c.balance), "amber") : chip("nil", "green"));
        var acts = el("span");
        acts.appendChild(button("Edit", function () { editChallan(c); }));
        acts.appendChild(document.createTextNode(" "));
        acts.appendChild(button("Delete", function () { removeChallan(c.id); }, "danger"));
        t.appendChild(row([c.id, c.reference, { cls: "num", text: rupees(c.deductionPart) },
          { cls: "num", text: rupees(c.interest) }, { cls: "num", text: rupees(c.fee) },
          c.rowCount, { cls: "num", text: rupees(c.allocated) }, balance, c.note, acts]));
      });
    }
    var sel = byId("r-challanId");
    var keep = sel.value;
    clear(sel);
    var none = el("option", "", "— not allocated —");
    none.value = "";                       // an option without a value sends its own text
    sel.appendChild(none);
    (state.allChallans || []).filter(function (c) { return c.form === open.form; }).forEach(function (c) {
      var o = el("option", "", c.id + " · " + c.reference + " · ₹" + rupees(c.deductionPart));
      o.value = c.id;
      sel.appendChild(o);
    });
    sel.value = keep;
  }

  function challanBody() {
    var b = fields("c-", CHALLAN);
    b.form = open.form;
    return b;
  }

  function editChallan(c) {
    byId("c-id").value = c.id;
    fill("c-", CHALLAN, c);
    byId("challan-save").textContent = "Save challan " + c.id;
    byId("challan-cancel").hidden = false;
    byId("challan-form").scrollIntoView({ block: "nearest" });
  }

  byId("challan-cancel").addEventListener("click", function () {
    byId("challan-form").reset();
    byId("c-id").value = "";
    byId("challan-save").textContent = "Add challan";
    byId("challan-cancel").hidden = true;
  });

  byId("challan-form").addEventListener("submit", function (e) {
    e.preventDefault();
    var id = byId("c-id").value;
    var where = "/api/challan" + q(id ? { id: id, q: open.quarter, form: open.form } : { q: open.quarter, form: open.form });
    api(id ? "PUT" : "POST", where, challanBody()).then(function (s) {
      flash(id ? "Challan " + id + " saved." : "Challan added.", "ok");
      byId("challan-cancel").click();
      return refresh(s);
    }).catch(fail);
  });

  function removeChallan(id) {
    api("DELETE", "/api/challan" + q({ id: id, q: open.quarter, form: open.form }))
      .then(function (s) { flash("Challan " + id + " removed.", "ok"); return refresh(s); }).catch(fail);
  }

  /* ---------- deductee rows ---------- */

  var ROW = ["pan", "section", "challanId", "amountPaid", "tds", "surcharge", "cess",
    "creditDate", "deductionDate", "note"];

  function drawRows() {
    var t = byId("rows");
    clear(t);
    if (!open.rows.length) {
      t.appendChild(row(["No deductee row in this quarter yet."]));
    } else {
      t.appendChild(row(["Id", "Deductee", open.sectionLabel, "Paid (₹)", "Deducted (₹)", "Rate %", "Credited",
        "Deducted on", "Due", "Challan", "Late", "Interest (₹)", ""], true));
      open.rows.forEach(function (r) {
        var who = r.panValid ? r.name + " · " + r.pan : chip(r.pan + " — not a PAN", "red");
        var late = Number(r.daysLate) > 0 ? chip(r.daysLate + "d", "red") : "—";
        var acts = el("span");
        acts.appendChild(button("Edit", function () { editRow(r); }));
        acts.appendChild(document.createTextNode(" "));
        acts.appendChild(button("Delete", function () { removeRow(r.id); }, "danger"));
        t.appendChild(row([r.id, who, r.section, { cls: "num", text: rupees(r.amountPaid) },
          { cls: "num", text: rupees(r.deducted) }, { cls: "num", text: r.effectiveRate },
          r.creditDate, r.deductionDate, r.depositDue, r.challanRef || chip("none", "red"), late,
          { cls: "num", text: rupees(r.interest) }, acts]));
      });
    }
    var sel = byId("r-pan");
    var keep = sel.value;
    clear(sel);
    state.deductees.filter(function (d) { return d.form === open.form; }).forEach(function (d) {
      var o = el("option", "", d.name + " · " + d.pan);
      o.value = d.pan;
      sel.appendChild(o);
    });
    sel.value = keep;
    if (!sel.options.length) {
      var empty = el("option", "", "— add a deductee for Form " + open.formName + " first —");
      empty.value = "";
      sel.appendChild(empty);
    }
  }

  function editRow(r) {
    byId("r-id").value = r.id;
    fill("r-", ROW, r);
    byId("row-save").textContent = "Save row " + r.id;
    byId("row-cancel").hidden = false;
    byId("row-form").scrollIntoView({ block: "nearest" });
  }

  byId("row-cancel").addEventListener("click", function () {
    byId("row-form").reset();
    byId("r-id").value = "";
    byId("row-save").textContent = "Add row";
    byId("row-cancel").hidden = true;
  });

  byId("row-form").addEventListener("submit", function (e) {
    e.preventDefault();
    var id = byId("r-id").value;
    var where = "/api/deduction" + q(id ? { id: id, q: open.quarter, form: open.form }
      : { q: open.quarter, form: open.form });
    api(id ? "PUT" : "POST", where, fields("r-", ROW)).then(function (s) {
      flash((id ? "Row " + id + " saved." : "Row added.") + (s.rowWentTo
        ? " By its dates it belongs to " + s.rowWentTo + ". Open that statement to see it." : ""), "ok");
      byId("row-cancel").click();
      return refresh(s);
    }).catch(fail);
  });

  function removeRow(id) {
    api("DELETE", "/api/deduction" + q({ id: id, q: open.quarter, form: open.form }))
      .then(function (s) { flash("Row " + id + " removed.", "ok"); return refresh(s); }).catch(fail);
  }

  byId("filed-form").addEventListener("submit", function (e) {
    e.preventDefault();
    api("PUT", "/api/filed" + q({ q: open.quarter, form: open.form }), { date: byId("f-date").value })
      .then(function (s) { flash("Filing date recorded.", "ok"); return refresh(s); }).catch(fail);
  });

  /* ---------- the salary certificate ---------- */

  var SALARY = ["regime", "salary17x1", "perquisites17x2", "profitsInLieu17x3", "exemptUnderSection10",
    "exemptNote", "entertainment16xii", "professionalTax16xiii", "otherIncome192x2B", "housePropertyLoss",
    "ded80c", "ded80ccd1b", "ded80ccd2", "dedOtherChapterVia", "chapterViaNote", "surcharge", "relief89"];

  function fillEmployees() {
    var sel = byId("x-pan");
    var keep = sel.value;
    clear(sel);
    state.deductees.filter(function (d) { return d.kind === "EMPLOYEE"; }).forEach(function (d) {
      var o = el("option", "", d.name + " · " + d.pan);
      o.value = d.pan;
      sel.appendChild(o);
    });
    if (!sel.options.length) {
      var nobody = el("option", "", "— no employee on the register —");
      nobody.value = "";
      sel.appendChild(nobody);
    }
    sel.value = keep;
    updatePrintLinks();
  }

  /* The figures on screen belong to one person and one year: put them away when either changes. */
  ["x-pan", "x-fy"].forEach(function (id) {
    byId(id).addEventListener("input", function () { byId("f16-panel").hidden = true; updatePrintLinks(); });
  });

  function updatePrintLinks() {
    var fy = byId("x-fy").value || state.currentQuarter.split("-")[0];
    byId("print-one").href = "/api/form16.html" + q({ fy: fy, pan: byId("x-pan").value || "" });
    byId("print-all").href = "/api/form16.html" + q({ fy: fy, pan: "ALL" });
  }

  byId("f16-form").addEventListener("submit", function (e) {
    e.preventDefault();
    workOutForm16();
  });

  function workOutForm16() {
    var fy = byId("x-fy").value;
    var pan = byId("x-pan").value;
    if (!pan) { flash("Add an employee to the register first.", "bad"); return; }
    api("GET", "/api/form16" + q({ fy: fy, pan: pan })).then(function (f) {
      f16 = f;
      drawForm16();
      updatePrintLinks();
    }).catch(fail);
  }

  function drawForm16(keepInputs) {
    byId("f16-panel").hidden = false;
    applyCites(byId("f16-panel"), f16.cites);
    var v = byId("f16-verdict");
    clear(v);
    v.className = "result-primary " + (f16.ready ? "verdict-ok" : "verdict-bad");
    v.appendChild(el("span", "v", f16.name + " · " + f16.financialYear + " · net tax ₹"
      + rupees(f16.netTaxPayable) + ", deducted ₹" + rupees(f16.taxDeducted)));
    v.appendChild(el("span", "hint", Number(f16.shortfall) > 0
      ? " Still to deduct: ₹" + rupees(f16.shortfall)
      : (Number(f16.shortfall) < 0 ? " Deducted in excess: ₹" + rupees(String(f16.shortfall).slice(1))
        : " Fully deducted.")));
    if (!keepInputs) fill("s-", SALARY, f16.salary);

    var t = byId("f16-lines");
    clear(t);
    t.appendChild(row(["#", "Particulars", { cls: "num", text: "Amount (₹)" }], true));
    f16.lines.forEach(function (l) {
      var label = el("span", "", l.label);
      var cell = el("span");
      cell.appendChild(label);
      if (l.note) { cell.appendChild(el("br")); cell.appendChild(el("small", "hint", l.note)); }
      var head = !l.number || (l.level === 0 && !l.emphasis && l.amount === "0.00" && l.number.length <= 2);
      var tr = row([l.number, cell, { cls: "num", text: head ? "" : rupees(l.amount) }]);
      tr.className = l.emphasis ? "tot" : (l.level === 1 ? "sub" : "");
      t.appendChild(tr);
    });

    var qt = byId("f16-quarters");
    clear(qt);
    qt.appendChild(row(["Quarter", { cls: "num", text: "Deducted (₹)" },
      { cls: "num", text: "Under a challan (₹)" }, "Reconciled"], true));
    f16.quarters.forEach(function (x) {
      qt.appendChild(row(["Q" + x.number, { cls: "num", text: rupees(x.deducted) },
        { cls: "num", text: rupees(x.deposited) },
        x.deducted === "0.00" ? "—" : (x.reconciled ? chip("yes", "green") : chip("no", "red"))]));
    });
    drawFindings(byId("f16-findings"), f16.findings);
  }

  byId("salary-form").addEventListener("submit", function (e) {
    e.preventDefault();
    api("PUT", "/api/salary" + q({ pan: f16.pan, fy: f16.fyStartYear }), fields("s-", SALARY))
      .then(function (f) {
        f16 = f;
        flash("Salary detail saved.", "ok");
        drawForm16();
        return loadState();
      }).catch(fail);
  });

  /* ---------- the parameters ---------- */

  function drawParams() {
    var t = byId("params");
    clear(t);
    t.appendChild(row(["Parameter", "Value", "The rule behind it — verify it"], true));
    state.params.forEach(function (p) {
      var input = el("input");
      input.type = "text";
      input.value = p.value;
      input.setAttribute("data-key", p.key);
      input.setAttribute("aria-label", p.label);
      t.appendChild(row([p.label, input, p.note]));
    });
  }

  /* Saved figures that belong to another year: shown, and replaced only when asked. */
  function drawOutdated() {
    var list = byId("outdated");
    clear(list);
    byId("outdated-panel").hidden = !state.outdated.length;
    state.outdated.forEach(function (o) {
      var li = el("li", "warn");
      li.appendChild(el("strong", "", o.label));
      li.appendChild(document.createTextNode(" Saved: " + o.saved + ", which " + o.why + ". Current: " + o.current + "."));
      list.appendChild(li);
    });
  }

  byId("outdated-take").addEventListener("click", function () {
    var body = {};
    state.outdated.forEach(function (o) { body[o.key] = o.current; });
    api("PUT", "/api/params", body).then(loadState).then(function () {
      flash("The current figures are saved and in use.", "ok");
      if (!f16) return null;
      return api("GET", "/api/form16" + q({ fy: f16.fyStartYear, pan: f16.pan })).then(function (f) {
        f16 = f;
        drawForm16(true);
      });
    }).catch(fail);
  });

  byId("params-reset").addEventListener("click", function () { drawParams(); flash("", null); });

  byId("params-form").addEventListener("submit", function (e) {
    e.preventDefault();
    var body = {};
    byId("params").querySelectorAll("input[data-key]").forEach(function (i) {
      body[i.getAttribute("data-key")] = i.value;
    });
    api("PUT", "/api/params", body).then(function () {
      flash("Parameters saved. Everything is recomputed from them.", "ok");
      return loadState();
    }).then(function () {
      if (open) return openQuarter(open.quarter, open.form);
      return null;
    }).catch(fail);
  });

  loadState().catch(fail);
})();
