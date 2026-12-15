package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * YSM-style marker picker. One dark panel: title bar (switch, search, open-folder),
 * left column (preview, size slider, apply) and the paged grid on the right.
 */
public class MarkerSelectScreen extends Screen {
    private static final int PANEL_W = 540;
    private static final int PANEL_H = 272;
    private static final int COLS = 5;
    private static final int ROWS = 2;
    private static final int CARD = 64;
    private static final int GAP = 8;

    private static final int BTN_TOGGLE = 1;
    private static final int BTN_SCOPE = 8;
    private static final int BTN_FOLLOW = 9;
    private static final int SLOT_W = 28;
    private static final int SLOT_GAP = 3;
    private static final int SLOT_X = 68;
    private static final int BTN_USE = 2;
    private static final int BTN_RATIO = 3;
    private static final int BTN_PREV = 4;
    private static final int BTN_NEXT = 5;
    private static final int BTN_FOLDER = 6;
    private static final int BTN_EDIT = 7;

    private List<String> all = List.of();
    private List<String> shown = List.of();
    private String pending;
    private int page;
    private boolean draggingSlider;
    private EditBox search;
    private int scope = MarkerAssets.SCOPE_MAP;
    private boolean followOther;
    private int lastMouseX;
    private int lastMouseY;
    private String tipText;
    private int tipX;
    private int tipY;
    private int pressedId;
    private long applyFlashAt;
    private int pressedCard = -1;

    public MarkerSelectScreen() {
        super(Component.translatable("mobtracker.markers.title"));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Override
    protected void init() {
        this.all = MarkerAssets.refresh();
        this.page = 0;
        this.shown = all;
        this.pending = MarkerAssets.selected(this.scope);
        this.search = new EditBox(this.font, panelX() + 181, panelY() + 9, 126, 14,
                Component.translatable("mobtracker.markers.search"));
        this.search.setBordered(false);
        this.search.setTextColor(0xFFFFFFFF);
        this.search.setResponder(this::applyFilter);
        this.addRenderableWidget(this.search);
    }

    private int panelX() {
        return (this.width - PANEL_W) / 2;
    }

    private int panelY() {
        return (this.height - PANEL_H) / 2;
    }

    private int gridX() {
        return panelX() + 176;
    }

    private int gridY() {
        return panelY() + 30;
    }

    private int sliderX() {
        return panelX() + 10;
    }

    private int sliderY() {
        return panelY() + 212;
    }

    private int sliderW() {
        return 136;
    }

    private int pages() {
        int perPage = COLS * ROWS;
        return Math.max(1, (shown.size() + perPage - 1) / perPage);
    }

    private void turnPage(int delta) {
        int target = this.page + delta;
        if (target >= 0 && target < pages()) {
            this.page = target;
        }
    }

    private void applyFilter(String filter) {
        String f = filter == null ? "" : filter.trim().toLowerCase();
        List<String> out = new ArrayList<>();
        for (String name : all) {
            if (f.isEmpty() || name.toLowerCase().contains(f)) {
                out.add(name);
            }
        }
        this.shown = out;
        if (this.page >= pages()) {
            this.page = pages() - 1;
        }
    }

    private int cardAt(double mouseX, double mouseY) {
        int perPage = COLS * ROWS;
        int count = Math.min(perPage, Math.max(0, shown.size() - this.page * perPage));
        for (int i = 0; i < count; i++) {
            int x = gridX() + (i % COLS) * (CARD + GAP);
            int y = gridY() + (i / COLS) * (CARD + 16 + GAP);
            if (mouseX >= x && mouseX <= x + CARD && mouseY >= y && mouseY <= y + CARD + 14) {
                return this.page * perPage + i;
            }
        }
        return -1;
    }

    private int buttonAt(double mouseX, double mouseY) {
        int x = panelX();
        int y = panelY();
        int slot0 = x + SLOT_X;
        int slot1 = slot0 + SLOT_W + SLOT_GAP;
        int slot2 = slot1 + SLOT_W + SLOT_GAP;
        if (inside(mouseX, mouseY, slot0, y + 3, SLOT_W, 21)) {
            return BTN_TOGGLE;
        }
        if (inside(mouseX, mouseY, slot1, y + 3, SLOT_W, 21)) {
            return BTN_SCOPE;
        }
        if (inside(mouseX, mouseY, slot2, y + 3, SLOT_W, 21)) {
            return BTN_FOLLOW;
        }
        if (inside(mouseX, mouseY, x + 8, y + 242, 140, 16)) {
            return BTN_USE;
        }
        if (inside(mouseX, mouseY, x + 319, y + 3, 66, 20)) {
            return BTN_RATIO;
        }
        if (inside(mouseX, mouseY, x + 391, y + 3, 66, 20)) {
            return BTN_EDIT;
        }
        if (inside(mouseX, mouseY, x + 245, y + 242, 64, 20)) {
            return BTN_PREV;
        }
        if (inside(mouseX, mouseY, x + 397, y + 242, 64, 20)) {
            return BTN_NEXT;
        }
        if (inside(mouseX, mouseY, x + 463, y + 3, 66, 20)) {
            return BTN_FOLDER;
        }
        return 0;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        int x = panelX();
        int y = panelY();

        g.fill(0, 0, this.width, this.height, 0x90000000);
        g.fill(x - 3, y - 3, x + PANEL_W + 3, y + PANEL_H + 3, 0xFF0E0E10);
        g.fill(x, y, x + PANEL_W, y + PANEL_H, 0xFF1A1A1E);
        g.fill(x, y, x + PANEL_W, y + 1, 0xFF3A3A42);

        g.text(this.font, fit(tr("mobtracker.hub.settings"), 54), x + 10, y + 8, 0xFFFFFFFF);
        int slot0 = x + SLOT_X;
        int slot1 = slot0 + SLOT_W + SLOT_GAP;
        int slot2 = slot1 + SLOT_W + SLOT_GAP;
        textButton(g, tr(MarkerAssets.enabled(this.scope) ? "mobtracker.markers.state_on" : "mobtracker.markers.state_off"),
                slot0, y + 3, SLOT_W, 21, BTN_TOGGLE, mouseX, mouseY);
        tooltip(g, tr("mobtracker.tip.toggle"), slot0, y + 3, SLOT_W, 21, mouseX, mouseY);
        scopeSwitch(g, slot1, y + 3, SLOT_W, 21, mouseX, mouseY);
        textButton(g, tr(MarkerAssets.follow(this.scope) ? "mobtracker.markers.yes" : "mobtracker.markers.no"),
                slot2, y + 3, SLOT_W, 21, BTN_FOLLOW, mouseX, mouseY);
        tooltip(g, tr(this.scope == MarkerAssets.SCOPE_MAP
                        ? "mobtracker.markers.follow_screen" : "mobtracker.markers.follow_map"),
                slot2, y + 3, SLOT_W, 21, mouseX, mouseY);
        int searchBorder = this.search != null && this.search.isFocused() ? 0xFF6FD3FF : 0xFF3A3A42;
        g.fill(x + 176, y + 4, x + 312, y + 22, 0xFA0E0E10);
        g.fill(x + 176, y + 4, x + 312, y + 5, searchBorder);
        g.fill(x + 176, y + 21, x + 312, y + 22, searchBorder);
        g.fill(x + 176, y + 4, x + 177, y + 22, searchBorder);
        g.fill(x + 311, y + 4, x + 312, y + 22, searchBorder);
        textButton(g, tr(MarkerAssets.square(this.scope)
                        ? "mobtracker.markers.ratio_square" : "mobtracker.markers.ratio_original"),
                x + 319, y + 3, 66, 20, BTN_RATIO, mouseX, mouseY);
        tooltip(g, tr("mobtracker.tip.aspect"), x + 319, y + 3, 66, 20, mouseX, mouseY);
        iconButton(g, UiIcons.PENCIL, x + 391, y + 3, 66, 20, BTN_EDIT, mouseX, mouseY,
                this.pending != null);
        tooltip(g, tr("mobtracker.tip.edit"), x + 391, y + 3, 66, 20, mouseX, mouseY);
        iconButton(g, UiIcons.FOLDER, x + 463, y + 3, 66, 20, BTN_FOLDER, mouseX, mouseY, true);
        tooltip(g, tr("mobtracker.tip.folder"), x + 463, y + 3, 66, 20, mouseX, mouseY);

        g.fill(x + 8, y + 30, x + 158, y + 200, 0xFF0E0E10);
        drawMinimapBackdrop(g, x + 10, y + 32, 146, 140);
        MarkerAssets.drawAt(g, this.pending, x + 10 + 73, y + 32 + 70, this.scope);
        if (this.pending != null) {
            String label = strip(this.pending);
            if (this.font.width(label) > 146) {
                while (label.length() > 3 && this.font.width(label + "…") > 146) {
                    label = label.substring(0, label.length() - 1);
                }
                label = label + "…";
            }
            g.text(this.font, label, x + 10, y + 176, 0xFFE0E0E0);
        }
        g.text(this.font, MarkerAssets.imageWidth() + "×" + MarkerAssets.imageHeight(),
                x + 10, y + 190, 0xFF7A7A82);

        drawSlider(g, sliderX(), sliderY(), sliderW());
        g.text(this.font, tr("mobtracker.markers.size_label", String.valueOf(MarkerAssets.markerSize(this.scope))),
                x + 10, y + 226, 0xFFA0A0AA);

        boolean applyFlash = System.currentTimeMillis() - this.applyFlashAt < 180L;
        iconButtonTinted(g, UiIcons.CHECK,
                x + 8, y + 242, 140, 16, BTN_USE, mouseX, mouseY, true,
                applyFlash ? 0xFF6E6E78 : 0xFF5BD75B);
        tooltip(g, tr("mobtracker.tip.use"), x + 8, y + 242, 140, 16, mouseX, mouseY);

        int perPage = COLS * ROWS;
        int count = Math.min(perPage, Math.max(0, shown.size() - this.page * perPage));
        for (int i = 0; i < count; i++) {
            int index = this.page * perPage + i;
            String item = shown.get(index);
            int cx = gridX() + (i % COLS) * (CARD + GAP);
            int cy = gridY() + (i / COLS) * (CARD + 16 + GAP);
            boolean hover = inside(mouseX, mouseY, cx, cy, CARD, CARD);
            boolean selected = item.equals(this.pending);
            boolean pressedCardHere = hover && this.pressedCard == index;
            int border = pressedCardHere ? 0xFF6FD3FF : (hover ? 0xFF9A9AA6 : 0xFF3A3A42);
            g.fill(cx - 1, cy - 1, cx + CARD + 1, cy + CARD + 1, border);
            g.fill(cx, cy, cx + CARD, cy + CARD, 0xFF0E0E10);
            MarkerAssets.drawFile(g, item, cx + 1, cy + 1, CARD - 2, CARD - 2);
            String label = strip(item);
            if (this.font.width(label) > CARD) {
                while (label.length() > 3 && this.font.width(label + "…") > CARD) {
                    label = label.substring(0, label.length() - 1);
                }
                label = label + "…";
            }
            g.text(this.font, label, cx + (CARD - this.font.width(label)) / 2, cy + CARD + 3,
                    selected ? 0xFFBFE9FF : 0xFFB0B0B8);
        }
        if (shown.isEmpty()) {
            g.text(this.font, tr("mobtracker.markers.empty"), gridX(), gridY() + 8, 0xFF8A8A92);
        }

        button(g, tr("mobtracker.markers.prev"), x + 245, y + 242, 64, 20, mouseX, mouseY);
        button(g, tr("mobtracker.markers.next"), x + 397, y + 242, 64, 20, mouseX, mouseY);

        String pageText = (this.page + 1) + "/" + pages();
        int cxPage = x + 353 - this.font.width(pageText) / 2;
        g.text(this.font, pageText, cxPage, y + 248, 0xFFC0C0C8);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        drawTooltip(g);
    }


    private void iconButtonTinted(GuiGraphicsExtractor g, int icon, int x, int y, int w, int h,
                                  int id, int mouseX, int mouseY, boolean enabled, int tint) {
        boolean hover = enabled && inside(mouseX, mouseY, x, y, w, h);
        boolean pressed = enabled && hover && this.pressedId == id;
        int border = pressed ? 0xFF6FD3FF : (hover ? 0xFF9A9AA6 : 0xFF3A3A42);
        if (!enabled) {
            border = 0xFF2A2A30;
        }
        g.fill(x, y, x + w, y + h, 0xFF0E0E10);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        UiIcons.draw(g, icon, x + w / 2, y + h / 2, tint);
    }

    /** Icon + text in one button (check icon on the left, label after it). */
    /** Empty slot reserved for the future "follow the other side" toggle. */
    /** Placeholder switch that will later pick the map / full-screen marker scope. */
    private void scopeSwitch(GuiGraphicsExtractor g, int x, int y, int w, int h, int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, x, y, w, h);
        int border = hover ? 0xFF9A9AA6 : 0xFF3A3A42;
        g.fill(x, y, x + w, y + h, 0xFF0E0E10);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);

        // 方框开关：直边外框 + 左侧一个实心滑块（切换时移到右侧）
        int on = 0xFFCFCFD6;
        int px0 = x + 7;
        int px1 = x + w - 7;
        int py0 = y + h / 2 - 5;
        int py1 = y + h / 2 + 5;
        g.fill(px0, py0, px1, py0 + 1, on);
        g.fill(px0, py1 - 1, px1, py1, on);
        g.fill(px0, py0, px0 + 1, py1, on);
        g.fill(px1 - 1, py0, px1, py1, on);
        if (this.scope == MarkerAssets.SCOPE_SCREEN) {
            g.fill(px1 - 8, py0 + 2, px1 - 2, py1 - 2, on);   // 滑块在右（全屏）
        } else {
            g.fill(px0 + 2, py0 + 2, px0 + 8, py1 - 2, on);   // 滑块在左（地图）
        }
        tooltip(g, tr(this.scope == MarkerAssets.SCOPE_SCREEN
                ? "mobtracker.markers.scope_screen" : "mobtracker.markers.scope_map"),
                x, y, w, h, mouseX, mouseY);
    }

    /** Text button with the same frame/hover/press states as the icon buttons. */
    private void textButton(GuiGraphicsExtractor g, String label, int x, int y, int w, int h,
                            int id, int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, x, y, w, h);
        boolean pressed = hover && this.pressedId == id;
        int border = pressed ? 0xFF6FD3FF : (hover ? 0xFF9A9AA6 : 0xFF3A3A42);
        g.fill(x, y, x + w, y + h, 0xFF0E0E10);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        g.text(this.font, label, x + (w - this.font.width(label)) / 2, y + (h - 8) / 2,
                0xFFE8E8EE);
    }

    /** Uniform icon button: black fill, 1px border (gray / light gray on hover / blue while pressed). */
    private void iconButton(GuiGraphicsExtractor g, int icon, int x, int y, int w, int h,
                            int id, int mouseX, int mouseY, boolean enabled) {
        boolean hover = enabled && inside(mouseX, mouseY, x, y, w, h);
        boolean pressed = enabled && hover && this.pressedId == id;
        int border = pressed ? 0xFF6FD3FF : (hover ? 0xFF9A9AA6 : 0xFF3A3A42);
        if (!enabled) {
            border = 0xFF2A2A30;
        }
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
        if (!inside(mouseX, mouseY, x, y, w, h)) {
            return;
        }
        this.tipText = label;
        this.tipX = mouseX + 12;
        this.tipY = mouseY - 14;
    }

    private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int h,
                        int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, x, y, w, h);
        g.fill(x, y, x + w, y + h, hover ? 0xFF33333C : 0xFF26262C);
        g.fill(x, y, x + w, y + 1, hover ? 0xFF6FD3FF : 0xFF3A3A42);
        g.text(this.font, label, x + (w - this.font.width(label)) / 2, y + (h - 8) / 2, 0xFFE8E8EE);
    }

    private void drawSlider(GuiGraphicsExtractor g, int x, int y, int w) {
        int value = MarkerAssets.markerSize(this.scope);
        int min = 6;
        int max = 48;
        g.fill(x, y, x + w, y + 2, 0xFF2A2A30);
        int filled = x + (int) ((value - min) / (double) (max - min) * w);
        g.fill(x, y, filled, y + 2, 0xFF6FD3FF);
        g.fill(filled - 2, y - 6, filled + 3, y + 8, 0xFFD8D8E0);
    }

    private void drawMinimapBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF16323F);
        for (int px = x; px < x + w; px += 10) {
            g.fill(px, y, px + 1, y + h, 0x20000000);
        }
        for (int py = y; py < y + h; py += 10) {
            g.fill(x, py, x + w, py + 1, 0x20000000);
        }
    }

    /** Truncates a label so it never overlaps the next widget. */
    private String fit(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) {
            return text;
        }
        String cut = text;
        while (!cut.isEmpty() && this.font.width(cut + "…") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "…";
    }

    private static String strip(String name) {
        return name.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
    }

    private void setSliderValue(double mouseX) {
        double t = (mouseX - sliderX()) / (double) sliderW();
        t = Math.max(0.0, Math.min(1.0, t));
        MarkerAssets.setMarkerSize(this.scope, (int) Math.round(6 + t * (48 - 6)));
    }

    private static void openMarkerFolder() {
        try {
            java.nio.file.Path dir = MarkerAssets.directory();
            java.nio.file.Files.createDirectories(dir);
            com.mojang.blaze3d.Blaze3D.openPath(dir);
        } catch (Throwable ignored) {
            // best effort
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int index = cardAt(event.x(), event.y());
        if (index >= 0 && index < shown.size()) {
            this.pressedCard = index;
            this.pending = shown.get(index);
            if (doubleClick) {
                MarkerAssets.select(this.scope, this.pending);
                MarkerAssets.setEnabled(this.scope, true);
            }
            return true;
        }
        int button = buttonAt(event.x(), event.y());
        if (button != 0) {
            switch (button) {
                case BTN_SCOPE -> {
                    this.scope = this.scope == MarkerAssets.SCOPE_MAP
                            ? MarkerAssets.SCOPE_SCREEN : MarkerAssets.SCOPE_MAP;
                    this.pending = MarkerAssets.selected(this.scope);
                    this.page = 0;
                }
                case BTN_FOLLOW -> MarkerAssets.setFollow(this.scope, !MarkerAssets.follow(this.scope));
                case BTN_TOGGLE -> MarkerAssets.setEnabled(this.scope, !MarkerAssets.enabled(this.scope));
                case BTN_USE -> {
                    if (this.pending == null) {
                        break;
                    }
                    MarkerAssets.select(this.scope, this.pending);
                    MarkerAssets.setEnabled(this.scope, true);
                    this.applyFlashAt = System.currentTimeMillis();
                }
                case BTN_RATIO -> MarkerAssets.setSquare(this.scope, !MarkerAssets.square(this.scope));
                case BTN_PREV -> turnPage(-1);
                case BTN_NEXT -> turnPage(1);
                case BTN_FOLDER -> openMarkerFolder();
                case BTN_EDIT -> {
                    if (this.pending != null) {
                        net.minecraft.client.Minecraft.getInstance().gui.setScreen(
                                new MarkerEditScreen(this.pending, this.scope));
                    }
                }
                default -> {
                }
            }
            return true;
        }
        if (inside(event.x(), event.y(), sliderX(), sliderY() - 6, sliderW(), 14)) {
            this.draggingSlider = true;
            setSliderValue(event.x());
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.draggingSlider) {
            setSliderValue(event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.pressedId = 0;
        this.pressedCard = -1;
        this.draggingSlider = false;
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(new MarkerHubScreen());
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (this.search != null && this.search.isFocused() && event.key() == 256) {
            this.clearFocus();
            this.search.setFocused(false);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void afterMouseAction() {
        super.afterMouseAction();
        if (this.search != null && this.search.isFocused()) {
            boolean inside = inside(this.lastMouseX, this.lastMouseY,
                    panelX() + 176, panelY() + 4, 136, 18);
            if (!inside) {
                this.clearFocus();
                this.search.setFocused(false);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
