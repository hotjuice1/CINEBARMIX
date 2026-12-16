# HANDOFF 002 — measured structural evidence
Code commit: 4fae2f226e19440a7fdadb209c96782c68e02aa8
Baseline: 36d11a54119b0891924892ea44212848e35d7d28

Executed extracted production section() for all five sizes in a mocked DOM before IntersectionObserver delivery. No lost logical poster targets. Directly invoking deferred last-card materialization added exactly eight element nodes, preserving all poster shells.

| Cards | Before | After | Reduction |
|---:|---:|---:|---:|
| 100 | 1003 | 395 | 60.6% |
| 500 | 5003 | 1195 | 76.1% |
| 1000 | 10003 | 2195 | 78.1% |
| 2000 | 20003 | 4195 | 79.0% |
| 5000 | 50003 | 10195 | 79.6% |

These are structural element counts in a mocked DOM, NOT real browser DOM timing, hardware memory, or frame presentation. Real browser comparison is linked to code commit: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49771324678. Initial functional browser QA step PASS; performance step in progress at last inspection. Do not claim browser benchmark complete until job result and artifact are verified.

Owner head advanced independently to 473209e1ad922fd064ddf15254d9eff8958723d6 after start. Comparison shows only QA/workflow changes; runtime source unchanged. Review code commit separately from evidence commit. No owner branch or main writes by performance engineer.

Reproduce: node performance/catalog-structure.cjs 36d11a54119b0891924892ea44212848e35d7d28 4fae2f226e19440a7fdadb209c96782c68e02aa8
