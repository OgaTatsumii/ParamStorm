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
