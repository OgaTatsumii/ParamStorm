# Building from Source

## Requirements
- JDK 17+ (JDK 21 recommended).
- The Gradle wrapper is included (`./gradlew`).

## Standard build (CI / healthy machines)
```bash
./gradlew test     # run unit tests
./gradlew jar      # -> build/libs/paramstorm.jar
```

## Windows AF_UNIX workaround
Some Windows builds ship a broken AF_UNIX implementation. Java NIO `Selector.open()` (used by
the Gradle daemon and test workers on JDK 16+) then fails with
`IOException: Unable to establish loopback connection`. Symptoms: `./gradlew` hangs/fails even
though `./gradlew --version` works.

Workaround used by the helper scripts:
- Run the Gradle **daemon on JDK 11** (its selector uses TCP loopback, which still works).
- **Fork JDK 21's `javac`** for compilation (javac doesn't open a selector) via
  `-Pparamstorm.jdk21Home=<jdk21>`.
- Run unit tests with the **JUnit Console** on JDK 21 (no Gradle worker, no selector).

```bash
./build.sh     # build the jar with the workaround
./test.sh      # run tests via the JUnit console
```

Edit the two JDK paths at the top of `build.sh` / `test.sh` for your machine.
The real fix is a Windows update that restores AF_UNIX; then the standard build works.

## Project layout
```
src/main/java/paramstorm/
  ParamStormExtension.java   entry point (Montoya)
  core/     pure logic: parsers, extractors, mutator, payloads, analyzer (unit-tested)
  engine/   FuzzEngine (HTTP), VariantGenerator, RatePacer
  ui/       Swing tab, renderers, panels
src/test/java/paramstorm/    JUnit 5 tests
```
Design: keep logic in `core` free of Montoya so it is unit-testable without Burp; the UI and
HTTP layers are thin adapters.

## CI / Releases
- **CI** (`.github/workflows/ci.yml`): builds and tests on every push/PR.
- **Release** (`.github/workflows/release.yml`): push a tag `vX.Y.Z` → builds the jar,
  attaches `paramstorm.jar` + `SHA256SUMS.txt`, and publishes a GitHub Release with
  auto-generated notes.

```bash
git tag v0.1.0 && git push origin v0.1.0   # triggers a release
```
