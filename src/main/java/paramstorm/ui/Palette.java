package paramstorm.ui;

import java.awt.Color;

/**
 * Color tokens (light mode) theo spec.
 *
 * <p>Neutrals chỉ dùng làm fallback — sau khi gọi applyThemeToComponent thì
 * panel/border/text/selection lấy theo theme của Burp. Nhóm "custom renderer"
 * thì hardcode vì đó là dấu nhận diện của extension.
 */
final class Palette {

    private Palette() {
    }

    // Neutrals (fallback / reference)
    static final Color BG = new Color(0xEEF0F1);
    static final Color PANEL = new Color(0xFFFFFF);
    static final Color TOOLBAR = new Color(0xF6F6F6);
    static final Color BORDER = new Color(0xC2C6CB);
    static final Color LINE = new Color(0xE4E6E9);
    static final Color TEXT = new Color(0x1D1F22);
    static final Color DIM = new Color(0x5B6067);
    static final Color MUTE = new Color(0x8B9096);
    static final Color SELECTION = new Color(0xDBE7F6);
    static final Color SEL_TEXT = new Color(0x12294A);
    static final Color HEADER = new Color(0xEDEEF0);
    static final Color ACCENT = new Color(0xE8641C);
    static final Color ACCENT_SOFT = new Color(0xFBE9DC);   // nền nút phụ
    static final Color BUTTON = new Color(0xFBFBFB);
    static final Color BUTTON_HOVER = new Color(0xEFEFF0);
    static final Color FIELD = new Color(0xFFFFFF);

    // Custom renderer colors (hardcoded on purpose)
    static final Color STATUS_2XX = new Color(0x1A7F37);
    static final Color STATUS_3XX = new Color(0x1F6FEB);
    static final Color STATUS_4XX = new Color(0xB3541E);
    static final Color STATUS_5XX = new Color(0xC0392B);
    static final Color HIT_FG = new Color(0xB8541A);
    static final Color HIT_BG = new Color(0xFBE9DC);
    static final Color OUT_FG = new Color(0x6F42C1);
    static final Color OUT_BG = new Color(0xEFE7FB);
    static final Color ERR_TEXT = new Color(0xC0392B);
    static final Color DIFF_BAR = new Color(0x1F6FEB);

    static Color forStatus(int status) {
        return switch (status / 100) {
            case 2 -> STATUS_2XX;
            case 3 -> STATUS_3XX;
            case 4 -> STATUS_4XX;
            case 5 -> STATUS_5XX;
            default -> MUTE;
        };
    }
}
