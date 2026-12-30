package paramstorm.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectCodecTest {

    @Test
    void roundTripsRequestsAndParams() {
        Project.Req req = new Project.Req("req0", "example.com", 443, true, "POST", "/api/login",
                "cmF3IHJlcXVlc3Q=", "cmF3IHJlc3A=", true, List.of("user", "pass"));
        Project.Param pm = new Project.Param("role", "admin", List.of("JSON_BODY", "QUERY"), false, 3);
        Project p = new Project("abc12345", "My Project", 1000L, 2000L, List.of(req), List.of(pm));

        Project back = ProjectCodec.fromJson(ProjectCodec.toJson(p));

        assertEquals("abc12345", back.id());
        assertEquals("My Project", back.name());
        assertEquals(1000L, back.createdAt());
        assertEquals(2000L, back.updatedAt());

        assertEquals(1, back.requests().size());
        Project.Req r = back.requests().get(0);
        assertEquals("req0", r.key());
        assertEquals("example.com", r.host());
        assertEquals(443, r.port());
        assertTrue(r.secure());
        assertEquals("POST", r.method());
        assertEquals("/api/login", r.path());
        assertEquals("cmF3IHJlcXVlc3Q=", r.rawRequestB64());
        assertEquals("cmF3IHJlc3A=", r.rawResponseB64());
        assertTrue(r.included());
        assertEquals(List.of("user", "pass"), r.selectedParams());

        assertEquals(1, back.params().size());
        Project.Param q = back.params().get(0);
        assertEquals("role", q.name());
        assertEquals("admin", q.value());
        assertEquals(List.of("JSON_BODY", "QUERY"), q.locations());
        assertFalse(q.enabled());
        assertEquals(3, q.seenCount());
    }

    @Test
    void handlesNullResponseAndSpecialCharsInValues() {
        Project.Req req = new Project.Req("req1", "h", 80, false, "GET", "/a?x=1",
                "YQ==", null, false, List.of());
        Project.Param pm = new Project.Param("q", "a\"b\\c\nd ✓", List.of(), true, 0);
        Project p = new Project("id1", "name \"with\" quotes", 0L, 0L, List.of(req), List.of(pm));

        Project back = ProjectCodec.fromJson(ProjectCodec.toJson(p));

        assertEquals("name \"with\" quotes", back.name());
        assertNull(back.requests().get(0).rawResponseB64());
        assertFalse(back.requests().get(0).secure());
        assertEquals("a\"b\\c\nd ✓", back.params().get(0).value());
        assertTrue(back.params().get(0).locations().isEmpty());
    }

    @Test
    void emptyProjectRoundTrips() {
        Project p = Project.empty("e1", "Empty");
        Project back = ProjectCodec.fromJson(ProjectCodec.toJson(p));
        assertEquals("Empty", back.name());
        assertTrue(back.requests().isEmpty());
        assertTrue(back.params().isEmpty());
    }
}
