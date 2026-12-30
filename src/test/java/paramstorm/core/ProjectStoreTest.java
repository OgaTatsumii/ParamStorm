package paramstorm.core;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectStoreTest {

    /** Persistence giả bằng HashMap - kiểm tra registry mà không đụng Burp. */
    private static final class FakePersistence implements ProjectPersistence {
        final Map<String, String> data = new HashMap<>();
        @Override public String get(String key) { return data.get(key); }
        @Override public void put(String key, String value) { data.put(key, value); }
        @Override public void remove(String key) { data.remove(key); }
        @Override public Set<String> keys() { return data.keySet(); }
    }

    @Test
    void createsDefaultProjectWhenEmpty() {
        ProjectStore store = new ProjectStore(new FakePersistence());
        assertEquals(1, store.count());
        assertNotNull(store.active());
        assertEquals("Untitled", store.active().name());
    }

    @Test
    void createAddsAndSwitchesActive() {
        ProjectStore store = new ProjectStore(new FakePersistence());
        Project a = store.active();
        Project b = store.create("Target B");
        assertEquals(2, store.count());
        assertEquals(b.id(), store.activeId());
        assertNotEquals(a.id(), b.id());
    }

    @Test
    void persistsAcrossReloadAndRestoresActive() {
        FakePersistence p = new FakePersistence();
        ProjectStore store = new ProjectStore(p);
        Project b = store.create("Second");
        String bId = b.id();

        ProjectStore reopened = new ProjectStore(p);
        assertEquals(2, reopened.count());
        assertEquals(bId, reopened.activeId());
        assertEquals("Second", reopened.active().name());
    }

    @Test
    void saveStoresSnapshotData() {
        FakePersistence p = new FakePersistence();
        ProjectStore store = new ProjectStore(p);
        Project active = store.active();
        active.requests().add(new Project.Req("req0", "h", 443, true, "GET", "/", "YQ==", null, true, List.of()));
        store.save(active);

        ProjectStore reopened = new ProjectStore(p);
        assertEquals(1, reopened.active().requests().size());
        assertEquals("req0", reopened.active().requests().get(0).key());
    }

    @Test
    void renameIsUniqueAndDeleteKeepsAtLeastOne() {
        ProjectStore store = new ProjectStore(new FakePersistence());
        store.active().setName("A");
        store.rename(store.activeId(), "A");
        Project b = store.create("A");           // trùng tên -> unique hoá
        assertNotEquals("A", b.name());
        assertTrue(b.name().startsWith("A ("));

        store.delete(b.id());
        assertEquals(1, store.count());
        store.delete(store.activeId());          // xoá nốt -> tự tạo lại default
        assertEquals(1, store.count());
        assertNotNull(store.active());
    }

    @Test
    void importGetsNewIdAndUniqueName() {
        ProjectStore store = new ProjectStore(new FakePersistence());
        store.active().setName("Same");
        store.save(store.active());

        Project external = new Project("external-id", "Same", 0L, 0L,
                List.of(new Project.Req("req0", "h", 80, false, "GET", "/", "YQ==", null, true, List.of())),
                List.of());
        Project imported = store.importProject(external);

        assertNotEquals("external-id", imported.id());
        assertNotEquals("Same", imported.name());
        assertEquals(2, store.count());
        assertEquals(1, imported.requests().size());
    }

    @Test
    void exportProducesParsableJson() {
        ProjectStore store = new ProjectStore(new FakePersistence());
        String json = store.exportJson(store.activeId());
        assertNotNull(json);
        Project parsed = ProjectCodec.fromJson(json);
        assertEquals(store.active().name(), parsed.name());
    }
}
