## HUD benchmark
Target `f9612d121e8c83bc90319e91dcb33e13f8be23ef`
Candidate `a36c406878c7e760e54d9b1f815b63ce59e5af06`

100 players, 60 ticks per sample. Medians of six JVM medians.

| Workload | Metric | Target | Candidate | Change | Result |
|---|---|---:|---:|---:|---|
| idle | mainThreadCpuNanos | 62000 | 63500 | +2.4% | PASS |
| idle | totalCpuNanos | 135000 | 140500 | +4.1% | PASS |
| idle | allocatedBytes | 12536 | 12536 | +0.0% | PASS |
| idle | retainedBytes | 2240 | 2548 | +13.7% | INCONCLUSIVE |
| static | mainThreadCpuNanos | 175000 | 172500 | -1.4% | PASS |
| static | totalCpuNanos | 233000 | 228000 | -2.1% | PASS |
| static | allocatedBytes | 113336 | 113336 | +0.0% | PASS |
| static | retainedBytes | 723372 | 723336 | -0.0% | PASS |
| default | mainThreadCpuNanos | 82443000 | 82298500 | -0.2% | PASS |
| default | totalCpuNanos | 147836000 | 150005500 | +1.5% | PASS |
| default | allocatedBytes | 328668960 | 328665944 | -0.0% | PASS |
| default | retainedBytes | 8632916 | 8633060 | +0.0% | PASS |
| heavy | mainThreadCpuNanos | 54422500 | 55828500 | +2.6% | PASS |
| heavy | totalCpuNanos | 189671500 | 192646000 | +1.6% | PASS |
| heavy | allocatedBytes | 322290792 | 322885992 | +0.2% | PASS |
| heavy | retainedBytes | 8745168 | 8745168 | +0.0% | PASS |
| placeholders | mainThreadCpuNanos | 1580000 | 1563000 | -1.1% | PASS |
| placeholders | totalCpuNanos | 5207000 | 5234000 | +0.5% | PASS |
| placeholders | allocatedBytes | 7231048 | 7233448 | +0.0% | PASS |
| placeholders | retainedBytes | 5195944 | 5195944 | +0.0% | PASS |
| shipped | mainThreadCpuNanos | 21653000 | 21272500 | -1.8% | PASS |
| shipped | totalCpuNanos | 21792000 | 21399000 | -1.8% | PASS |
| shipped | allocatedBytes | 100258560 | 100312032 | +0.1% | PASS |
| shipped | retainedBytes | 6147480 | 6147480 | +0.0% | PASS |
