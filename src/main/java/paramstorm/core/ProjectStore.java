package paramstorm.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Registry nhiều {@link Project} trên một {@link ProjectPersistence}: tạo / đổi tên / xoá / chọn
 * project active, lưu snapshot, export/import. Luôn đảm bảo có ít nhất 1 project (tạo "Untitled"
 * nếu rỗng). Index (danh sách id + id đang active) lưu riêng một key; mỗi project một key.
 */
public final class ProjectStore {

    private static final String INDEX_KEY = "ps.proj.index";
    private static final String PROJ_PREFIX = "ps.proj.";

    private final ProjectPersistence store;
    private final LinkedHashMap<String, Project> projects = new LinkedHashMap<>();
    private String activeId;

    public ProjectStore(ProjectPersistence store) {
        this.store = store;
        load();
    }

    private void load() {
        List<String> ids = new ArrayList<>();
        String idx = store.get(INDEX_KEY);
        if (idx != null && !idx.isBlank()) {
            try {
                Map<String, Object> m = Json.obj(Json.parse(idx));
                activeId = Json.str(m.get("active"), null);
                ids = Json.strList(m.get("ids"));
            } catch (RuntimeException ignore) {
                // index hỏng -> coi như trống, dựng lại từ các key project còn đọc được
            }
        }
        for (String id : ids) {
            String pj = store.get(PROJ_PREFIX + id);
            if (pj != null && !pj.isBlank()) {
                try {
                    projects.put(id, ProjectCodec.fromJson(pj));
                } catch (RuntimeException ignore) {
                    // project hỏng -> bỏ qua
                }
            }
        }
        if (projects.isEmpty()) {
            Project p = Project.empty(newId(), "Untitled");
            projects.put(p.id(), p);
            activeId = p.id();
            persistProject(p);
            persistIndex();
        } else if (activeId == null || !projects.containsKey(activeId)) {
            activeId = projects.keySet().iterator().next();
            persistIndex();
        }
    }

    public List<Project> list() {
        return new ArrayList<>(projects.values());
    }

    public String activeId() {
        return activeId;
    }

    public Project active() {
        return projects.get(activeId);
    }

    public Project get(String id) {
        return projects.get(id);
    }

    public void setActive(String id) {
        if (projects.containsKey(id)) {
            activeId = id;
            persistIndex();
        }
    }

    /** Tạo project rỗng với tên (unique hoá nếu trùng), đặt làm active, lưu luôn. */
    public Project create(String name) {
        Project p = Project.empty(newId(), uniqueName(name));
        projects.put(p.id(), p);
        activeId = p.id();
        persistProject(p);
        persistIndex();
        return p;
    }

    public void rename(String id, String name) {
        Project p = projects.get(id);
        if (p != null && name != null && !name.isBlank()) {
            p.setName(uniqueName(name, id));
            p.touch();
            persistProject(p);
        }
    }

    /** Xoá project; nếu xoá cái đang active thì chuyển active sang cái còn lại (hoặc tạo mới nếu hết). */
    public void delete(String id) {
        if (!projects.containsKey(id)) {
            return;
        }
        projects.remove(id);
        store.remove(PROJ_PREFIX + id);
        if (id.equals(activeId)) {
            activeId = projects.isEmpty() ? null : projects.keySet().iterator().next();
        }
        if (projects.isEmpty()) {
            Project p = Project.empty(newId(), "Untitled");
            projects.put(p.id(), p);
            activeId = p.id();
            persistProject(p);
        }
        persistIndex();
    }

    /** Lưu snapshot vào đúng project của nó (theo id); cập nhật updatedAt. */
    public void save(Project p) {
        if (p == null || !projects.containsKey(p.id())) {
            return;
        }
        p.touch();
        projects.put(p.id(), p);
        persistProject(p);
    }

    /** Nạp 1 project từ ngoài vào (import): cấp id mới, tên unique, thêm vào registry (chưa switch). */
    public Project importProject(Project incoming) {
        Project p = new Project(newId(), uniqueName(blankTo(incoming.name(), "Imported")),
                System.currentTimeMillis(), System.currentTimeMillis(),
                incoming.requests(), incoming.params());
        projects.put(p.id(), p);
        persistProject(p);
        persistIndex();
        return p;
    }

    public String exportJson(String id) {
        Project p = projects.get(id);
        return p == null ? null : ProjectCodec.toJson(p);
    }

    public int count() {
        return projects.size();
    }

    // ---- nội bộ ----

    private void persistProject(Project p) {
        store.put(PROJ_PREFIX + p.id(), ProjectCodec.toJson(p));
    }

    private void persistIndex() {
        StringBuilder b = new StringBuilder();
        b.append('{');
        b.append("\"active\":").append(Json.quote(activeId)).append(',');
        b.append("\"ids\":[");
        int i = 0;
        for (String id : projects.keySet()) {
            if (i++ > 0) {
                b.append(',');
            }
            b.append(Json.quote(id));
        }
        b.append("]}");
        store.put(INDEX_KEY, b.toString());
    }

    private String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String uniqueName(String name) {
        return uniqueName(name, null);
    }

    /** Tên không trùng với project khác (bỏ qua chính {@code selfId}); trùng thì thêm " (n)". */
    private String uniqueName(String name, String selfId) {
        String base = blankTo(name, "Untitled");
        String candidate = base;
        int n = 2;
        while (nameTaken(candidate, selfId)) {
            candidate = base + " (" + n++ + ")";
        }
        return candidate;
    }

    private boolean nameTaken(String name, String selfId) {
        for (Project p : projects.values()) {
            if (!p.id().equals(selfId) && p.name().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String blankTo(String s, String def) {
        return s == null || s.isBlank() ? def : s.trim();
    }
}
