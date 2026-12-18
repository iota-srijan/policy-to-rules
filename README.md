# PolicyToRules: can an LLM turn a written policy into checkable process rules?

Companies write their rules as prose: *"Orders above 10,000 euros need the director's sign-off. An invoice may be paid only once."* To check or enforce those rules on an event log, or on an LLM agent as in [AgentGuard](https://github.com/iota-srijan/agent-guard), someone must first translate the prose into formal constraints. This project measures how well a local LLM does that translation, and whether its mistakes would actually matter when the rules are used.

The rules are written in a small Declare-style language of 8 templates:

| Template | Meaning |
|---|---|
| `INIT(a)` | every case starts with a |
| `EXISTENCE(a)` | a happens at least once |
| `AT_MOST_ONE(a)` | a happens at most once |
| `RESPONSE(a, b)` | every a is followed later by b |
| `PRECEDENCE(a, b)` | b may happen only after a has happened |
| `NOT_COEXISTENCE(a, b)` | a and b never both happen in one case |
| `MAX_VALUE(a, attr, v)` | a's attr is never above v |
| `PRECEDENCE_ABOVE(a, b, attr, v)` | a b with attr above v may happen only after a |

## Results

180 extractions: 20 policies × 3 conditions × 3 seeds, qwen2.5:7b. Behaviour test set: 2,024 allowed and 3,179 forbidden cases. Brackets are 95% cluster-bootstrap intervals over policies.

![Results](docs/results.png)

| | zero-shot | few-shot | few-shot + quotes |
|---|---|---|---|
| Precision | 0.55 [0.47, 0.63] | 0.68 [0.58, 0.77] | **0.75** [0.67, 0.83] |
| Recall | 0.66 [0.59, 0.74] | 0.73 [0.64, 0.82] | 0.73 [0.64, 0.81] |
| Exact rule set | 12% | 25% | 23% |
| Missed violations (forbidden case accepted) | 6% | 3% | 4% |
| False alarms (allowed case rejected) | 48% | 41% | **29%** |
| Recall on `PRECEDENCE_ABOVE` (conditional rules) | 10/24 | 8/24 | **0/24** |

**What we found**
1. **The model over-constrains.** Extracted rules miss few violations (3–6%), but they reject 29–48% of cases the policy allows. A checker built from them would mostly block legitimate work, not let bad work through.
2. **Asking for a quote helps, and the filter is not why.** Compared with zero-shot, few-shot + quotes cut false alarms from 48% to 29% (paired difference −0.19 [−0.32, −0.06]) and raised precision by 0.20 [+0.12, +0.29]; part of that is the examples. Compared with few-shot alone, the quote request by itself cut false alarms from 41% to 29% (−0.12 [−0.23, −0.02]) and raised precision by 0.07 [+0.02, +0.13]. But the grounding filter dropped only 1 rule in 60 answers. The gain comes from making the model point at a sentence, not from removing invented rules.
3. **Conditional rules are flattened into caps.** Rules like "orders above 10,000 need the director's sign-off" (`PRECEDENCE_ABOVE`) were read as "no order may exceed 10,000" (`MAX_VALUE`) in 9, 14 and 17 of 24 cases; that procurement rule itself was flattened in all 9 extractions. Examples and quotes made this *worse*, down to 0/24 correct with quotes. Every flattened rule blocks all large legitimate orders.
4. **Order rules are confused in both directions.** Rules like "B may only happen after A" (`PRECEDENCE`) were written as "every A is followed by B" (`RESPONSE`) in 33 of 84 cases zero-shot; examples cut this to 12–15. One such rule is enough to ruin a checker (case study below).
5. **Text-level scores hide what matters.** Of the 180 extractions, only 7 differ from gold as text yet make no behaviour error; in the case study, one misread rule alone flags 54% of runs, and a 0.78-precision extraction flags 79%.

**Case study: AgentGuard's refund policy** ([`results/agentguard-case.md`](results/agentguard-case.md)). With examples, 4 of 6 extractions equal the human rules exactly, and 5 of 6 flag the same 10 of AgentGuard's 240 runs (the 10 that skipped the policy check). Every zero-shot extraction replaced the precedence rule with `RESPONSE(check_policy, issue_refund)`, "every policy check must be followed by a refund". That rule alone flags 130 runs (54%), including every correct rejection; with their other extra rules, the zero-shot sets flagged 186–189 runs. Even the perfect rules miss 45 runs that AgentGuard's auditor flags: all of them stopped without a decision or email. The written policy never says a request must end with a decision, so no extraction from that text could catch them. The gap is in the policy, not the model.

## Method

**Dataset** ([`data/policies.json`](data/policies.json)): 20 short policies from 20 domains (purchase orders, loans, insurance claims, hiring, hospital admission, invoices, travel, complaints, bank KYC, change management, leave, vendor onboarding, pharmacy, rentals, grants, returns, conference reviewing, building permits, card disputes, university admission). Each has a list of activities with descriptions, **97 gold constraints in total**, distractor sentences that state no rule ("customers usually receive their money within five days"), and 2–3 valid cases. Two more policies serve only as few-shot examples. Tests check the dataset itself: every valid case satisfies every gold rule, and for every gold rule there is a test case that breaks that rule and no other.

**Three conditions**, same model (qwen2.5:7b via Ollama, temperature 0.5, JSON output), 3 seeds each:
- *zero-shot*: template definitions, the activity list and the policy;
- *few-shot*: plus two worked examples;
- *few-shot + quotes*: the model must also quote the sentence each rule comes from, and a deterministic filter drops every rule whose quote is not in the text.

**Scoring at two levels.**
1. *Text level*: exact match against the gold set gives precision and recall. Every wrong rule is typed: wrong value, reversed, wrong template, partial, or unsupported (invented).
2. *Behaviour level*: the extracted rules are used as a checker. Test cases come from mutating the valid cases (delete, insert, swap, duplicate, change a number around each threshold; fixed seed), labelled by the gold rules. A **missed violation** is a case the policy forbids that the extracted rules accept; a **false alarm** is an allowed case they reject.

The parser trusts nothing: unknown templates, activities or attributes are dropped and counted as invalid.

**Statistics** ([`analysis/stats.py`](analysis/stats.py)): micro-averaged rates, 95% confidence intervals from a cluster bootstrap over policies (10,000 resamples), and paired differences between conditions (same policies, same seeds).

## Case study: AgentGuard's own policy

[`AgentGuardCase`](src/main/java/policytorules/AgentGuardCase.java) writes AgentGuard's refund rules as a plain-text policy ([`data/agentguard-refund-policy.json`](data/agentguard-refund-policy.json)), lets the LLM extract rules from it, and runs those rules over AgentGuard's 240 logged agent runs. The verdicts are compared with AgentGuard's hand-written auditor: [`results/agentguard-case.md`](results/agentguard-case.md).

## Run it

Needs JDK 21+, [Ollama](https://ollama.com) with `qwen2.5:7b`, and Python 3.11+ with matplotlib for the figure.

```powershell
.\mvnw.cmd test                                                   # 27 tests, no LLM needed
.\run.cmd "-Dexec.args=3"                                         # full experiment, writes out\run-<time>\
python analysis\stats.py out\run-<time>                           # statistics + docs\results.png
.\run.cmd "-Dexec.mainClass=policytorules.AgentGuardCase"         # case study (needs ..\agent-guard\results)
```

Raw data for the results above: [`results/main-run/`](results/main-run) (results.csv, gold_hits.csv, extractions.jsonl with every raw LLM answer, summary.md, stats.md).

## Limitations

- One small local model (qwen2.5:7b) and one prompt per condition; larger models may not show the same errors.
- 20 short policies written by one person, with gold rules by the same person. Real policies are longer and vaguer, and a second annotator was not available.
- The behaviour test cases are near-misses of hand-written valid cases, so they test the rules near the edge rather than on a realistic case mix. Rates depend on that mix.
- Exact matching gives no credit to rule sets that are logically equivalent to gold; the behaviour level partly covers this.

## Related work

- López et al., *Discovering Declarative Processes in Textual Descriptions using LLMs* (GenAI4PM 2025): LLMs turning text into DCR graphs.
- van der Aa, Di Ciccio, Leopold, Reijers: *Extracting Declarative Process Models from Natural Language* (CAiSE 2019): rule-based extraction of Declare constraints.
- Di Ciccio, Montali: *Declarative Process Specifications: Reasoning, Discovery, Monitoring* (Process Mining Handbook, 2022): the Declare templates used here.

## Author and licence

Srijan Mishra, B.Tech CSE, Dr. SPM International Institute of Information Technology, Naya Raipur, India. MIT licence (see `LICENSE`).
