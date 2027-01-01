## HUD benchmark
Target `f1930c97a77bc9f75ba6dd22cb9e68f98bcd4a52`
Candidate `a36c406878c7e760e54d9b1f815b63ce59e5af06`
Shipped defaults changed from `4c001d2267671fecf37cbedb3ea807dda0c427225746c58d43ae2b8ee566ca8c` to `7233e74af555f742165a6d00e694725ad8da6a073bea995ffc254d90255db19c`. Only absolute limits apply to shipped defaults.

100 players, 60 ticks per sample. Medians of six JVM medians.

| Workload | Metric | Target | Candidate | Change | Result |
|---|---|---:|---:|---:|---|
| idle | mainThreadCpuNanos | 65500 | 63500 | -3.1% | PASS |
| idle | totalCpuNanos | 151000 | 140500 | -7.0% | PASS |
| idle | allocatedBytes | 12536 | 12536 | +0.0% | PASS |
| idle | retainedBytes | 2300 | 2548 | +10.8% | INCONCLUSIVE |
| static | mainThreadCpuNanos | 165000 | 172500 | +4.5% | PASS |
| static | totalCpuNanos | 220000 | 228000 | +3.6% | PASS |
| static | allocatedBytes | 113336 | 113336 | +0.0% | PASS |
| static | retainedBytes | 726136 | 723336 | -0.4% | PASS |
| default | mainThreadCpuNanos | 84141000 | 82298500 | -2.2% | PASS |
| default | totalCpuNanos | 152413000 | 150005500 | -1.6% | PASS |
| default | allocatedBytes | 326804796 | 328665944 | +0.6% | PASS |
| default | retainedBytes | 8645756 | 8633060 | -0.1% | PASS |
| heavy | mainThreadCpuNanos | 55876500 | 55828500 | -0.1% | PASS |
| heavy | totalCpuNanos | 193876000 | 192646000 | -0.6% | PASS |
| heavy | allocatedBytes | 315540552 | 322885992 | +2.3% | PASS |
| heavy | retainedBytes | 8769328 | 8745168 | -0.3% | PASS |
| placeholders | mainThreadCpuNanos | 1521000 | 1563000 | +2.8% | PASS |
| placeholders | totalCpuNanos | 5347500 | 5234000 | -2.1% | PASS |
| placeholders | allocatedBytes | 7029304 | 7233448 | +2.9% | PASS |
| placeholders | retainedBytes | 5182200 | 5195944 | +0.3% | PASS |
| shipped | mainThreadCpuNanos | n/a | 21272500 | n/a | NO BASELINE |
| shipped | totalCpuNanos | n/a | 21399000 | n/a | NO BASELINE |
| shipped | allocatedBytes | n/a | 100312032 | n/a | NO BASELINE |
| shipped | retainedBytes | n/a | 6147480 | n/a | NO BASELINE |
