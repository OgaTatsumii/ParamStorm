package paramstorm.engine;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RatePacerTest {

    @Test
    void unlimitedNeverWaits() {
        RatePacer pacer = new RatePacer(0);
        assertTrue(pacer.isUnlimited());
        assertEquals(0, pacer.waitMillis(0));
        assertEquals(0, pacer.waitMillis(0));
    }

    @Test
    void spacesSlotsByInterval() {
        RatePacer pacer = new RatePacer(10);   // 10 rq/s -> 100ms mỗi slot
        assertEquals(0, pacer.waitMillis(0));     // slot 0
        assertEquals(100, pacer.waitMillis(0));   // slot 100 -> chờ 100
        assertEquals(200, pacer.waitMillis(0));   // slot 200 -> chờ 200
    }

    @Test
    void catchesUpWhenTimeHasPassed() {
        RatePacer pacer = new RatePacer(20);   // 50ms mỗi slot
        assertEquals(0, pacer.waitMillis(0));      // slot 0, next = 50
        // nếu đã qua tới mốc 1000ms thì không phải chờ, slot mới = now
        assertEquals(0, pacer.waitMillis(1000));
        assertEquals(50, pacer.waitMillis(1000));  // slot 1050
    }
}
