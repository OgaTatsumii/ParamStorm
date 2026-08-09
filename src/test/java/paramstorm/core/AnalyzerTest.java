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
