package paramstorm.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kho param của cả project: gom tên + vị trí + giá trị mẫu của mọi param bóc được từ các request
 * đã nạp vào ParamStorm, để sau đó bơm (inject) chúng sang request khác và kiểm tra mass assignment
 * / hidden-parameter (server có âm thầm chấp nhận param lạ không).
 *
 * <p>Chỉ gom param ở tầng ứng dụng (query / form-body / JSON / multipart field); bỏ header và
 * vùng bôi đen vì không hợp để bơm đại trà.
 */
public final class ParamLibrary {

    /** Một param đã thấy ở project: tên, các vị trí từng xuất hiện, số lần thấy, giá trị mẫu, bật/tắt. */
    public static final class Entry {
        private final String name;
        private final Set<ParamLocation> locations = new LinkedHashSet<>();
        private int seenCount;
        private String sampleValue = "";
        private boolean enabled = true;

        Entry(String name) {
            this.name = name;
        }

        public String name() { return name; }
        public Set<ParamLocation> locations() { return java.util.Collections.unmodifiableSet(locations); }
        public int seenCount() { return seenCount; }
        public String sampleValue() { return sampleValue; }
        public boolean isEnabled() { return enabled; }

        /** Giá trị dùng khi bơm: giá trị mẫu đã thấy; chưa thấy value nào thì dùng canary. */
        public String probeValue(String canary) {
            return (sampleValue == null || sampleValue.isBlank()) ? canary : sampleValue;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final ParamExtractor extractor = new ParamExtractor();

    /** Vị trí được gom vào kho (tầng ứng dụng, bỏ header/selection). */
    private static boolean collectible(ParamLocation location) {
        return location == ParamLocation.QUERY
                || location == ParamLocation.FORM_BODY
                || location == ParamLocation.JSON_BODY
                || location == ParamLocation.MULTIPART_FIELD;
    }

    /** Gom mọi param bóc được từ 1 request. */
    public void collectFrom(RequestParts req) {
        for (FuzzPoint point : extractor.extract(req)) {
            observe(point);
        }
    }

    /** Ghi nhận 1 param: cộng số lần thấy, nhớ vị trí, giữ giá trị mẫu đầu tiên không rỗng. */
    public void observe(FuzzPoint point) {
        if (point == null || point.name() == null || point.name().isBlank() || !collectible(point.location())) {
            return;
        }
        Entry entry = entries.computeIfAbsent(point.name(), Entry::new);
        entry.locations.add(point.location());
        entry.seenCount++;
        if (entry.sampleValue.isBlank() && point.originalValue() != null && !point.originalValue().isBlank()) {
            entry.sampleValue = point.originalValue();
        }
    }

    /** Thêm thủ công 1 param (vd tên đoán từ wordlist); không trùng thì tạo mới, trùng thì chỉ cập nhật value. */
    public void addManual(String name, String value) {
        if (name == null || name.isBlank()) {
            return;
        }
        Entry entry = entries.computeIfAbsent(name, Entry::new);
        if (value != null && !value.isBlank()) {
            entry.sampleValue = value;
        }
    }

    /**
     * Thêm 1 param đã chọn từ một request vào kho (unique theo tên): trùng tên thì gộp vị trí và
     * cập nhật value mới nhất — không tạo bản trùng.
     */
    public void addParam(String name, String value, ParamLocation location) {
        if (name == null || name.isBlank()) {
            return;
        }
        Entry entry = entries.computeIfAbsent(name, Entry::new);
        if (location != null) {
            entry.locations.add(location);
        }
        entry.seenCount++;
        if (value != null && !value.isBlank()) {
            entry.sampleValue = value;   // lấy theo lần chọn mới nhất
        }
    }

    /** Khôi phục nguyên trạng 1 param (dùng khi nạp project): giữ đúng value/vị trí/bật-tắt/số lần thấy. */
    public void restore(String name, String value, java.util.Collection<ParamLocation> locations,
                        boolean enabled, int seenCount) {
        if (name == null || name.isBlank()) {
            return;
        }
        Entry entry = entries.computeIfAbsent(name, Entry::new);
        if (locations != null) {
            entry.locations.addAll(locations);
        }
        entry.sampleValue = value == null ? "" : value;
        entry.enabled = enabled;
        entry.seenCount = seenCount;
    }

    /** Sửa value (giá trị dùng để bơm) của 1 param trong kho. */
    public void setValue(String name, String value) {
        Entry entry = entries.get(name);
        if (entry != null) {
            entry.sampleValue = value == null ? "" : value;
        }
    }

    public List<Entry> entries() {
        return new ArrayList<>(entries.values());
    }

    /** Các param đang được tick để bơm. */
    public List<Entry> enabledEntries() {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (e.enabled) {
                out.add(e);
            }
        }
        return out;
    }

    public void setEnabled(String name, boolean enabled) {
        Entry e = entries.get(name);
        if (e != null) {
            e.enabled = enabled;
        }
    }

    public void setAllEnabled(boolean enabled) {
        for (Entry e : entries.values()) {
            e.enabled = enabled;
        }
    }

    public void remove(String name) {
        entries.remove(name);
    }

    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Trả về đúng các tên param (dùng cho kiểm thử / hiển thị nhanh). */
    public Collection<String> names() {
        return new ArrayList<>(entries.keySet());
    }
}
