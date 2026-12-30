package paramstorm.core;

import java.util.Set;

/**
 * Lưu trữ key/value dạng chuỗi cho {@link ProjectStore} — tách khỏi Burp để test được bằng fake.
 * Bản chạy thật bọc {@code api.persistence().extensionData()} (sống qua reload / mở lại Burp project).
 */
public interface ProjectPersistence {

    String get(String key);

    void put(String key, String value);

    void remove(String key);

    Set<String> keys();
}
