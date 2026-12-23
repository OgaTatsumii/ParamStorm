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
    void recordsSignedLengthDeltaPercent() {
        FuzzResult base = result(200, 1000, 100);
        FuzzResult shorter = result(200, 280, 100);
        FuzzResult longer = result(200, 1380, 100);

        new Analyzer().markBaselineDiff(base, shorter);
        new Analyzer().markBaselineDiff(base, longer);

        assertEquals(-72.0, shorter.lengthDeltaPercent(), 0.01);
        assertEquals(38.0, longer.lengthDeltaPercent(), 0.01);
    }

    @Test
    void reflectionDetected() {
        assertTrue(Analyzer.isReflected("<p><svg onload=1></p>", "<svg onload=1>"));
        assertTrue(Analyzer.isReflected("hello {{7*7}} world", "{{7*7}}"));
    }

    @Test
    void reflectionIgnoresNoiseAndEncoded() {
        assertFalse(Analyzer.isReflected("a,b,c", ","));               // single trivial char
        assertFalse(Analyzer.isReflected("x&lt;svg&gt;x", "<svg>"));   // encoded, not reflected raw
        assertFalse(Analyzer.isReflected("nothing here", "{{7*7}}"));
    }

    @Test
    void reflectionIgnoresShortSpecialChars() {
        // these appear in almost every response -> must NOT be treated as reflection
        assertFalse(Analyzer.isReflected("{\"a\":\"b\"}", "\""));
        assertFalse(Analyzer.isReflected("{\"a\":1}", "{"));
        assertFalse(Analyzer.isReflected("<html></html>", "<>"));
        assertFalse(Analyzer.isReflected("a'b'c", "'"));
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
}
