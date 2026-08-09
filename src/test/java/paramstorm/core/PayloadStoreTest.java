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
