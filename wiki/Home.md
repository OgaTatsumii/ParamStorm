# ParamStorm Wiki

ParamStorm is a Burp Suite extension (Montoya API) that fuzzes every parameter of one or
many requests with special-character payloads and flags the interesting responses.

🇻🇳 Tiếng Việt: see **[VI-Home](VI-Home)**.

## Pages

- **[Getting Started](Getting-Started)** — install, load, first scan
- **[Payloads](Payloads)** — payload groups, custom lists, OTP/PIN testing, import
- **[Scan Settings](Scan-Settings)** — threads, rate limit, throughput estimate
- **[Markers & Selection](Markers-and-Selection)** — Intruder-style §position§ fuzzing
- **[Building from Source](Building-from-Source)** — Gradle, CI, the Windows AF_UNIX note

## What it does

- Multi-request fuzzing from the right-click menu.
- Auto parameter discovery for query, form-urlencoded, multipart, and JSON bodies, with
  safe per-location encoding (URL-encode / JSON-escape).
- Baseline-diff **+** cross-response **outlier** detection (HIT / OUTLIER / ERROR).
- 24+ editable payload groups, rate limiting, sortable/filterable results.

> ⚖️ **Ethical use only** — authorized targets, labs (OWASP crAPI), or permitted engagements.
