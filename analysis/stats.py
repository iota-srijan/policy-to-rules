"""
Statistics and the figure for one PolicyToRules run.

Usage:  python analysis/stats.py out/run-<epoch>
Writes: <run>/stats.md and docs/results.png

The unit of resampling is the POLICY (cluster bootstrap): the 3 repeats of one policy are not independent,
and the question is how results would change with other policies. Conditions are compared paired: the same
policies and the same seeds in every condition.
"""
import csv
import random
import sys
from collections import defaultdict
from pathlib import Path

CONDITIONS = ["ZERO_SHOT", "FEW_SHOT", "FEW_SHOT_QUOTED"]
LABELS = {"ZERO_SHOT": "zero-shot", "FEW_SHOT": "few-shot", "FEW_SHOT_QUOTED": "few-shot + quotes"}
BOOT = 10_000
ROOT = Path(__file__).resolve().parent.parent


def load(run):
    rows = list(csv.DictReader((run / "results.csv").open(encoding="utf-8")))
    for r in rows:
        for k in r:
            if k not in ("policy", "domain", "condition", "parsed"):
                r[k] = float(r[k])
    return rows


SUM_KEYS = ("tp", "fp", "fn", "valid_cases", "false_alarms", "violating_cases", "missed_violations",
            "ungrounded", "ungrounded_correct", "invalid")


def summed_row(rows):
    out = {k: sum(r[k] for r in rows) for k in SUM_KEYS}
    out["_n"] = len(rows)
    out["_exact"] = sum(r["fp"] == 0 and r["fn"] == 0 for r in rows)
    out["_perfect"] = sum(r["false_alarms"] == 0 and r["missed_violations"] == 0 for r in rows)
    return out


def metrics(rows):
    """Micro-averaged over every extraction in rows."""
    s = defaultdict(float)
    for r in rows:
        for k in SUM_KEYS:
            s[k] += r[k]
        s["n"] += r.get("_n", 1)
        s["exact"] += r["_exact"] if "_n" in r else (r["fp"] == 0 and r["fn"] == 0)
        s["behaviour_perfect"] += r["_perfect"] if "_n" in r else (r["false_alarms"] == 0 and r["missed_violations"] == 0)
    p = s["tp"] / (s["tp"] + s["fp"]) if s["tp"] + s["fp"] else 0.0
    rc = s["tp"] / (s["tp"] + s["fn"]) if s["tp"] + s["fn"] else 0.0
    return {
        "precision": p,
        "recall": rc,
        "f1": 2 * p * rc / (p + rc) if p + rc else 0.0,
        "missed": s["missed_violations"] / s["violating_cases"] if s["violating_cases"] else 0.0,
        "false_alarm": s["false_alarms"] / s["valid_cases"] if s["valid_cases"] else 0.0,
        "exact": s["exact"] / s["n"],
        "behaviour_perfect": s["behaviour_perfect"] / s["n"],
        "_raw": s,
    }


def cluster_boot(by_policy, cond, key, rng, other=None):
    """95% CI of a metric (or of the paired difference other - cond) by resampling policies."""
    policies = sorted(by_policy)
    # one pre-summed pseudo-row per policy and condition keeps the bootstrap fast
    summed = {(p, c): summed_row(by_policy[p][c]) for p in policies for c in (cond, other) if c}
    values = []
    for _ in range(BOOT):
        sample = [policies[rng.randrange(len(policies))] for _ in policies]
        a = metrics([summed[(p, cond)] for p in sample])
        if other is None:
            values.append(a[key])
        else:
            values.append(metrics([summed[(p, other)] for p in sample])[key] - a[key])
    values.sort()
    return values[int(0.025 * BOOT)], values[int(0.975 * BOOT) - 1]


def main():
    run = Path(sys.argv[1])
    rows = load(run)
    by_policy = defaultdict(lambda: defaultdict(list))
    for r in rows:
        by_policy[r["policy"]][r["condition"]].append(r)
    rng = random.Random(2026)
    m = {c: metrics([r for r in rows if r["condition"] == c]) for c in CONDITIONS}

    out = [f"# PolicyToRules statistics ({run.name})", "",
           f"{len(by_policy)} policies x {len(CONDITIONS)} conditions x "
           f"{int(max(r['rep'] for r in rows))} repeats = {len(rows)} extractions. "
           f"95% CIs from a cluster bootstrap over policies ({BOOT:,} resamples).", "",
           "## Per condition", "",
           "| Condition | Precision | Recall | F1 | Missed violations | False alarms | Exact rule set | No behaviour error |",
           "|---|---|---|---|---|---|---|---|"]
    for c in CONDITIONS:
        cells = []
        for key in ("precision", "recall", "f1", "missed", "false_alarm"):
            lo, hi = cluster_boot(by_policy, c, key, rng)
            cells.append(f"{m[c][key]:.2f} [{lo:.2f}, {hi:.2f}]")
        out.append(f"| {LABELS[c]} | " + " | ".join(cells)
                   + f" | {m[c]['exact']:.0%} | {m[c]['behaviour_perfect']:.0%} |")

    out += ["", "## Paired differences (second minus first)", "",
            "| Comparison | Precision | Recall | F1 | Missed violations | False alarms |", "|---|---|---|---|---|---|"]
    for a, b in [("ZERO_SHOT", "FEW_SHOT"), ("FEW_SHOT", "FEW_SHOT_QUOTED"), ("ZERO_SHOT", "FEW_SHOT_QUOTED")]:
        cells = []
        for key in ("precision", "recall", "f1", "missed", "false_alarm"):
            lo, hi = cluster_boot(by_policy, a, key, rng, other=b)
            d = m[b][key] - m[a][key]
            star = "*" if lo > 0 or hi < 0 else ""
            cells.append(f"{d:+.2f} [{lo:+.2f}, {hi:+.2f}]{star}")
        out.append(f"| {LABELS[a]} -> {LABELS[b]} | " + " | ".join(cells) + " |")
    out += ["", "`*` = the 95% interval excludes 0."]

    q = m["FEW_SHOT_QUOTED"]["_raw"]
    out += ["", "## The quote filter", "",
            f"Rules dropped because their quote was not in the text: {int(q['ungrounded'])}, "
            f"of which {int(q['ungrounded_correct'])} were in fact correct gold rules."]

    # text-level vs behaviour-level disagreement
    textual_wrong_but_behaviour_ok = sum(1 for r in rows if (r["fp"] > 0 or r["fn"] > 0)
                                         and r["false_alarms"] == 0 and r["missed_violations"] == 0)
    fp_rows = [r for r in rows if r["fp"] > 0]
    fp_harmless = sum(1 for r in fp_rows if r["false_alarms"] == 0)
    fn_rows = [r for r in rows if r["fn"] > 0]
    fn_harmless = sum(1 for r in fn_rows if r["missed_violations"] == 0)
    out += ["", "## Text-level score vs behaviour", "",
            f"- Extractions that differ from gold as text but make no behaviour error on the test cases: "
            f"{textual_wrong_but_behaviour_ok}/{len(rows)}.",
            f"- Extractions with at least one extra rule that still raise no false alarm: {fp_harmless}/{len(fp_rows)}.",
            f"- Extractions missing at least one gold rule that still miss no violation: {fn_harmless}/{len(fn_rows)}."]

    errs = ["err_wrong_value", "err_reversed", "err_wrong_template", "err_partial", "err_unsupported"]
    out += ["", "## Kinds of wrong rule (counts over all extractions)", "",
            "| Condition | " + " | ".join(e[4:] for e in errs) + " | invalid (dropped by parser) |",
            "|---|" + "---:|" * (len(errs) + 1)]
    for c in CONDITIONS:
        rs = [r for r in rows if r["condition"] == c]
        out.append(f"| {LABELS[c]} | " + " | ".join(str(int(sum(r[e] for r in rs))) for e in errs)
                   + f" | {int(sum(r['invalid'] for r in rs))} |")
    out += confusions(run)

    (run / "stats.md").write_text("\n".join(out) + "\n", encoding="utf-8")
    print("\n".join(out))
    figure(m, by_policy, rng)


def parse_rule(s):
    """'PRECEDENCE_ABOVE(a, b, attr, 100)' -> (template, [a, b, attr, 100])"""
    t, rest = s.split("(", 1)
    return t, [x.strip() for x in rest.rstrip(")").split(",")]


def gold_strings(policy):
    out = []
    for c in policy["gold"]:
        args = [c["a"]] + ([c["b"]] if c.get("b") else [])
        if c.get("attr"):
            v = float(c["value"])
            args += [c["attr"], str(int(v)) if v.is_integer() else str(v)]
        out.append(f"{c['t']}({', '.join(args)})")
    return out


def confusions(run):
    """The two named mistakes, counted from the raw extractions:
    - order swap: RESPONSE(a, b) extracted where the policy says PRECEDENCE(a, b), or the other way round;
    - condition read as a cap: MAX_VALUE(b, attr, v) extracted where the policy says PRECEDENCE_ABOVE(a, b, attr, v),
      i.e. 'above v needs a first' became 'never above v'."""
    import json
    policies = {p["id"]: p for p in json.loads((ROOT / "data" / "policies.json").read_text(encoding="utf-8"))["policies"]}
    counts = {c: defaultdict(int) for c in CONDITIONS}
    for line in (run / "extractions.jsonl").open(encoding="utf-8"):
        e = json.loads(line)
        gold = gold_strings(policies[e["policy"]])
        extracted = set(e["rules"])
        k = counts[e["condition"]]
        for g in gold:
            t, args = parse_rule(g)
            k["gold_" + t] += 1
            if g in extracted:
                continue
            if t == "PRECEDENCE" and f"RESPONSE({args[0]}, {args[1]})" in extracted:
                k["precedence_as_response"] += 1
            if t == "RESPONSE" and f"PRECEDENCE({args[0]}, {args[1]})" in extracted:
                k["response_as_precedence"] += 1
            if t == "PRECEDENCE_ABOVE":
                cap = f"MAX_VALUE({args[1]}, {args[2]}, {args[3]})"
                if cap in extracted:
                    k["condition_as_cap"] += 1
    out = ["", "## Two named mistakes (gold rules missed in this specific way)", "",
           "| Condition | PRECEDENCE read as RESPONSE | RESPONSE read as PRECEDENCE | 'above v needs A' read as 'never above v' |",
           "|---|---:|---:|---:|"]
    for c in CONDITIONS:
        k = counts[c]
        out.append(f"| {LABELS[c]} | {k['precedence_as_response']}/{k['gold_PRECEDENCE']} | "
                   f"{k['response_as_precedence']}/{k['gold_RESPONSE']} | "
                   f"{k['condition_as_cap']}/{k['gold_PRECEDENCE_ABOVE']} |")
    return out


def figure(m, by_policy, rng):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    colours = {"ZERO_SHOT": "#9aa4b2", "FEW_SHOT": "#3b6fb6", "FEW_SHOT_QUOTED": "#d9822b"}
    panels = [("Text level: higher is better", ["precision", "recall"], ["Precision", "Recall"]),
              ("Behaviour level: lower is better", ["missed", "false_alarm"], ["Missed violations", "False alarms"])]
    fig, axes = plt.subplots(1, 2, figsize=(7.4, 2.7), dpi=200)
    for ax, (title, keys, names) in zip(axes, panels):
        width = 0.26
        for i, c in enumerate(CONDITIONS):
            xs = [k + (i - 1) * width for k in range(len(keys))]
            vals = [m[c][key] for key in keys]
            cis = [cluster_boot(by_policy, c, key, rng) for key in keys]
            err = [[v - lo for v, (lo, hi) in zip(vals, cis)], [hi - v for v, (lo, hi) in zip(vals, cis)]]
            ax.bar(xs, vals, width - 0.03, color=colours[c], label=LABELS[c], yerr=err, capsize=2,
                   error_kw={"elinewidth": 0.8, "ecolor": "#333"})
            for x, v in zip(xs, vals):
                ax.text(x, v + 0.02, f"{v:.2f}", ha="center", va="bottom", fontsize=6.5, color="#222")
        ax.set_xticks(range(len(keys)), names, fontsize=8)
        ax.set_title(title, fontsize=9)
        ax.set_ylim(0, 1.1 if "Text" in title else max(0.6, max(m[c][k] for c in CONDITIONS for k in keys) + 0.15))
        ax.tick_params(axis="y", labelsize=7)
        ax.grid(axis="y", color="#e5e5e5", linewidth=0.6)
        ax.set_axisbelow(True)
        for s in ("top", "right"):
            ax.spines[s].set_visible(False)
    axes[0].legend(fontsize=7, frameon=False, loc="upper left", ncol=3, bbox_to_anchor=(0, -0.12))
    fig.tight_layout()
    out = ROOT / "docs" / "results.png"
    out.parent.mkdir(exist_ok=True)
    fig.savefig(out, bbox_inches="tight")
    print("wrote", out)


if __name__ == "__main__":
    main()
