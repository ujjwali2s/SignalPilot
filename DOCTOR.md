# Network Doctor 2.0 · v0.11 alpha

**Home → Diagnose My Internet** opens a live offline estimate and a count of recent route changes and Android validation losses. The window covers up to 30 foreground samples. It restarts on foreground entry. It can miss brief changes.

**Test → Run internet test → View diagnosis** gives the measured assessment. The test sends synthetic data to Cloudflare only after a tap. Expect about 2.5 MB plus overhead. A diagnosis does not start another transfer. Each test checks the selected Android network and mobile subscription where available. Tests interrupted by detected route changes, failed validation or cancellation do not replace the last completed result.

**Compare** shows the last two completed runs, their connection types and timestamps. Record a baseline, change one condition, then repeat. Try a different room or a quieter time. Select the same goal to compare both runs. A positive score delta means the second run scored higher. Lower latency, jitter and DNS times are better. Do not attribute a difference to one particular intervention without repeat tests.

The app keeps only the latest two Doctor results in the activity ViewModel, with no SIM ID, network name or operator. Clear them from the measured report. The SIM comparison and opt-in Developer Mode use separate storage and clearing controls. The Home signal score and developer telemetry score remain offline estimates. A previous test is never silently blended with the current connection.

## Scoring

These are provisional product heuristics for a quick test. They do not predict actual game lag, video quality or a particular service's requirements. Profile changes recalculate locally.

| Factor | Everyday weight | Gaming weight | Video calls weight |
| --- | ---: | ---: | ---: |
| Offline radio estimate at test end | 20 | 10 | 10 |
| Median probe delay | 15 | 35 | 15 |
| Jitter | 10 | 25 | 20 |
| Successful probe percentage | 15 | 20 | 20 |
| DNS lookup | 10 | 2 | 5 |
| Download | 20 | 5 | 10 |
| Upload | 10 | 3 | 20 |

| Target | Everyday | Gaming | Video calls |
| --- | ---: | ---: | ---: |
| Latency below, ms | 150 | 60 | 120 |
| Jitter below, ms | 30 | 15 | 30 |
| Download at least, Mbps | 5 | 2 | 4 |
| Upload at least, Mbps | 1 | 1 | 3 |

- Delay and jitter score 100 below the target, 55 from target to below twice the target, and 15 otherwise. DNS uses 200 and 500 ms. A single DNS lookup can be cached.
- Transfer rates score 100 at or above target, 55 at half target or better, and 15 below half. Short tests include setup costs.
- Probes score 100 when all succeed, 45 when at least 80% succeed with some misses, and 0 otherwise. TCP connection failures are not packet loss. When TCP is used, failed ICMP attempts are excluded.
- The signal component uses the [offline radio estimate](README.md). All available ratings are averaged using the weights above and rounded. Missing measurements carry no weight. Timing, jitter and probe response data are required for all profiles. Everyday and Video calls also require both transfers. An incomplete result can still expose individual issues.
- Score differences require matching factors, profile and probe method. Timing changes are hidden for mixed protocols. Throughput and DNS may remain comparable. Two Wi-Fi tests may use different routers.

## Evidence and recommendations

High confidence describes a directly observed symptom such as failed probes or a weak reading. Medium confidence indicates an interpretation of a short test. Low confidence marks a hypothesis. These are qualitative labels, not calibrated probabilities.

A strong signal with low download rate and high or variable delay flags possible congestion. Low cellular quality flags possible interference. Neither proves a cause. Server load, path selection, obstacles and reporting delays can produce similar results. Confirm with repeated measurements under controlled conditions.

## Kotlin SDK

Use `Checkup.capture(timeMs, snapshot, performance)` with a validated end-of-test snapshot from the same connection. Call `assess(Goal.GAMING)`, `assess(Goal.CALL)` or `assess(Goal.GENERAL)`. Pass two assessments for the same profile to `compareChecks(before, after)`. The SDK retains no history on its own.
