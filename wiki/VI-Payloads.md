# Payloads

Tab **Payloads** (sidebar) quyết định những gì được bắn đi. Tập đang dùng = toàn bộ payload
của các nhóm **đang bật**, đã loại trùng.

## Nhóm preset
24+ nhóm tổng hợp từ FuzzDB, SecLists, PayloadsAllTheThings và HandleSessionMax, ví dụ:

`Special chars`, `SQL Injection`, `OS/Command Injection`, `Code/Template (SSTI)`, `LDAP`,
`XPath / XQuery`, `Path Traversal / LFI`, `Null byte`, `CRLF / Header Injection`, `XSS probe`,
`Shellcode/format markers`, `Big / edge strings`, `Core value fuzzing`, `Type confusion (JSON)`,
`Auth / IDOR values`, `NoSQL injection`, `Prototype pollution (JSON)`, `SSRF schemes`, `XXE / XML`,
`Open redirect`, `Log4Shell / EL / OGNL`, `Numeric edge cases`, `Format string / CSV`,
`Unicode / special bytes`, `OTP / PIN testing`.

- **Checkbox** trên mỗi card để bật/tắt nhóm đó.
- **Select all / Deselect all** bật/tắt tất cả cùng lúc.
- Mở card (bấm header) để xem, **thêm**, hoặc **xoá** từng payload.
- **Chuột phải card → Delete preset** để xoá cả nhóm.
- Mặc định bật: **Special chars + SQL Injection** (để lần chạy đầu nhẹ).

## OTP / PIN testing
Bộ kỹ thuật bypass OTP (không phải brute force): empty/null, mã yếu/mặc định
(`000000`, `123456`, …), mask (`*`, `******`), type-juggling (`0`, `true`, `[]`),
toán tử NoSQL (`{"$ne":""}`), và mẹo null-byte/encoding.

## Import từ file
Ô **Upload .txt** (bấm hoặc kéo-thả) import file thành **preset mới**:
dòng đầu là tên preset, các dòng sau là payload.

## Preview
**Preview set** liệt kê toàn bộ tập đang dùng (đã loại trùng) và copy ra clipboard được.

## Chèn an toàn
Payload được mã hoá theo từng vị trí để không phá request: query & form → URL-encode,
JSON → JSON-escape (luôn là string hợp lệ). Tính năng §selection§ chèn **raw** có chủ đích
(xem [VI-Markers-and-Selection](VI-Markers-and-Selection)).
