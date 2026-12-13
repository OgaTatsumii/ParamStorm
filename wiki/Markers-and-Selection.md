# Markers & Selection

Besides auto-discovered parameters, you can fuzz an **exact span** of a request, the way
Burp Intruder uses `§...§` position markers. The inserted payload is **raw** (not encoded),
so you control exactly what hits that spot.

## From a Burp editor (Proxy / Repeater)
1. Highlight a span in the request.
2. Right-click → **Send to ParamStorm (fuzz selection)**.
3. In ParamStorm it appears as a `[sel]` request; **Start Fuzz** fuzzes only that span.

## Inside the ParamStorm tab (multiple positions)
1. Select a request in the sidebar — its base request loads into the editor.
2. Highlight a span → **Add §** (wraps it in `§...§`). Repeat to mark several positions.
3. **Fuzz § positions** fuzzes each marked position **sniper-style** (one position at a
   time, the others left at their original value).
4. **Clear §** removes all markers.

## Notes
- Mark on the **Raw** tab of the editor; offsets can differ in Pretty view.
- For each position and payload the tool does REPLACE / APPEND, plus one REMOVE per position.
- Selection payloads are **not** URL/JSON-encoded — pair them with raw payloads when needed.
