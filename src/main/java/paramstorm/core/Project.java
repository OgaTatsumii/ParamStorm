package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Snapshot có tên của working set ParamStorm: danh sách request đã nạp + kho param, kèm trạng thái
 * include/chọn-param từng request. Thuần dữ liệu (không dính Burp types) để serialize và test được.
 * Raw HTTP được giữ dạng Base64 trong {@link Req} nên mọi ký tự/byte đều an toàn khi ghi JSON.
 */
public final class Project {

    /** Tăng khi đổi cấu trúc file để đọc ngược/forward có thể xử lý. */
    public static final int SCHEMA = 1;

    /** 1 request: định danh dịch vụ (host/port/https) + raw request/response (Base64) + lựa chọn. */
    public record Req(String key, String host, int port, boolean secure, String method, String path,
                      String rawRequestB64, String rawResponseB64, boolean included,
                      List<String> selectedParams) {
    }

    /** 1 param trong kho: tên, giá trị bơm, các vị trí (tên enum ParamLocation), bật/tắt, số lần thấy. */
    public record Param(String name, String value, List<String> locations, boolean enabled,
                        int seenCount) {
    }

    private final String id;
    private String name;
    private final long createdAt;
    private long updatedAt;
    private final List<Req> requests;
    private final List<Param> params;

    public Project(String id, String name, long createdAt, long updatedAt,
                   List<Req> requests, List<Param> params) {
        this.id = id;
        this.name = name;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.requests = new ArrayList<>(requests);
        this.params = new ArrayList<>(params);
    }

    public static Project empty(String id, String name) {
        long now = System.currentTimeMillis();
        return new Project(id, name, now, now, List.of(), List.of());
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long createdAt() {
        return createdAt;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public void touch() {
        this.updatedAt = System.currentTimeMillis();
    }

    /** Danh sách request (mutable - dùng khi dựng snapshot). */
    public List<Req> requests() {
        return requests;
    }

    /** Danh sách param (mutable - dùng khi dựng snapshot). */
    public List<Param> params() {
        return params;
    }
}
