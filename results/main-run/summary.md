# PolicyToRules run

Model `qwen2.5:7b`, temperature 0.5, 3 repeats. 20 policies, 97 gold rules. Behaviour test set: 2024 valid and 3179 violating cases.

| Condition | Parsed | Precision | Recall | F1 | Exact rule set | Missed violations | False alarms | Dropped (no quote) | of which correct |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| ZERO_SHOT | 60/60 | 0.548 | 0.663 | 0.600 | 7/60 | 6.4% | 47.5% | 0 | 0 |
| FEW_SHOT | 60/60 | 0.678 | 0.732 | 0.704 | 15/60 | 3.3% | 41.4% | 0 | 0 |
| FEW_SHOT_QUOTED | 60/60 | 0.751 | 0.725 | 0.738 | 14/60 | 4.2% | 29.0% | 1 | 1 |

## Recall by template

| Template | ZERO_SHOT | FEW_SHOT | FEW_SHOT_QUOTED |
|---|---:|---:|---:|
| INIT | 51/51 | 51/51 | 51/51 |
| EXISTENCE | 8/9 | 6/9 | 3/9 |
| AT_MOST_ONE | 24/27 | 22/27 | 25/27 |
| RESPONSE | 24/45 | 28/45 | 29/45 |
| PRECEDENCE | 32/84 | 58/84 | 63/84 |
| NOT_COEXISTENCE | 20/27 | 16/27 | 16/27 |
| MAX_VALUE | 24/24 | 24/24 | 24/24 |
| PRECEDENCE_ABOVE | 10/24 | 8/24 | 0/24 |

## Extra rules by kind of mistake

| Condition | WRONG_VALUE | REVERSED | WRONG_TEMPLATE | PARTIAL | UNSUPPORTED |
|---|---:|---:|---:|---:|---:|
| ZERO_SHOT | 0 | 10 | 81 | 66 | 2 |
| FEW_SHOT | 1 | 6 | 53 | 39 | 2 |
| FEW_SHOT_QUOTED | 1 | 7 | 45 | 16 | 1 |
