# ParamStorm

[![CI](https://github.com/OgaTatsumii/ParamStorm/actions/workflows/ci.yml/badge.svg)](https://github.com/OgaTatsumii/ParamStorm/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/OgaTatsumii/ParamStorm?include_prereleases)](https://github.com/OgaTatsumii/ParamStorm/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

A Burp Suite extension (Montoya API) that fuzzes **every parameter** of one or many
requests with special-character payloads, then flags the responses worth looking at —
so you don't have to hand-send requests to Intruder one by one.

> **Ethical use only.** ParamStorm is for authorized testing (your own apps, labs such
> as OWASP crAPI, or engagements you have permission for).

## Features

- **Multi-request fuzzing** — right-click several requests → *Send to ParamStorm* → fuzz them all.
- **Auto parameter discovery** — query string, form-urlencoded body, multipart, and JSON
  body (recursive). No need to pick the parameter type; encoding is applied automatically
  (URL-encode for query/form, JSON-escape for JSON) so payloads don't break the request.
- **Intruder-style position markers** — highlight any span and `Add §` to fuzz exactly there.
- **Rich payload library** — 24+ groups (SQLi, SSTI, Command, Path traversal, SSRF, XXE,
  NoSQL, Prototype pollution, CRLF, OTP/PIN testing, …), editable, with `.txt` import.
- **Anomaly detection** — baseline diff (status / length / time) plus cross-response
  outlier detection; HIT / OUTLIER / ERROR flags with color coding.
- **Scan settings** — concurrent requests + requests/second rate limit with quick presets
  and a live throughput estimate.
- **Sortable, filterable results** with native Burp request/response editors.

## Install

1. Download `paramstorm.jar` from the [latest release](https://github.com/OgaTatsumii/ParamStorm/releases/latest).
2. In Burp: **Extensions → Installed → Add → Extension type: Java → select the jar.**
3. Open the **ParamStorm** tab.

## Build from source

Requires JDK 17+.

```bash
./gradlew jar      # -> build/libs/paramstorm.jar
./gradlew test
```

> **Windows note:** some Windows builds ship a broken AF_UNIX that stops the Gradle daemon
> on JDK 17+. On such a machine use the helper scripts, which run the daemon on JDK 11 and
> fork JDK 21's `javac`:
> ```bash
> ./build.sh      # build the jar
> ./test.sh       # run unit tests via the JUnit console
> ```

## Usage (quick start)

1. In Proxy / Logger, select one or more requests → right-click → **Send to ParamStorm**.
2. (Optional) pick payload groups in the **Payloads** tab; tweak **Settings** (threads / rate).
3. Click **Start Fuzz**. Review HIT / OUTLIER rows; the request/response shows below.

See the **[Wiki](https://github.com/OgaTatsumii/ParamStorm/wiki)** for full docs (English & Tiếng Việt).

## License

[MIT](LICENSE) © Thinh Nguyen (OgaTatsumii)
