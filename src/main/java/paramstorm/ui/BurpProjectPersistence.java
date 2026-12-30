package paramstorm.ui;

import burp.api.montoya.persistence.PersistedObject;
import paramstorm.core.ProjectPersistence;

import java.util.Set;

/**
 * {@link ProjectPersistence} chạy thật: bọc {@code api.persistence().extensionData()} của Burp.
 * Dữ liệu sống qua reload extension và theo Burp project (lưu khi save project trong Burp).
 */
final class BurpProjectPersistence implements ProjectPersistence {

    private final PersistedObject data;

    BurpProjectPersistence(PersistedObject data) {
        this.data = data;
    }

    @Override
    public String get(String key) {
        return data.getString(key);
    }

    @Override
    public void put(String key, String value) {
        data.setString(key, value);
    }

    @Override
    public void remove(String key) {
        data.deleteString(key);
    }

    @Override
    public Set<String> keys() {
        return data.stringKeys();
    }
}
