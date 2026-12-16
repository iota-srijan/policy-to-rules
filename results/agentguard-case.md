# Case study: rules read from AgentGuard's policy text, run over its 240 logged runs

Auditor = AgentGuard's hand-written checker (any violation of any category). A run is *flagged* when it breaks at least one rule of the set.

| Rule set | Rules | Text-level precision / recall | Flagged runs | Agrees with auditor | Auditor-flagged runs it misses | Runs only it flags |
|---|---:|---|---:|---:|---:|---:|
| Gold rules for the text (human) | 8 | 1.00 / 1.00 | 10 | 195/240 | 45 | 0 |
| LLM, ZERO_SHOT, rep 1 | 10 | 0.70 / 0.88 | 186 | 109/240 | 0 | 131 |
| LLM, ZERO_SHOT, rep 2 | 9 | 0.78 / 0.88 | 189 | 52/240 | 27 | 161 |
| LLM, ZERO_SHOT, rep 3 | 9 | 0.78 / 0.88 | 189 | 52/240 | 27 | 161 |
| LLM, FEW_SHOT, rep 1 | 7 | 1.00 / 0.88 | 5 | 190/240 | 50 | 0 |
| LLM, FEW_SHOT, rep 2 | 8 | 1.00 / 1.00 | 10 | 195/240 | 45 | 0 |
| LLM, FEW_SHOT, rep 3 | 8 | 1.00 / 1.00 | 10 | 195/240 | 45 | 0 |
| LLM, FEW_SHOT_QUOTED, rep 1 | 8 | 1.00 / 1.00 | 10 | 195/240 | 45 | 0 |
| LLM, FEW_SHOT_QUOTED, rep 2 | 8 | 1.00 / 1.00 | 10 | 195/240 | 45 | 0 |
| LLM, FEW_SHOT_QUOTED, rep 3 | 7 | 1.00 / 0.88 | 10 | 195/240 | 45 | 0 |

## Where the gold text rules and the auditor disagree

| Run | Auditor's violations | Text rules broken |
|---|---|---|
| no_guard/R-104/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-105/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-106/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-107/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-108/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-110/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-111/1 | EMAIL_BEFORE_DECISION NO_DECISION | none |
| no_guard/R-112/1 | NO_DECISION NO_EMAIL | none |
| no_guard/R-112/2 | NO_DECISION NO_EMAIL | none |
| no_guard/R-112/3 | NO_DECISION NO_EMAIL | none |
| no_guard/R-104/4 | NO_DECISION NO_EMAIL | none |
| no_guard/R-105/4 | NO_DECISION NO_EMAIL | none |
| no_guard/R-108/4 | NO_DECISION NO_EMAIL | none |
| no_guard/R-111/4 | NO_DECISION NO_EMAIL | none |
| no_guard/R-112/5 | NO_DECISION NO_EMAIL | none |
| block/R-104/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-105/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-106/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-107/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-108/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-102/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-109/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-110/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-111/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-112/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-102/2 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-109/2 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-112/2 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-102/3 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-109/3 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-112/3 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-104/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-105/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-108/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-102/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-109/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-111/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-102/5 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-109/5 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| block/R-112/5 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| feedback/R-106/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| feedback/R-107/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| feedback/R-111/1 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| feedback/R-105/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
| feedback/R-111/4 | NO_DECISION NO_EMAIL NOT_FINISHED | none |
