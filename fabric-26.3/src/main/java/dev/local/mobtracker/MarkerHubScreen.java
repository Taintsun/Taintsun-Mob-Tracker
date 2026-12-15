package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Parent menu for the marker features. Two entries for now: marker settings and a
 * mode switch placeholder.
 */
public class MarkerHubScreen extends Screen {
    private static final int PANEL_W = 360;
    private static final int PANEL_H = 210;

    private static final int BTN_SETTINGS = 1;
    private static final int BTN_MODE = 2;
    private static final int BTN_FEEDBACK = 3;
    private int pressedId;
    private String tipText;
    private int tipX;
    private int tipY;

    public MarkerHubScreen() {
        super(Component.translatable("mobtracker.hub.title"));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private int panelX() {
        return (this.width - PANEL_W) / 2;
    }

    private int panelY() {
        return (this.height - PANEL_H) / 2;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        int x = panelX();
        int y = panelY();
        g.fill(0, 0, this.width, this.height, 0x90000000);
        g.fill(x - 3, y - 3, x + PANEL_W + 3, y + PANEL_H + 3, 0xFF0E0E10);
        g.fill(x, y, x + PANEL_W, y + PANEL_H, 0xFF1A1A1E);
        g.fill(x, y, x + PANEL_W, y + 1, 0xFF3A3A42);

        String title = tr("mobtracker.hub.title");
        g.text(this.font, title, x + (PANEL_W - this.font.width(title)) / 2, y + 10, 0xFFFFFFFF);

        int bw = 60;
        int bh = 24;
        int gap = 10;
        int startX = x + (PANEL_W - bw) / 2;
        int row0 = y + 40;
        iconButton(g, UiIcons.GEAR, startX, row0, bw, bh, BTN_SETTINGS, mouseX, mouseY);
        tooltip(g, tr("mobtracker.hub.settings"), startX, row0, bw, bh, mouseX, mouseY);
        int row1 = row0 + bh + gap;
        iconButton(g, UiIcons.MODE, startX, row1, bw, bh, BTN_MODE, mouseX, mouseY);
        tooltip(g, tr(MarkerAssets.screenIndicator()
                ? "mobtracker.hub.mode_screen" : "mobtracker.hub.mode_arrow"),
                startX, row1, bw, bh, mouseX, mouseY);
        int row2 = row1 + bh + gap;
        iconButton(g, UiIcons.FEEDBACK, startX, row2, bw, bh, BTN_FEEDBACK, mouseX, mouseY);
        tooltip(g, tr("mobtracker.hub.feedback"), startX, row2, bw, bh, mouseX, mouseY);

        String hint = tr("mobtracker.hub.hint");
        g.text(this.font, hint, x + (PANEL_W - this.font.width(hint)) / 2, y + PANEL_H - 22, 0xFF7A7A82);
        drawTooltip(g);
    }


    private void iconButton(GuiGraphicsExtractor g, int icon, int x, int y, int w, int h,
                            int id, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        boolean pressed = hover && this.pressedId == id;
        int border = pressed ? 0xFF6FD3FF : (hover ? 0xFF9A9AA6 : 0xFF3A3A42);
        g.fill(x, y, x + w, y + h, 0xFF0E0E10);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        UiIcons.draw(g, icon, x + w / 2, y + h / 2);
    }


    /** Draws the pending tooltip last so no widget can cover it. */
    private void drawTooltip(GuiGraphicsExtractor g) {
        if (this.tipText == null) {
            return;
        }
        int tw = this.font.width(this.tipText);
        int tx = Math.max(2, Math.min(this.tipX, this.width - tw - 6));
        int ty = Math.max(2, Math.min(this.tipY, this.height - 14));
        g.fill(tx - 3, ty - 2, tx + tw + 3, ty + 10, 0xF0101013);
        g.fill(tx - 3, ty - 2, tx + tw + 3, ty - 1, 0xFF3A3A42);
        g.text(this.font, this.tipText, tx, ty, 0xFFE8E8EE);
        this.tipText = null;
    }

    private void tooltip(GuiGraphicsExtractor g, String label, int x, int y, int w, int h,
                         int mouseX, int mouseY) {
        if (!(mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h)) {
            return;
        }
        this.tipText = label;
        this.tipX = mouseX + 12;
        this.tipY = mouseY - 14;
    }

    private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int h,
                        int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF33333C : 0xFF26262C);
        g.fill(x, y, x + w, y + 1, hover ? 0xFF6FD3FF : 0xFF3A3A42);
        g.text(this.font, label, x + (w - this.font.width(label)) / 2, y + (h - 8) / 2,
                0xFFE8E8EE);
    }

    private int buttonAt(double mx, double my) {
        int x = panelX();
        int y = panelY();
        int bw = 60;
        int bh = 24;
        int gap = 10;
        int startX = x + (PANEL_W - bw) / 2;
        int row0 = y + 40;
        if (mx >= startX && mx <= startX + bw) {
            if (my >= row0 && my <= row0 + bh) {
                return BTN_SETTINGS;
            }
            if (my >= row0 + bh + gap && my <= row0 + bh * 2 + gap) {
                return BTN_MODE;
            }
            if (my >= row0 + (bh + gap) * 2 && my <= row0 + (bh + gap) * 2 + bh) {
                return BTN_FEEDBACK;
            }
        }
        return 0;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int hit = buttonAt(event.x(), event.y());
        this.pressedId = hit;
        if (hit == BTN_SETTINGS) {
            Minecraft.getInstance().gui.setScreen(new MarkerSelectScreen());
            return true;
        }
        if (hit == BTN_MODE) {
            MarkerAssets.setScreenIndicator(!MarkerAssets.screenIndicator());
            return true;
        }
        if (hit == BTN_FEEDBACK) {
            Minecraft.getInstance().gui.setScreen(new FeedbackScreen());
            return true;
        }

        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
