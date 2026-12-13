# Getting Started

## Requirements
- Burp Suite (Community or Professional).
- The `paramstorm.jar` from the [latest release](https://github.com/OgaTatsumii/ParamStorm/releases/latest),
  or built from source (see [Building from Source](Building-from-Source)).

## Install
1. **Extensions → Installed → Add**.
2. Extension type: **Java** → choose `paramstorm.jar`.
3. The **ParamStorm** tab appears in the top menu.

## First scan
1. In **Proxy → HTTP history** (or Logger), select one or more requests
   (hold Ctrl/Shift for several).
2. Right-click → **Send to ParamStorm (N)**.
3. Open the **ParamStorm** tab. Each request shows in the left sidebar with a checkbox.
4. (Optional) open **Settings** to set threads / rate limit.
5. Click **Start Fuzz**.

## Reading results
- Each row = one payload sent to one parameter.
- **Flag** column: `HIT` (differs from baseline), `OUTLIER` (the odd one out across
  responses for that parameter), or empty.
- Click a row to see the exact request/response in the editors below.
- Filter with the **Request** chip, **Status** class, **Preset** dropdown, the payload
  search box, or the **Only HIT / OUTLIER** toggle. Click a column header to sort.

## Good practice
- Test only authorized targets. For practice, run **OWASP crAPI** locally (Docker).
- Set a **rate limit** for production-like targets to avoid hammering the server.
