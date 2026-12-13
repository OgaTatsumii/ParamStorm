# Scan Settings

Open with the **Settings** button on the toolbar.

| Field | Meaning |
|---|---|
| **Maximum concurrent requests** | How many requests are in flight at once (thread pool size). |
| **Unlimited (no rate limit)** | When ticked, send as fast as concurrency allows. |
| **Rate limit (requests / second)** | Global cap across the whole run; quick presets 10/15/20/30/50, or type any value. |
| **Assumed response time (ms)** | Only used to estimate throughput. |
| **Estimated throughput** | Live estimate = min(rate limit, threads × 1000 ÷ response time). |

## How the cap works
A global pacer spaces request starts by `1000 / rate` ms, so even with many threads the run
stays at about the chosen requests/second. With **Unlimited**, the real speed is bounded by
threads ÷ latency instead.

## Live throughput
While a scan runs, the `N req/s` label next to the progress bar shows the **measured** speed,
so you can compare it against the estimate.

## Tips
- Production-like target → set a rate limit (e.g. 10–20 req/s) to be gentle.
- Lab / crAPI → Unlimited with 15–30 threads is usually fine.
- OTP endpoints often have lockout/rate-limit; lower the rate accordingly.
