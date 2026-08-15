package paramstorm.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quản lý các nhóm payload: bật/tắt từng nhóm, thêm/xoá payload trong nhóm.
 * Mỗi nhóm là LinkedHashSet nên tự loại trùng mà vẫn giữ thứ tự nhập.
 */
public final class PayloadStore {

    private final Map<String, Set<String>> groups = new LinkedHashMap<>();
    private final Map<String, Boolean> enabled = new LinkedHashMap<>();

    /**
     * Bộ payload đầy đủ theo spec thiết kế (FuzzDB + SecLists + PayloadsAllTheThings).
     * Mặc định chỉ bật "Special chars" và "SQLi" để lần bắn đầu không quá lớn;
     * các nhóm còn lại bật ở sidebar khi cần.
     *
     * <p>Lưu ý: "xoá hẳn param" không nằm ở đây — nó là {@link MutationType#REMOVE},
     * luôn được sinh cho mọi param.
     */
    public static PayloadStore withDefaults() {
        PayloadStore s = new PayloadStore();

        // SecLists Fuzzing/special-chars.txt — đủ 32 ký tự
        s.addGroup("Special chars", List.of(
                "~", "!", "@", "#", "$", "%", "^", "&", "*", "(", ")", "-", "_", "+", "=",
                "{", "}", "[", "]", "|", "\\", "`", ",", ".", "/", "?", ";", ":", "'", "\"", "<", ">"));

        s.addGroup("SQL Injection", List.of(
                "'", "\"", "`", ";", "-- -", "/*", "*/",
                "' OR 1=1-- -",
                "' OR '1'='1",
                "\") OR (\"1\"=\"1",
                "') OR ('1'='1",
                "' UNION SELECT NULL-- -",
                "'||(SELECT 1)||'",
                "'/**/OR/**/1=1-- -",
                "'%09OR%091=1-- -",
                "admin'-- -",
                "';WAITFOR DELAY '0:0:5'--",
                "' AND SLEEP(5)-- -"));

        s.addGroup("OS/Command Injection", List.of(
                ";", "&", "&&", "|", "||", "`id`", "$(id)", "${IFS}",
                ";id", "|id", "&&id", "%0a id", "|whoami", ";sleep 5"));

        s.addGroup("Code/Template (SSTI)", List.of(
                "${7*7}", "#{7*7}", "{{7*7}}", "%{7*7}", "<%= 7*7 %>", "^", "$()", "{{config}}"));

        s.addGroup("LDAP", List.of(
                "*", "(", ")", "&", "|", ")(cn=*", "*)(uid=*", "*)(|(uid=*"));

        s.addGroup("XPath / XQuery", List.of(
                "' or '1'='1",
                "' or 1=1 or ''='",
                "substring(//user/password,1,1)='a",
                "count(/*)=1",
                "concat('a','b')",
                "'", ";", "-- -", "/*", "*/"));

        s.addGroup("Path Traversal / LFI", List.of(
                "../", "..\\", "....//", "%2e%2e%2f", "..%00/",
                "../../../../etc/passwd",
                "..%2f..%2f..%2fetc%2fpasswd",
                "/etc/passwd",
                "c:\\windows\\win.ini",
                "php://filter/convert.base64-encode/resource=index.php",
                "/proc/self/environ"));

        // raw + URL-encode + double-encode
        s.addGroup("Null byte", List.of(
                "%00", "\\x00", "\\u0000", "%2500", "..%00/"));

        s.addGroup("CRLF / Header Injection", List.of(
                "%0d", "%0a", "%0d%0a", "%23%0d%0a", "%250d%250a", "\\r\\n", "%09",
                "%0d%0aSet-Cookie:x=1"));

        s.addGroup("XSS probe", List.of(
                "<svg onload=1>",
                "\"><img src=x onerror=1>",
                "'\"><script>",
                "<script>alert(1)</script>",
                "\"><svg onload=alert(1)>",
                "`", "javascript:"));

        s.addGroup("Shellcode/format markers", List.of(
                "\\x", "\\u", "%u", "%n", "%s%s%s", "%x%x%x", "%99999999999s"));

        s.addGroup("Big / edge strings", List.of(
                "A".repeat(1024),           // buffer / length limit
                "%c0%ae%c0%ae/",            // unicode overlong
                "\uD83D\uDE00",             // emoji
                "-1", "0", "2147483648", "-2147483649", "1e309",
                "true", "false", "null",
                ""));                       // chuỗi rỗng

        s.groups.keySet().forEach(name -> s.enabled.put(name, false));
        s.enabled.put("Special chars", true);
        s.enabled.put("SQL Injection", true);
        return s;
    }

    public void addGroup(String name, List<String> payloads) {
        groups.put(name, new LinkedHashSet<>(payloads));
        enabled.put(name, true);
    }

    /** Xoá hẳn một nhóm (kể cả nhóm mặc định); không tồn tại thì bỏ qua. */
    public void removeGroup(String name) {
        groups.remove(name);
        enabled.remove(name);
    }

    public void setGroupEnabled(String name, boolean on) {
        if (groups.containsKey(name)) {
            enabled.put(name, on);
        }
    }

    public boolean isGroupEnabled(String name) {
        return Boolean.TRUE.equals(enabled.get(name));
    }

    /** Payload của một nhóm, theo thứ tự nhập. Nhóm không tồn tại trả về danh sách rỗng. */
    public List<String> payloadsOf(String name) {
        Set<String> set = groups.get(name);
        return set == null ? List.of() : new ArrayList<>(set);
    }

    /** Thêm payload vào nhóm; trùng thì bỏ qua. */
    public void addPayload(String name, String payload) {
        Set<String> set = groups.get(name);
        if (set != null) {
            set.add(payload);
        }
    }

    public void removePayload(String name, String payload) {
        Set<String> set = groups.get(name);
        if (set != null) {
            set.remove(payload);
        }
    }

    /** Toàn bộ payload của các nhóm đang bật, đã loại trùng, giữ thứ tự. */
    public List<String> activePayloads() {
        Set<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, Set<String>> e : groups.entrySet()) {
            if (isGroupEnabled(e.getKey())) {
                out.addAll(e.getValue());
            }
        }
        return new ArrayList<>(out);
    }

    public List<String> groupNames() {
        return new ArrayList<>(groups.keySet());
    }
}
