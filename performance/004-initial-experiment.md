# 004 initial experiment — rejected poster batching

Initial code: 98945adb4e37d099a0967140213670bdf93a64bf
Matrix PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49774609970
Threshold/menu PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49774848819
Artwork trace PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49775133922

Three poster starts per animation frame reduced early image count and improved a few RAF cells, but delayed completion of visible artwork. Under CPU4, first complete artwork took 260.7 → 314.4 ms at 1080p and 688.0 → 1356.9 ms at 4K. In 4K, trace decode event duration sum increased 135.1 → 252.0 ms and raster 3442.4 → 4583.6 ms. These are aggregate trace durations across possibly overlapping threads, not elapsed decode time or physical GPU utilization. First/tail screenshots pixel-identical in both widths after full load. Reject batching; retain original async decode and empty URL early exit only.

Threshold sweep: compare partial vs window mode using same initial code, 3 repeated renders and 24 input events per mode/size. In 4K CPU4, 100/160 favored partial by RAF p95 (116.7 vs 200.1 and 116.8 vs 133.4 ms); 200 favored window (183.3 vs 116.8 ms). FHD CPU4 often favored window; plain scenarios mixed. Provisional threshold 200, not universal optimum. The revised candidate is re-tested separately.

Raw evidence: performance/004-initial-experiment.json. Initial diagnostic APK is superseded; use revised APK after validation.
