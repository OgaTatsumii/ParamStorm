# ParamStorm — Burp Extension Fuzzing Design Spec

- **Ngày:** 2026-08-09
- **Tên tool (tạm):** ParamStorm
- **Loại:** Burp Suite Extension (Java 17 + Montoya API)
- **Trạng thái:** Design đã duyệt, chờ chuyển sang implementation plan

---

## 1. Mục tiêu (một câu)

Từ Burp, chọn **nhiều request cùng lúc** → nạp vào ParamStorm → tool tự bóc **mọi param** (query, form body, JSON, cookie, header), bắn **đầy đủ payload ký tự đặc biệt** với 3 kiểu biến đổi (thay value / append / xóa param), rồi **tự lọc ra response đáng nghi** bằng baseline-diff + outlier detection.

### Vấn đề đang giải quyết
Fuzzing thủ công từng ký tự đặc biệt (`%00`, `%0a`, `'`, `"`, `{}`, `` ` ``, remove param...) cho từng param, gửi từng request sang Intruder rồi bắn — quá mất thời gian và không tối ưu khi test nhiều request. ParamStorm tự động hoá toàn bộ: nhiều request × mọi param × đầy đủ payload, một phát.

---

## 2. Kiến trúc

**Nguyên tắc chủ đạo:** tách phần **logic thuần (POJO)** khỏi Montoya API để **unit test được không cần Burp**; Montoya chỉ là lớp vỏ mỏng (adapter). Build bằng **Gradle** ra một file `.jar`.

### 2.1. Các module (đơn vị tách bạch)

| Module | Nhiệm vụ | Phụ thuộc |
|---|---|---|
| `ContextMenu` | Chuột phải "Send to ParamStorm" từ Proxy / Target / Repeater / Logger → nạp N request vào tool | Montoya |
| `ParamExtractor` | Bóc request thành danh sách **FuzzPoint** ở mọi vị trí (query / form-urlencoded / JSON đệ quy / cookie / header). Mỗi FuzzPoint biết cách **dựng lại request** khi value bị thay / append / xóa | POJO thuần |
| `PayloadStore` | Quản lý các **nhóm payload** (xem mục 4), bật/tắt từng nhóm, load từ file cấu hình, user tự sửa | POJO thuần |
| `FuzzEngine` | Sinh biến thể (request × FuzzPoint × payload × kiểu biến đổi × biến thể encode) và bắn qua HTTP bằng **thread pool giới hạn + delay chỉnh được**. Gửi **baseline trước** | Montoya (HTTP) |
| `Analyzer` | Với mỗi kết quả: tính status / length / word / line / time, **diff% vs baseline**, grep-match rule, reflection; và **outlier detection** (mục 3) | POJO thuần |
| `ResultStore` | Chứa kết quả, feed cho cây + bảng (lọc được) | POJO thuần |
| `UI` (Swing) | Layout **A+B** (mục 5): cây trái + bảng lọc phải + viewer request/response có highlight diff | Montoya (editors) |
| `Config` | threads, delay, chọn vị trí param, chọn kiểu biến đổi, chọn payload set, ngưỡng diff — lưu/nạp lại | POJO + persistence |
| `Export` | Xuất CSV/JSON các kết quả bị gắn cờ (nice-to-have) | POJO thuần |

### 2.2. Luồng dữ liệu

```
Burp (chọn N request)
  → ContextMenu → nạp danh sách request
  → ParamExtractor → mỗi request thành list FuzzPoint
  → FuzzEngine: baseline trước, rồi (request × FuzzPoint × payload × mutation × encode)
  → gửi HTTP (thread pool + delay)
  → Analyzer: baseline-diff + grep + reflection + outlier
  → ResultStore
  → UI (cây + bảng + viewer)
  → Export (tùy chọn)
```

---

## 3. Cơ chế phát hiện (cốt lõi)

Hai lớp phát hiện chạy song song:

1. **Baseline-diff (⚑ hit):** so mỗi response với response baseline của chính request đó:
   - đổi status code, hoặc
   - lệch length / word / line vượt ngưỡng, hoặc
   - response time vượt ngưỡng (bắt time-based blind).
2. **Outlier / cross-response (◆):** với **mỗi param**, tính "chữ ký" mỗi response (length + status + hash cấu trúc) rồi tìm **con lạc loài nhất** trong đám response fuzzing. Bắt được lỗi mà baseline-diff bỏ sót.

Ngoài ra bổ trợ:
- **Grep-match rule:** user định pattern (SQL error, stack trace, `syntax error`, `root:x:0:0`...) → match thì gắn cờ.
- **Reflection:** payload có bị phản chiếu (nguyên vẹn/biến đổi) trong response → cờ, phục vụ XSS/SSTI/header injection.

Cả `⚑` và `◆` hiện trên **cây** và tô màu dòng bảng (đỏ = hit, xanh = outlier).

---

## 4. PayloadStore — phân nhóm payload

Mỗi nhóm là một payload set **độc lập, bật/tắt riêng, sửa được** (lưu file JSON/text trong repo, không cần build lại `.jar`). Tổng hợp từ bảng operator của user + FuzzDB + SecLists `special-chars.txt` + PayloadsAllTheThings.

| Nhóm | Payload tiêu biểu |
|---|---|
| **Special chars đơn** (SecLists) | `~ ! @ # $ % ^ & * ( ) - _ + = { } [ ] \| \ \` , . / ? ; : ' " < >` |
| **SQL Injection** | `'` `"` `` ` `` `;` `--` `/* */` `' OR 1=1--` `' OR '1'='1` `") OR ("1"="1` + time-based `';WAITFOR DELAY '0:0:5'--`, `' AND SLEEP(5)-- -` |
| **OS/Command Injection** | `;` `&` `&&` `\|` `\|\|` `` `id` `` `$(id)` `${IFS}` `%0a id` `\|whoami` `;sleep 5` |
| **Code/Template (SSTI)** | `${7*7}` `#{7*7}` `{{7*7}}` `%{7*7}` `<%= 7*7 %>` `^` `$()` |
| **LDAP** | `*` `(` `)` `&` `\|` `)(cn=*` `*)(uid=*` |
| **XPath / XQuery** | `' or '1'='1` `substring()` `count()` `concat()` `' ; -- /* */` |
| **Path Traversal / LFI** | `../` `..\` `....//` `%2e%2e%2f` `..%00/` `/etc/passwd` `c:\windows\win.ini` |
| **Null byte** (đa biến thể) | `%00` `\x00` `\u0000` `%2500` |
| **CRLF / Header Injection** | `%0d` `%0a` `%0d%0a` `%23%0d%0a` `%250d%250a` `\r\n` `%09` `%0d%0aSet-Cookie:x=1` |
| **XSS probe** (reflection) | `<svg onload=1>` `"><img src=x onerror=1>` `'"><script>` `` ` `` `javascript:` |
| **Shellcode/format markers** | `\x` `\u` `%u` `%n` `%s%s%s` |
| **Big / edge strings** | chuỗi cực dài (buffer), unicode overlong, emoji, số âm/tràn, `true/false`, chuỗi rỗng, `(remove param)` |

**Sinh biến thể encode:** `FuzzEngine` có tùy chọn tự sinh mỗi payload ở dạng **raw / URL-encode / double-encode** (nhiều lỗi chỉ lộ ở một dạng encode). Chỉ nhóm nào bật mới bắn, để không nổ số lượng request.

---

## 5. Giao diện — layout A+B (kết hợp)

Một tab riêng ("ParamStorm") trong Burp, theme tối:

- **Thanh trên:** ▶ Start Fuzz / ⏸ Pause, chọn payload set, threads, delay, bộ lọc.
- **Trái — cây master:** Request → Param, cờ `⚑` (hit) và `◆` (outlier) hiện ngay trên node.
- **Phải — bảng detail (lọc được):** cột `# | Req | Param | Payload | Status | Length | Words | Δ% | Time`. Chọn param trên cây → bảng lọc theo param đó; bỏ chọn → xem bảng tổng. Sort/filter theo status, Δ%, chỉ-hit-&-outlier.
- **Dưới:** viewer request/response của dòng đang chọn, **highlight diff** so với baseline (dùng editor của Montoya).

Màu: đỏ = hit, xanh = outlier.

---

## 6. An toàn khi bắn

- Thread pool mặc định ~15, **delay chỉnh được** để không "dập" server.
- Tùy chọn **chỉ bắn trong scope** của Burp.
- Chỉ dùng trên mục tiêu được phép (crAPI local). Đây là công cụ pentest ethical, dùng trong phạm vi có ủy quyền.

---

## 7. Chiến lược kiểm thử

- **Unit test (không cần Burp):**
  - `ParamExtractor`: parse → thay / append / xóa → dựng lại request đúng cho cả 5 vị trí (query, form, JSON đệ quy, cookie, header); round-trip toàn vẹn.
  - `Analyzer`: baseline-diff + outlier với response giả (synthetic).
  - `PayloadStore`: load/toggle nhóm, sinh biến thể encode.
- **Integration / manual:** bắn thật vào **OWASP crAPI** (Docker local), kiểm chứng tool bắt được lỗi đã biết.

---

## 8. Cần chuẩn bị

| Thứ | Ghi chú |
|---|---|
| **Burp Suite Pro** | Đã có. Montoya tự bắn HTTP nên không dính throttle của Intruder Community, nhưng vẫn nên Pro |
| **JDK 17+** | Montoya API yêu cầu Java 17 |
| **IntelliJ IDEA** | Community đủ để đọc/sửa code |
| **Gradle** | Build ra `.jar`, quản dependency `net.portswigger.burp.extensions:montoya-api` |
| **Docker Desktop** | Chạy OWASP crAPI local để test |
| **Git + GitHub (repo private)** | Init git local + `.gitignore`; đẩy lên remote cần user xác nhận/đăng nhập (tool không tự push ra ngoài) |
| **Claude Code** | Sinh & sửa code |

---

## 9. Ngoài phạm vi (YAGNI cho bản đầu)

- Fuzz **tên param** / param pollution (đã loại khỏi MVP).
- Tự động khai thác (tool chỉ **phát hiện & báo cáo**, không auto-exploit).
- Phân tích ngoài HTTP (WebSocket, gRPC...).
- Machine-learning cho outlier (bản đầu dùng heuristic chữ ký).

---

## Nguồn tham khảo payload
- SecLists / Fuzzing — https://github.com/danielmiessler/SecLists/tree/master/Fuzzing
- FuzzDB — https://github.com/fuzzdb-project/fuzzdb
- PayloadsAllTheThings — https://github.com/swisskyrepo/PayloadsAllTheThings
