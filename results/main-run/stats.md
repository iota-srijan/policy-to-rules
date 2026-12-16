# PolicyToRules statistics (main-run)

20 policies x 3 conditions x 3 repeats = 180 extractions. 95% CIs from a cluster bootstrap over policies (10,000 resamples).

## Per condition

| Condition | Precision | Recall | F1 | Missed violations | False alarms | Exact rule set | No behaviour error |
|---|---|---|---|---|---|---|---|
| zero-shot | 0.55 [0.47, 0.63] | 0.66 [0.59, 0.74] | 0.60 [0.52, 0.68] | 0.06 [0.04, 0.09] | 0.48 [0.37, 0.58] | 12% | 12% |
| few-shot | 0.68 [0.58, 0.77] | 0.73 [0.64, 0.82] | 0.70 [0.61, 0.80] | 0.03 [0.01, 0.06] | 0.41 [0.28, 0.54] | 25% | 32% |
| few-shot + quotes | 0.75 [0.67, 0.83] | 0.73 [0.64, 0.81] | 0.74 [0.65, 0.82] | 0.04 [0.02, 0.06] | 0.29 [0.19, 0.39] | 23% | 28% |

## Paired differences (second minus first)

| Comparison | Precision | Recall | F1 | Missed violations | False alarms |
|---|---|---|---|---|---|
| zero-shot -> few-shot | +0.13 [+0.04, +0.21]* | +0.07 [-0.01, +0.15] | +0.10 [+0.02, +0.18]* | -0.03 [-0.05, -0.01]* | -0.06 [-0.19, +0.07] |
| few-shot -> few-shot + quotes | +0.07 [+0.02, +0.13]* | -0.01 [-0.07, +0.05] | +0.03 [-0.02, +0.09] | +0.01 [-0.01, +0.03] | -0.12 [-0.23, -0.02]* |
| zero-shot -> few-shot + quotes | +0.20 [+0.12, +0.29]* | +0.06 [-0.01, +0.14] | +0.14 [+0.06, +0.22]* | -0.02 [-0.04, +0.00] | -0.19 [-0.32, -0.06]* |

`*` = the 95% interval excludes 0.

## The quote filter

Rules dropped because their quote was not in the text: 1, of which 1 were in fact correct gold rules.

## Text-level score vs behaviour

- Extractions that differ from gold as text but make no behaviour error on the test cases: 7/180.
- Extractions with at least one extra rule that still raise no false alarm: 7/142.
- Extractions missing at least one gold rule that still miss no violation: 38/136.

## Kinds of wrong rule (counts over all extractions)

| Condition | wrong_value | reversed | wrong_template | partial | unsupported | invalid (dropped by parser) |
|---|---:|---:|---:|---:|---:|---:|
| zero-shot | 0 | 10 | 81 | 66 | 2 | 19 |
| few-shot | 1 | 6 | 53 | 39 | 2 | 11 |
| few-shot + quotes | 1 | 7 | 45 | 16 | 1 | 14 |

## Two named mistakes (gold rules missed in this specific way)

| Condition | PRECEDENCE read as RESPONSE | RESPONSE read as PRECEDENCE | 'above v needs A' read as 'never above v' |
|---|---:|---:|---:|
| zero-shot | 33/84 | 16/45 | 9/24 |
| few-shot | 12/84 | 13/45 | 14/24 |
| few-shot + quotes | 15/84 | 10/45 | 17/24 |
