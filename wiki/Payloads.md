# Payloads

The **Payloads** tab (sidebar) controls what gets sent. The active set = all payloads of
the **enabled** preset groups, de-duplicated.

## Preset groups
24+ groups adapted from FuzzDB, SecLists, PayloadsAllTheThings and HandleSessionMax, e.g.:

`Special chars`, `SQL Injection`, `OS/Command Injection`, `Code/Template (SSTI)`, `LDAP`,
`XPath / XQuery`, `Path Traversal / LFI`, `Null byte`, `CRLF / Header Injection`, `XSS probe`,
`Shellcode/format markers`, `Big / edge strings`, `Core value fuzzing`, `Type confusion (JSON)`,
`Auth / IDOR values`, `NoSQL injection`, `Prototype pollution (JSON)`, `SSRF schemes`, `XXE / XML`,
`Open redirect`, `Log4Shell / EL / OGNL`, `Numeric edge cases`, `Format string / CSV`,
`Unicode / special bytes`, `OTP / PIN testing`.

- **Checkbox** on each card includes/excludes that group.
- **Select all / Deselect all** toggle every group at once.
- Expand a card (click the header) to view, **add**, or **delete** individual payloads.
- **Right-click a card → Delete preset** to remove a whole group.
- Default enabled: **Special chars + SQL Injection** (keeps the first run small).

## OTP / PIN testing
A curated set of OTP-bypass techniques (not brute force): empty/null, weak/default codes
(`000000`, `123456`, …), wildcard masks (`*`, `******`), type-juggling (`0`, `true`, `[]`),
NoSQL operators (`{"$ne":""}`), and null-byte/encoding tricks.

## Import from file
The **Upload .txt** zone (click or drag-drop) imports a file as a **new preset**:
the first line is the preset name, the following lines are its payloads.

## Preview
**Preview set** lists the full de-duplicated active set and can copy it to the clipboard.

## Safe insertion
Payloads are encoded per location so they don't break the request:
query & form → URL-encoded, JSON → JSON-escaped (always a valid string). The §selection§
feature inserts **raw** on purpose (see [Markers & Selection](Markers-and-Selection)).
