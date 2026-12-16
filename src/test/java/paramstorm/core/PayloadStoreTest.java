package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PayloadStoreTest {

    @Test
    void defaultActiveSetIsSpecialCharsPlusSqli() {
        List<String> active = PayloadStore.withDefaults().activePayloads();
        assertTrue(active.contains("'"));                 // Special chars
        assertTrue(active.contains("' OR 1=1-- -"));       // SQL Injection
        assertFalse(active.contains("{{7*7}}"));           // SSTI tắt mặc định
        assertFalse(active.contains("%00"));               // Null byte tắt mặc định
    }

    @Test
    void onlySpecialCharsAndSqlEnabledByDefault() {
        PayloadStore store = PayloadStore.withDefaults();
        assertTrue(store.isGroupEnabled("Special chars"));
        assertTrue(store.isGroupEnabled("SQL Injection"));
        assertFalse(store.isGroupEnabled("XSS probe"));
        assertFalse(store.isGroupEnabled("OS/Command Injection"));
    }

    @Test
    void hasAllTwelveDesignGroups() {
        List<String> names = PayloadStore.withDefaults().groupNames();
        assertTrue(names.containsAll(List.of(
                "Special chars", "SQL Injection", "OS/Command Injection", "Code/Template (SSTI)",
                "LDAP", "XPath / XQuery", "Path Traversal / LFI", "Null byte",
                "CRLF / Header Injection", "XSS probe", "Shellcode/format markers", "Big / edge strings")),
                "thiếu nhóm: " + names);
    }

    @Test
    void specialCharsHasFullSeclistsSet() {
        // SecLists Fuzzing/special-chars.txt có 32 ký tự
        assertEquals(32, PayloadStore.withDefaults().payloadsOf("Special chars").size());
    }

    @Test
    void addPayloadSkipsDuplicatesWithinSet() {
        PayloadStore store = PayloadStore.withDefaults();
        int before = store.payloadsOf("XSS probe").size();

        store.addPayload("XSS probe", "<img src=x onerror=1>");
        store.addPayload("XSS probe", "<img src=x onerror=1>");

        assertEquals(before + 1, store.payloadsOf("XSS probe").size());
    }

    @Test
    void removePayloadDropsIt() {
        PayloadStore store = PayloadStore.withDefaults();
        store.removePayload("Code/Template (SSTI)", "{{7*7}}");
        assertFalse(store.payloadsOf("Code/Template (SSTI)").contains("{{7*7}}"));
    }

    @Test
    void disablingGroupRemovesItsPayloads() {
        PayloadStore store = PayloadStore.withDefaults();
        store.setGroupEnabled("Special chars", false);
        assertFalse(store.activePayloads().contains("~"));
        assertTrue(store.activePayloads().contains("' OR 1=1-- -"));
    }

    @Test
    void otpTestingGroupHasKeyTechniques() {
        List<String> otp = PayloadStore.withDefaults().payloadsOf("OTP / PIN testing");
        assertTrue(otp.contains(""));          // empty code
        assertTrue(otp.contains("000000"));    // weak/default code
        assertTrue(otp.contains("******"));    // mask
        assertTrue(otp.contains("{\"$ne\":\"\"}"));   // NoSQL
    }

    @Test
    void oobPresetsAreSeparateFromNormalGroups() {
        PayloadStore store = PayloadStore.withDefaults();
        assertFalse(store.groupNames().contains("OOB · SSRF"));      // not in normal list
        assertTrue(store.oobGroupNames().contains("OOB · SSRF"));    // in OOB list
        assertTrue(store.isOobGroup("OOB · SSRF"));
        // OOB templates don't leak into normal active payloads
        assertFalse(store.activePayloads().stream().anyMatch(p -> p.contains("OOBHOST")));
        // active OOB templates carry the placeholder
        assertTrue(store.activeOobTemplates().stream().anyMatch(p -> p.contains("OOBHOST")));
    }

    @Test
    void enablingGroupAddsItsPayloads() {
        PayloadStore store = PayloadStore.withDefaults();
        assertFalse(store.activePayloads().contains("{{7*7}}"));

        store.setGroupEnabled("Code/Template (SSTI)", true);

        assertTrue(store.activePayloads().contains("{{7*7}}"));
    }
}
