# ParamStorm — Milestone 1 Implementation Plan (Query-param vertical slice)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Một Burp extension chạy được đầu-cuối: chọn nhiều request → bóc **query param** → bắn payload ký tự đặc biệt (replace/append/remove) → phát hiện response đáng nghi bằng baseline-diff + outlier → hiển thị trên tab A+B.

**Architecture:** Tách logic thuần (package `paramstorm.core`) khỏi Montoya để unit-test không cần Burp; `paramstorm.engine` bắn HTTP; `paramstorm.ui` là Swing. Milestone 1 chỉ làm **query param** để có vertical slice chạy được; form/JSON/cookie/header ở Milestone 2.

**Tech Stack:** Java 17, Gradle (Kotlin DSL), Montoya API `2023.12.1`, JUnit 5.

---

## Cấu trúc file (Milestone 1)

```
FuzzingRequest/
├── build.gradle.kts
├── settings.gradle.kts
├── src/main/java/paramstorm/
│   ├── ParamStormExtension.java        (entry point Montoya)
│   ├── core/
│   │   ├── MutationType.java
│   │   ├── ParamLocation.java
│   │   ├── FuzzPoint.java
│   │   ├── RequestParts.java
│   │   ├── QueryParamExtractor.java
│   │   ├── RequestMutator.java
│   │   ├── PayloadStore.java
│   │   ├── FuzzResult.java
│   │   └── Analyzer.java
│   ├── engine/
│   │   ├── Variant.java
│   │   ├── VariantGenerator.java
│   │   └── FuzzEngine.java
│   └── ui/
│       ├── ParamStormTab.java
│       └── SendToContextMenu.java
└── src/test/java/paramstorm/core/
    ├── RequestPartsTest.java
    ├── QueryParamExtractorTest.java
    ├── RequestMutatorTest.java
    ├── PayloadStoreTest.java
    └── AnalyzerTest.java
```

---

## Task 0: Gradle scaffold + extension load được vào Burp

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `src/main/java/paramstorm/ParamStormExtension.java`

- [ ] **Step 1: Tạo `settings.gradle.kts`**

```kotlin
rootProject.name = "paramstorm"
```

- [ ] **Step 2: Tạo `build.gradle.kts`**

```kotlin
plugins {
    java
}

group = "paramstorm"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    compileOnly("net.portswigger.burp.extensions:montoya-api:2023.12.1")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}

// Máy chỉ có JDK 26; biên dịch ra bytecode Java 17 (tương thích Burp) bằng chính JDK 26.
tasks.withType<JavaCompile> {
    options.release.set(17)
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName.set("paramstorm.jar")
}
```

- [ ] **Step 3: Tạo entry point `ParamStormExtension.java`**

```java
package paramstorm;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;

public class ParamStormExtension implements BurpExtension {
    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("ParamStorm");
        api.logging().logToOutput("ParamStorm loaded");
    }
}
```

- [ ] **Step 4: Build**

Run: `./gradlew jar`
Expected: BUILD SUCCESSFUL, file `build/libs/paramstorm.jar` xuất hiện.

- [ ] **Step 5: Verify thủ công trong Burp**

Burp → Extensions → Installed → Add → Extension type: Java → chọn `build/libs/paramstorm.jar`.
Expected: tab Output hiện `ParamStorm loaded`, không lỗi.

- [ ] **Step 6: Commit**

```bash
git add settings.gradle.kts build.gradle.kts src/main/java/paramstorm/ParamStormExtension.java
git commit -m "feat: gradle scaffold + loadable Montoya extension"
```

---

## Task 1: Core model — MutationType, ParamLocation, FuzzPoint

**Files:**
- Create: `src/main/java/paramstorm/core/MutationType.java`
- Create: `src/main/java/paramstorm/core/ParamLocation.java`
- Create: `src/main/java/paramstorm/core/FuzzPoint.java`

- [ ] **Step 1: Tạo `MutationType.java`**

```java
package paramstorm.core;

public enum MutationType {
    REPLACE,  // thay value = payload
    APPEND,   // nối payload vào cuối value gốc
    REMOVE    // xóa hẳn param
}
```

- [ ] **Step 2: Tạo `ParamLocation.java`**

```java
package paramstorm.core;

public enum ParamLocation {
    QUERY, FORM_BODY, JSON_BODY, COOKIE, HEADER
}
```

- [ ] **Step 3: Tạo `FuzzPoint.java` (record bất biến)**

```java
package paramstorm.core;

/** Một điểm có thể fuzz: vị trí + tên param + value gốc. */
public record FuzzPoint(ParamLocation location, String name, String originalValue) {
}
```

- [ ] **Step 4: Commit**

```bash
git add src/main/java/paramstorm/core/MutationType.java src/main/java/paramstorm/core/ParamLocation.java src/main/java/paramstorm/core/FuzzPoint.java
git commit -m "feat(core): add MutationType, ParamLocation, FuzzPoint model"
```

---

## Task 2: RequestParts — parse & dựng lại raw request

**Files:**
- Create: `src/main/java/paramstorm/core/RequestParts.java`
- Test: `src/test/java/paramstorm/core/RequestPartsTest.java`

- [ ] **Step 1: Viết test thất bại**

```java
package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestPartsTest {

    private static final String RAW =
            "GET /search?q=abc&id=1 HTTP/1.1\r\n" +
            "Host: example.com\r\n" +
            "Cookie: session=xyz\r\n" +
            "\r\n";

    @Test
    void parsesRequestLineHeadersAndEmptyBody() {
        RequestParts p = RequestParts.parse(RAW);
        assertEquals("GET /search?q=abc&id=1 HTTP/1.1", p.requestLine());
        assertEquals(2, p.headers().size());
        assertEquals("Host: example.com", p.headers().get(0));
        assertEquals("", p.body());
    }

    @Test
    void roundTripsBackToOriginal() {
        RequestParts p = RequestParts.parse(RAW);
        assertEquals(RAW, p.toRaw());
    }

    @Test
    void parsesBody() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\n\r\nname=joe";
        RequestParts p = RequestParts.parse(raw);
        assertEquals("name=joe", p.body());
        assertEquals(raw, p.toRaw());
    }
}
```

- [ ] **Step 2: Chạy test để chắc chắn fail**

Run: `./gradlew test --tests paramstorm.core.RequestPartsTest`
Expected: FAIL — `RequestParts` chưa tồn tại (compile error).

- [ ] **Step 3: Viết `RequestParts.java`**

```java
package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Tách raw HTTP request thành: requestLine, headers, body — và dựng lại nguyên bản.
 * Dùng CRLF chuẩn HTTP. Body giữ nguyên phần sau dòng trống đầu tiên.
 */
public final class RequestParts {
    private final String requestLine;
    private final List<String> headers;
    private final String body;

    private RequestParts(String requestLine, List<String> headers, String body) {
        this.requestLine = requestLine;
        this.headers = headers;
        this.body = body;
    }

    public static RequestParts parse(String raw) {
        int headerEnd = raw.indexOf("\r\n\r\n");
        String head;
        String body;
        if (headerEnd >= 0) {
            head = raw.substring(0, headerEnd);
            body = raw.substring(headerEnd + 4);
        } else {
            head = raw;
            body = "";
        }
        String[] lines = head.split("\r\n", -1);
        String requestLine = lines[0];
        List<String> headers = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            headers.add(lines[i]);
        }
        return new RequestParts(requestLine, headers, body);
    }

    public String requestLine() { return requestLine; }
    public List<String> headers() { return headers; }
    public String body() { return body; }

    public RequestParts withRequestLine(String newLine) {
        return new RequestParts(newLine, headers, body);
    }

    public String toRaw() {
        StringBuilder sb = new StringBuilder(requestLine);
        for (String h : headers) {
            sb.append("\r\n").append(h);
        }
        sb.append("\r\n\r\n").append(body);
        return sb.toString();
    }
}
```

- [ ] **Step 4: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.core.RequestPartsTest`
Expected: PASS (3 test).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/paramstorm/core/RequestParts.java src/test/java/paramstorm/core/RequestPartsTest.java
git commit -m "feat(core): add RequestParts parser with round-trip"
```

---

## Task 3: QueryParamExtractor — bóc query param

**Files:**
- Create: `src/main/java/paramstorm/core/QueryParamExtractor.java`
- Test: `src/test/java/paramstorm/core/QueryParamExtractorTest.java`

- [ ] **Step 1: Viết test thất bại**

```java
package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class QueryParamExtractorTest {

    @Test
    void extractsEachQueryParam() {
        RequestParts req = RequestParts.parse(
                "GET /search?q=abc&id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
        List<FuzzPoint> points = new QueryParamExtractor().extract(req);

        assertEquals(2, points.size());
        assertEquals(ParamLocation.QUERY, points.get(0).location());
        assertEquals("q", points.get(0).name());
        assertEquals("abc", points.get(0).originalValue());
        assertEquals("id", points.get(1).name());
        assertEquals("1", points.get(1).originalValue());
    }

    @Test
    void noQueryReturnsEmpty() {
        RequestParts req = RequestParts.parse("GET /home HTTP/1.1\r\nHost: x\r\n\r\n");
        assertTrue(new QueryParamExtractor().extract(req).isEmpty());
    }
}
```

- [ ] **Step 2: Chạy test để fail**

Run: `./gradlew test --tests paramstorm.core.QueryParamExtractorTest`
Expected: FAIL — `QueryParamExtractor` chưa tồn tại.

- [ ] **Step 3: Viết `QueryParamExtractor.java`**

```java
package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/** Bóc các param trong query string của request line: METHOD PATH?a=1&b=2 HTTP/1.1 */
public final class QueryParamExtractor {

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        String[] parts = req.requestLine().split(" ");
        if (parts.length < 2) {
            return points;
        }
        String target = parts[1];
        int q = target.indexOf('?');
        if (q < 0 || q == target.length() - 1) {
            return points;
        }
        String query = target.substring(q + 1);
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            points.add(new FuzzPoint(ParamLocation.QUERY, name, value));
        }
        return points;
    }
}
```

- [ ] **Step 4: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.core.QueryParamExtractorTest`
Expected: PASS (2 test).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/paramstorm/core/QueryParamExtractor.java src/test/java/paramstorm/core/QueryParamExtractorTest.java
git commit -m "feat(core): add QueryParamExtractor"
```

---

## Task 4: RequestMutator — thay/append/xóa query param

**Files:**
- Create: `src/main/java/paramstorm/core/RequestMutator.java`
- Test: `src/test/java/paramstorm/core/RequestMutatorTest.java`

- [ ] **Step 1: Viết test thất bại**

```java
package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestMutatorTest {

    private RequestParts req() {
        return RequestParts.parse("GET /search?q=abc&id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
    }

    @Test
    void replaceChangesOnlyTargetValue() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REPLACE, "%00");
        assertTrue(out.startsWith("GET /search?q=abc&id=%00 HTTP/1.1"));
    }

    @Test
    void appendKeepsOriginalValue() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.APPEND, "'");
        assertTrue(out.startsWith("GET /search?q=abc&id=1' HTTP/1.1"));
    }

    @Test
    void removeDropsTheParam() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REMOVE, "");
        assertTrue(out.startsWith("GET /search?q=abc HTTP/1.1"));
    }
}
```

- [ ] **Step 2: Chạy test để fail**

Run: `./gradlew test --tests paramstorm.core.RequestMutatorTest`
Expected: FAIL — `RequestMutator` chưa tồn tại.

- [ ] **Step 3: Viết `RequestMutator.java`**

```java
package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/** Dựng lại raw request sau khi thay/append/xóa một query param. */
public final class RequestMutator {

    public String mutate(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        if (point.location() != ParamLocation.QUERY) {
            throw new IllegalArgumentException("Milestone 1 chỉ hỗ trợ QUERY");
        }
        String[] parts = req.requestLine().split(" ");
        String target = parts[1];
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        String query = q < 0 ? "" : target.substring(q + 1);

        List<String> rebuilt = new ArrayList<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            if (!name.equals(point.name())) {
                rebuilt.add(pair);
                continue;
            }
            switch (type) {
                case REPLACE -> rebuilt.add(name + "=" + payload);
                case APPEND -> rebuilt.add(name + "=" + value + payload);
                case REMOVE -> { /* bỏ qua param này */ }
            }
        }
        String newQuery = String.join("&", rebuilt);
        String newTarget = newQuery.isEmpty() ? path : path + "?" + newQuery;
        parts[1] = newTarget;
        return req.withRequestLine(String.join(" ", parts)).toRaw();
    }
}
```

- [ ] **Step 4: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.core.RequestMutatorTest`
Expected: PASS (3 test).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/paramstorm/core/RequestMutator.java src/test/java/paramstorm/core/RequestMutatorTest.java
git commit -m "feat(core): add RequestMutator for query params"
```

---

## Task 5: PayloadStore — nhóm payload bật/tắt

**Files:**
- Create: `src/main/java/paramstorm/core/PayloadStore.java`
- Test: `src/test/java/paramstorm/core/PayloadStoreTest.java`

- [ ] **Step 1: Viết test thất bại**

```java
package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PayloadStoreTest {

    @Test
    void defaultHasSpecialCharsEnabled() {
        PayloadStore store = PayloadStore.withDefaults();
        List<String> active = store.activePayloads();
        assertTrue(active.contains("'"));
        assertTrue(active.contains("%00"));
    }

    @Test
    void disablingGroupRemovesItsPayloads() {
        PayloadStore store = PayloadStore.withDefaults();
        store.setGroupEnabled("Null byte", false);
        assertFalse(store.activePayloads().contains("%00"));
        assertTrue(store.activePayloads().contains("'"));
    }
}
```

- [ ] **Step 2: Chạy test để fail**

Run: `./gradlew test --tests paramstorm.core.PayloadStoreTest`
Expected: FAIL — `PayloadStore` chưa tồn tại.

- [ ] **Step 3: Viết `PayloadStore.java`** (Milestone 1: nhóm dựng sẵn trong code; Milestone 3 sẽ load từ file JSON)

```java
package paramstorm.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Quản lý các nhóm payload, bật/tắt từng nhóm. */
public final class PayloadStore {

    private final Map<String, List<String>> groups = new LinkedHashMap<>();
    private final Map<String, Boolean> enabled = new LinkedHashMap<>();

    public static PayloadStore withDefaults() {
        PayloadStore s = new PayloadStore();
        s.addGroup("Special chars", List.of(
                "'", "\"", "`", "<", ">", "{", "}", "[", "]", "|", "\\", ";", "&", "$"));
        s.addGroup("SQL Injection", List.of(
                "' OR 1=1--", "' OR '1'='1", "\") OR (\"1\"=\"1", "' AND SLEEP(5)-- -"));
        s.addGroup("Null byte", List.of("%00", "\\x00", "%2500"));
        s.addGroup("CRLF", List.of("%0d%0a", "%0a", "%0d", "%250d%250a"));
        return s;
    }

    public void addGroup(String name, List<String> payloads) {
        groups.put(name, new ArrayList<>(payloads));
        enabled.put(name, true);
    }

    public void setGroupEnabled(String name, boolean on) {
        enabled.put(name, on);
    }

    public List<String> activePayloads() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : groups.entrySet()) {
            if (Boolean.TRUE.equals(enabled.get(e.getKey()))) {
                out.addAll(e.getValue());
            }
        }
        return out;
    }

    public List<String> groupNames() {
        return new ArrayList<>(groups.keySet());
    }
}
```

- [ ] **Step 4: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.core.PayloadStoreTest`
Expected: PASS (2 test).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/paramstorm/core/PayloadStore.java src/test/java/paramstorm/core/PayloadStoreTest.java
git commit -m "feat(core): add PayloadStore with toggleable groups"
```

---

## Task 6: FuzzResult + Analyzer baseline-diff

**Files:**
- Create: `src/main/java/paramstorm/core/FuzzResult.java`
- Create: `src/main/java/paramstorm/core/Analyzer.java`
- Test: `src/test/java/paramstorm/core/AnalyzerTest.java`

- [ ] **Step 1: Viết test thất bại (baseline-diff)**

```java
package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnalyzerTest {

    private FuzzResult result(int status, int length, long timeMs) {
        FuzzResult r = new FuzzResult();
        r.setStatus(status);
        r.setLength(length);
        r.setTimeMs(timeMs);
        return r;
    }

    @Test
    void statusChangeIsHit() {
        FuzzResult base = result(200, 1000, 100);
        FuzzResult cand = result(500, 1000, 100);
        new Analyzer().markBaselineDiff(base, cand);
        assertTrue(cand.isHit());
    }

    @Test
    void bigLengthDeltaIsHit() {
        FuzzResult base = result(200, 1000, 100);
        FuzzResult cand = result(200, 300, 100);   // giảm 70%
        new Analyzer().markBaselineDiff(base, cand);
        assertTrue(cand.isHit());
    }

    @Test
    void slowResponseIsHit() {
        FuzzResult base = result(200, 1000, 100);
        FuzzResult cand = result(200, 1000, 5200);  // chậm hơn 5s
        new Analyzer().markBaselineDiff(base, cand);
        assertTrue(cand.isHit());
    }

    @Test
    void similarResponseIsNotHit() {
        FuzzResult base = result(200, 1000, 100);
        FuzzResult cand = result(200, 1010, 120);
        new Analyzer().markBaselineDiff(base, cand);
        assertFalse(cand.isHit());
    }
}
```

- [ ] **Step 2: Chạy test để fail**

Run: `./gradlew test --tests paramstorm.core.AnalyzerTest`
Expected: FAIL — `FuzzResult` / `Analyzer` chưa tồn tại.

- [ ] **Step 3: Viết `FuzzResult.java`**

```java
package paramstorm.core;

/** Kết quả một lần bắn: metadata + số đo response + cờ phát hiện. */
public final class FuzzResult {
    private String requestLabel = "";   // vd "GET /search"
    private FuzzPoint point;
    private MutationType mutation;
    private String payload = "";
    private int status;
    private int length;
    private int words;
    private int lines;
    private long timeMs;
    private boolean hit;
    private boolean outlier;

    public String requestLabel() { return requestLabel; }
    public void setRequestLabel(String v) { this.requestLabel = v; }
    public FuzzPoint point() { return point; }
    public void setPoint(FuzzPoint v) { this.point = v; }
    public MutationType mutation() { return mutation; }
    public void setMutation(MutationType v) { this.mutation = v; }
    public String payload() { return payload; }
    public void setPayload(String v) { this.payload = v; }
    public int status() { return status; }
    public void setStatus(int v) { this.status = v; }
    public int length() { return length; }
    public void setLength(int v) { this.length = v; }
    public int words() { return words; }
    public void setWords(int v) { this.words = v; }
    public int lines() { return lines; }
    public void setLines(int v) { this.lines = v; }
    public long timeMs() { return timeMs; }
    public void setTimeMs(long v) { this.timeMs = v; }
    public boolean isHit() { return hit; }
    public void setHit(boolean v) { this.hit = v; }
    public boolean isOutlier() { return outlier; }
    public void setOutlier(boolean v) { this.outlier = v; }
}
```

- [ ] **Step 4: Viết `Analyzer.java` (chỉ baseline-diff ở task này)**

```java
package paramstorm.core;

import java.util.List;

/** Phát hiện response đáng nghi: baseline-diff (task 6) + outlier (task 7). */
public final class Analyzer {

    private static final double LENGTH_DELTA_THRESHOLD = 0.30; // 30%
    private static final long TIME_THRESHOLD_MS = 4000;

    public void markBaselineDiff(FuzzResult baseline, FuzzResult candidate) {
        if (candidate.status() != baseline.status()) {
            candidate.setHit(true);
            return;
        }
        int baseLen = Math.max(baseline.length(), 1);
        double delta = Math.abs(candidate.length() - baseLen) / (double) baseLen;
        if (delta > LENGTH_DELTA_THRESHOLD) {
            candidate.setHit(true);
            return;
        }
        if (candidate.timeMs() - baseline.timeMs() > TIME_THRESHOLD_MS) {
            candidate.setHit(true);
        }
    }

    // detectOutliers thêm ở Task 7
    public void detectOutliers(List<FuzzResult> perParamResults) {
        // implement ở Task 7
    }
}
```

- [ ] **Step 5: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.core.AnalyzerTest`
Expected: PASS (4 test).

- [ ] **Step 6: Commit**

```bash
git add src/main/java/paramstorm/core/FuzzResult.java src/main/java/paramstorm/core/Analyzer.java src/test/java/paramstorm/core/AnalyzerTest.java
git commit -m "feat(core): add FuzzResult + baseline-diff detection"
```

---

## Task 7: Analyzer — outlier detection (so response với nhau)

**Files:**
- Modify: `src/main/java/paramstorm/core/Analyzer.java` (thay thân `detectOutliers`)
- Test: `src/test/java/paramstorm/core/AnalyzerTest.java` (thêm test)

- [ ] **Step 1: Thêm test thất bại vào `AnalyzerTest.java`**

```java
    @Test
    void uniqueSignatureInGroupIsOutlier() {
        java.util.List<FuzzResult> group = new java.util.ArrayList<>();
        // 4 response giống nhau (200, ~1000) + 1 con lạc loài (200, 90)
        group.add(result(200, 1000, 100));
        group.add(result(200, 1004, 100));
        group.add(result(200, 998, 100));
        group.add(result(200, 1002, 100));
        FuzzResult odd = result(200, 90, 100);
        group.add(odd);

        new Analyzer().detectOutliers(group);

        assertTrue(odd.isOutlier());
        assertFalse(group.get(0).isOutlier());
    }

    @Test
    void smallGroupHasNoOutlier() {
        java.util.List<FuzzResult> group = new java.util.ArrayList<>();
        group.add(result(200, 1000, 100));
        group.add(result(200, 90, 100));
        new Analyzer().detectOutliers(group);
        assertFalse(group.get(0).isOutlier());
        assertFalse(group.get(1).isOutlier());
    }
```

- [ ] **Step 2: Chạy test để fail**

Run: `./gradlew test --tests paramstorm.core.AnalyzerTest`
Expected: FAIL — `uniqueSignatureInGroupIsOutlier` fail (detectOutliers rỗng).

- [ ] **Step 3: Thay thân `detectOutliers` trong `Analyzer.java`**

```java
    /**
     * Gom response theo "chữ ký" (status + length làm tròn theo bucket).
     * Trong một nhóm >= 5 response, chữ ký nào chỉ xuất hiện đúng 1 lần → outlier.
     */
    public void detectOutliers(List<FuzzResult> perParamResults) {
        if (perParamResults.size() < 5) {
            return;
        }
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (FuzzResult r : perParamResults) {
            counts.merge(signature(r), 1, Integer::sum);
        }
        for (FuzzResult r : perParamResults) {
            if (counts.get(signature(r)) == 1) {
                r.setOutlier(true);
            }
        }
    }

    private String signature(FuzzResult r) {
        int bucket = r.length() / 32;   // gộp chênh lệch nhỏ
        return r.status() + ":" + bucket;
    }
```

- [ ] **Step 4: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.core.AnalyzerTest`
Expected: PASS (6 test).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/paramstorm/core/Analyzer.java src/test/java/paramstorm/core/AnalyzerTest.java
git commit -m "feat(core): add cross-response outlier detection"
```

---

## Task 8: VariantGenerator — sinh biến thể (logic thuần)

**Files:**
- Create: `src/main/java/paramstorm/engine/Variant.java`
- Create: `src/main/java/paramstorm/engine/VariantGenerator.java`
- Test: `src/test/java/paramstorm/engine/VariantGeneratorTest.java`

- [ ] **Step 1: Viết test thất bại**

```java
package paramstorm.engine;

import org.junit.jupiter.api.Test;
import paramstorm.core.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class VariantGeneratorTest {

    @Test
    void generatesReplaceAppendRemovePerPayloadPlusBaseline() {
        RequestParts req = RequestParts.parse("GET /s?id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
        List<FuzzPoint> points = new QueryParamExtractor().extract(req);
        List<String> payloads = List.of("'", "%00");

        List<Variant> variants = new VariantGenerator().generate(req, points, payloads);

        // 1 param: REMOVE (1) + (REPLACE+APPEND) x 2 payload (4) = 5, không tính baseline ở đây
        assertEquals(5, variants.size());
        assertTrue(variants.stream().anyMatch(v ->
                v.mutation() == MutationType.REPLACE && v.payload().equals("'")));
        assertTrue(variants.stream().anyMatch(v -> v.mutation() == MutationType.REMOVE));
    }
}
```

- [ ] **Step 2: Chạy test để fail**

Run: `./gradlew test --tests paramstorm.engine.VariantGeneratorTest`
Expected: FAIL — `Variant`/`VariantGenerator` chưa tồn tại.

- [ ] **Step 3: Viết `Variant.java`**

```java
package paramstorm.engine;

import paramstorm.core.FuzzPoint;
import paramstorm.core.MutationType;

/** Một request biến thể đã dựng sẵn (raw) + metadata để dựng FuzzResult. */
public record Variant(String rawRequest, FuzzPoint point, MutationType mutation, String payload) {
}
```

- [ ] **Step 4: Viết `VariantGenerator.java`**

```java
package paramstorm.engine;

import paramstorm.core.*;
import java.util.ArrayList;
import java.util.List;

/** Sinh biến thể: mỗi param × (REPLACE+APPEND cho từng payload) + 1 REMOVE. */
public final class VariantGenerator {

    private final RequestMutator mutator = new RequestMutator();

    public List<Variant> generate(RequestParts req, List<FuzzPoint> points, List<String> payloads) {
        List<Variant> variants = new ArrayList<>();
        for (FuzzPoint p : points) {
            for (String payload : payloads) {
                variants.add(new Variant(
                        mutator.mutate(req, p, MutationType.REPLACE, payload),
                        p, MutationType.REPLACE, payload));
                variants.add(new Variant(
                        mutator.mutate(req, p, MutationType.APPEND, payload),
                        p, MutationType.APPEND, payload));
            }
            variants.add(new Variant(
                    mutator.mutate(req, p, MutationType.REMOVE, ""),
                    p, MutationType.REMOVE, "(remove)"));
        }
        return variants;
    }
}
```

- [ ] **Step 5: Chạy test để pass**

Run: `./gradlew test --tests paramstorm.engine.VariantGeneratorTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/paramstorm/engine/Variant.java src/main/java/paramstorm/engine/VariantGenerator.java src/test/java/paramstorm/engine/VariantGeneratorTest.java
git commit -m "feat(engine): add VariantGenerator"
```

---

## Task 9: FuzzEngine — bắn HTTP qua Montoya (thread pool + delay)

**Files:**
- Create: `src/main/java/paramstorm/engine/FuzzEngine.java`

*(Không unit-test lớp này vì nó phụ thuộc Montoya HTTP thật; kiểm chứng bằng manual test ở Task 12. Logic thuần đã được test ở Task 8.)*

- [ ] **Step 1: Viết `FuzzEngine.java`**

```java
package paramstorm.engine;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import paramstorm.core.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Bắn baseline + toàn bộ variant qua Montoya, dựng FuzzResult, chạy Analyzer. */
public final class FuzzEngine {

    private final MontoyaApi api;
    private final int threads;
    private final long delayMs;

    public FuzzEngine(MontoyaApi api, int threads, long delayMs) {
        this.api = api;
        this.threads = threads;
        this.delayMs = delayMs;
    }

    /**
     * @param rawBaseline raw request gốc
     * @param service     đích HTTP (host/port/tls) lấy từ request gốc trong Burp
     * @param onResult    callback mỗi khi có 1 FuzzResult (để UI cập nhật dần)
     */
    public void run(String rawBaseline, HttpService service, Consumer<FuzzResult> onResult) {
        RequestParts req = RequestParts.parse(rawBaseline);
        List<FuzzPoint> points = new QueryParamExtractor().extract(req);
        List<String> payloads = PayloadStore.withDefaults().activePayloads();
        List<Variant> variants = new VariantGenerator().generate(req, points, payloads);
        Analyzer analyzer = new Analyzer();

        String label = req.requestLine();
        FuzzResult baseline = send(rawBaseline, service, null, null, "", label);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<FuzzResult>> futures = new ArrayList<>();
        for (Variant v : variants) {
            futures.add(pool.submit(() -> {
                if (delayMs > 0) {
                    Thread.sleep(delayMs);
                }
                return send(v.rawRequest(), service, v.point(), v.mutation(), v.payload(), label);
            }));
        }
        pool.shutdown();

        // Gom theo param để chạy outlier
        java.util.Map<String, List<FuzzResult>> byParam = new java.util.LinkedHashMap<>();
        for (Future<FuzzResult> f : futures) {
            try {
                FuzzResult r = f.get();
                analyzer.markBaselineDiff(baseline, r);
                if (r.point() != null) {
                    byParam.computeIfAbsent(r.point().name(), k -> new ArrayList<>()).add(r);
                }
                onResult.accept(r);
            } catch (InterruptedException | ExecutionException e) {
                api.logging().logToError("Variant failed: " + e.getMessage());
            }
        }
        for (List<FuzzResult> group : byParam.values()) {
            analyzer.detectOutliers(group);
        }
    }

    private FuzzResult send(String raw, HttpService service, FuzzPoint point,
                            MutationType mutation, String payload, String label) {
        HttpRequest request = HttpRequest.httpRequest(service, ByteArray.byteArray(raw));
        long start = System.currentTimeMillis();
        HttpResponse response = api.http().sendRequest(request).response();
        long elapsed = System.currentTimeMillis() - start;

        FuzzResult r = new FuzzResult();
        r.setRequestLabel(label);
        r.setPoint(point);
        r.setMutation(mutation);
        r.setPayload(payload);
        r.setTimeMs(elapsed);
        if (response != null) {
            String body = response.bodyToString();
            r.setStatus(response.statusCode());
            r.setLength(body.length());
            r.setWords(body.isBlank() ? 0 : body.trim().split("\\s+").length);
            r.setLines((int) body.chars().filter(c -> c == '\n').count());
        }
        return r;
    }
}
```

- [ ] **Step 2: Build để chắc chắn compile**

Run: `./gradlew compileJava`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add src/main/java/paramstorm/engine/FuzzEngine.java
git commit -m "feat(engine): add FuzzEngine (Montoya HTTP + threadpool + analyzer wiring)"
```

---

## Task 10: Context menu — "Send to ParamStorm"

**Files:**
- Create: `src/main/java/paramstorm/ui/SendToContextMenu.java`

- [ ] **Step 1: Viết `SendToContextMenu.java`**

```java
package paramstorm.ui;

import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.ui.contextmenu.ContextMenuEvent;
import burp.api.montoya.ui.contextmenu.ContextMenuItemsProvider;

import javax.swing.*;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Thêm mục "Send to ParamStorm" vào menu chuột phải; đẩy request đã chọn cho tab. */
public final class SendToContextMenu implements ContextMenuItemsProvider {

    private final Consumer<List<HttpRequestResponse>> onSend;

    public SendToContextMenu(Consumer<List<HttpRequestResponse>> onSend) {
        this.onSend = onSend;
    }

    @Override
    public List<Component> provideMenuItems(ContextMenuEvent event) {
        List<HttpRequestResponse> selected = new ArrayList<>(event.selectedRequestResponses());
        if (selected.isEmpty()) {
            event.messageEditorRequestResponse().ifPresent(m -> selected.add(m.requestResponse()));
        }
        if (selected.isEmpty()) {
            return List.of();
        }
        JMenuItem item = new JMenuItem("Send to ParamStorm (" + selected.size() + ")");
        item.addActionListener(e -> onSend.accept(selected));
        return List.of(item);
    }
}
```

- [ ] **Step 2: Build**

Run: `./gradlew compileJava`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add src/main/java/paramstorm/ui/SendToContextMenu.java
git commit -m "feat(ui): add Send to ParamStorm context menu"
```

---

## Task 11: UI — tab A+B (cây trái + bảng phải + nút Start)

**Files:**
- Create: `src/main/java/paramstorm/ui/ParamStormTab.java`

- [ ] **Step 1: Viết `ParamStormTab.java`**

```java
package paramstorm.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.message.HttpRequestResponse;
import paramstorm.core.FuzzResult;
import paramstorm.engine.FuzzEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Tab chính: trái = cây request, phải = bảng kết quả. Nút Start bắn fuzz. */
public final class ParamStormTab {

    private final MontoyaApi api;
    private final JPanel root = new JPanel(new BorderLayout());
    private final DefaultMutableTreeNode treeRoot = new DefaultMutableTreeNode("Requests");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(treeRoot);
    private final JTree tree = new JTree(treeModel);
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"#", "Req", "Param", "Payload", "Status", "Length", "Words", "Time(ms)", "Flag"}, 0);
    private final JTable table = new JTable(tableModel);
    private final List<HttpRequestResponse> loaded = new ArrayList<>();

    public ParamStormTab(MontoyaApi api) {
        this.api = api;

        JButton start = new JButton("▶ Start Fuzz");
        start.addActionListener(e -> startFuzz());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bar.add(start);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(tree), new JScrollPane(table));
        split.setDividerLocation(280);

        root.add(bar, BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
    }

    public Component uiComponent() {
        return root;
    }

    /** Gọi từ context menu (đảm bảo chạy trên EDT). */
    public void addRequests(List<HttpRequestResponse> items) {
        SwingUtilities.invokeLater(() -> {
            for (HttpRequestResponse rr : items) {
                loaded.add(rr);
                treeRoot.add(new DefaultMutableTreeNode(
                        rr.request().method() + " " + rr.request().path()));
            }
            treeModel.reload();
        });
    }

    private void startFuzz() {
        List<HttpRequestResponse> snapshot = new ArrayList<>(loaded);
        if (snapshot.isEmpty()) {
            return;
        }
        // chạy nền để không đơ UI
        new Thread(() -> {
            FuzzEngine engine = new FuzzEngine(api, 15, 0);
            int[] counter = {0};
            for (HttpRequestResponse rr : snapshot) {
                engine.run(
                        rr.request().toString(),
                        rr.httpService(),
                        result -> addResultRow(++counter[0], result));
            }
        }, "paramstorm-fuzz").start();
    }

    private void addResultRow(int index, FuzzResult r) {
        String flag = r.isOutlier() ? "◆ outlier" : (r.isHit() ? "⚑ hit" : "");
        SwingUtilities.invokeLater(() -> tableModel.addRow(new Object[]{
                index,
                r.requestLabel(),
                r.point() == null ? "" : r.point().name(),
                r.payload(),
                r.status(),
                r.length(),
                r.words(),
                r.timeMs(),
                flag
        }));
    }
}
```

- [ ] **Step 2: Build**

Run: `./gradlew compileJava`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add src/main/java/paramstorm/ui/ParamStormTab.java
git commit -m "feat(ui): add ParamStorm suite tab (tree + results table)"
```

---

## Task 12: Nối dây trong entry point + manual test trên crAPI

**Files:**
- Modify: `src/main/java/paramstorm/ParamStormExtension.java`

- [ ] **Step 1: Cập nhật `ParamStormExtension.java`**

```java
package paramstorm;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import paramstorm.ui.ParamStormTab;
import paramstorm.ui.SendToContextMenu;

public class ParamStormExtension implements BurpExtension {
    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("ParamStorm");

        ParamStormTab tab = new ParamStormTab(api);
        api.userInterface().registerSuiteTab("ParamStorm", tab.uiComponent());
        api.userInterface().registerContextMenuItemsProvider(
                new SendToContextMenu(tab::addRequests));

        api.logging().logToOutput("ParamStorm loaded");
    }
}
```

- [ ] **Step 2: Build jar**

Run: `./gradlew jar`
Expected: BUILD SUCCESSFUL, `build/libs/paramstorm.jar`.

- [ ] **Step 3: Manual test trên OWASP crAPI (Docker local)**

1. Chạy crAPI: `curl -o docker-compose.yml https://raw.githubusercontent.com/OWASP/crAPI/develop/deploy/docker/docker-compose.yml && docker compose -f docker-compose.yml up -d` (theo README crAPI).
2. Burp: cấu hình proxy, duyệt crAPI để bắt vài request **có query param**.
3. Reload `paramstorm.jar` trong Extensions.
4. Chuột phải một/nhiều request có query param → **Send to ParamStorm (N)**.
5. Mở tab **ParamStorm** → thấy request trên cây → bấm **▶ Start Fuzz**.

Expected:
- Bảng đổ dần kết quả (mỗi payload/mutation một dòng).
- Có dòng gắn `⚑ hit` khi status/length lệch, hoặc `◆ outlier`.
- Không exception trong tab Output/Errors.

- [ ] **Step 4: Chạy toàn bộ unit test**

Run: `./gradlew test`
Expected: PASS toàn bộ (RequestParts, QueryParamExtractor, RequestMutator, PayloadStore, Analyzer, VariantGenerator).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/paramstorm/ParamStormExtension.java
git commit -m "feat: wire tab + context menu into extension (M1 end-to-end)"
```

---

## Hết Milestone 1

Sau M1 bạn có tool chạy được: chọn nhiều request → fuzz query param → thấy hit/outlier trong bảng. **Milestone 2** (plan riêng) thêm: form-urlencoded, JSON body (đệ quy), cookie, header + biến thể encode (raw/URL/double). **Milestone 3**: config lưu file, payload load từ JSON, export CSV/JSON, viewer request/response + highlight diff, polish UI theo màu đỏ/xanh.
