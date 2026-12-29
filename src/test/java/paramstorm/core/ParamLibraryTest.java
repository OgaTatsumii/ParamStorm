package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParamLibraryTest {

    @Test
    void collectsQueryAndBodyParamsWithSampleValues() {
        ParamLibrary lib = new ParamLibrary();
        lib.collectFrom(RequestParts.parse("GET /a?id=42&q=hello HTTP/1.1\r\nHost: x\r\n\r\n"));
        lib.collectFrom(RequestParts.parse("POST /b HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/x-www-form-urlencoded\r\n\r\nrole=user"));

        assertTrue(lib.names().containsAll(java.util.List.of("id", "q", "role")));
        ParamLibrary.Entry id = find(lib, "id");
        assertEquals("42", id.sampleValue());
        assertTrue(id.locations().contains(ParamLocation.QUERY));
    }

    @Test
    void mergesRepeatedParamAndCountsSightings() {
        ParamLibrary lib = new ParamLibrary();
        lib.collectFrom(RequestParts.parse("GET /a?token=abc HTTP/1.1\r\nHost: x\r\n\r\n"));
        lib.collectFrom(RequestParts.parse("GET /b?token=def HTTP/1.1\r\nHost: x\r\n\r\n"));

        ParamLibrary.Entry token = find(lib, "token");
        assertEquals(2, token.seenCount());
        assertEquals("abc", token.sampleValue());   // keeps first non-blank sample
        assertEquals(1, lib.size());
    }

    @Test
    void ignoresHeaderParams() {
        ParamLibrary lib = new ParamLibrary();
        // HeaderParamExtractor emits common attack headers (e.g. Host); they must not enter the library.
        lib.collectFrom(RequestParts.parse("GET /a?id=1 HTTP/1.1\r\nHost: evil\r\n\r\n"));
        assertFalse(lib.names().contains("Host"));
        assertTrue(lib.names().contains("id"));
    }

    @Test
    void probeFallsBackToCanaryWhenNoSampleSeen() {
        ParamLibrary lib = new ParamLibrary();
        lib.addManual("isAdmin", "");
        ParamLibrary.Entry e = find(lib, "isAdmin");
        assertEquals("PS_CANARY", e.probeValue("PS_CANARY"));
    }

    @Test
    void enabledEntriesReflectToggles() {
        ParamLibrary lib = new ParamLibrary();
        lib.collectFrom(RequestParts.parse("GET /a?x=1&y=2 HTTP/1.1\r\nHost: h\r\n\r\n"));
        lib.setEnabled("y", false);
        assertEquals(1, lib.enabledEntries().size());
        assertEquals("x", lib.enabledEntries().get(0).name());
    }

    private static ParamLibrary.Entry find(ParamLibrary lib, String name) {
        return lib.entries().stream().filter(e -> e.name().equals(name)).findFirst().orElseThrow();
    }
}
