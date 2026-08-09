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
    void onlySpecialCharsAndSqliAreEnabledByDefault() {
        PayloadStore store = PayloadStore.withDefaults();
        assertTrue(store.isGroupEnabled("Special chars"));
        assertTrue(store.isGroupEnabled("SQLi"));
        assertFalse(store.isGroupEnabled("XSS"));
        assertFalse(store.isGroupEnabled("Cmd Inj"));
    }

    @Test
    void addPayloadSkipsDuplicatesWithinSet() {
        PayloadStore store = PayloadStore.withDefaults();
        int before = store.payloadsOf("XSS").size();

        store.addPayload("XSS", "<img src=x onerror=1>");
        store.addPayload("XSS", "<img src=x onerror=1>");

        assertEquals(before + 1, store.payloadsOf("XSS").size());
    }

    @Test
    void removePayloadDropsIt() {
        PayloadStore store = PayloadStore.withDefaults();
        store.removePayload("SSTI", "{{7*7}}");
        assertFalse(store.payloadsOf("SSTI").contains("{{7*7}}"));
    }

    @Test
    void disablingGroupRemovesItsPayloads() {
        PayloadStore store = PayloadStore.withDefaults();
        store.setGroupEnabled("Special chars", false);
        assertFalse(store.activePayloads().contains("%00"));
        assertTrue(store.activePayloads().contains("' OR 1=1-- -"));
    }

    @Test
    void enablingGroupAddsItsPayloads() {
        PayloadStore store = PayloadStore.withDefaults();
        assertFalse(store.activePayloads().contains("{{7*7}}"));

        store.setGroupEnabled("SSTI", true);

        assertTrue(store.activePayloads().contains("{{7*7}}"));
    }
}
