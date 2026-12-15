package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Marker image editor. The selection frame is a plain screen-space rectangle that is
 * independent of the image: the image can be zoomed (wheel) and panned (middle drag)
 * underneath it. The crop is only converted to image coordinates when saving.
 */
public class MarkerEditScreen extends Screen {
    private static final int PANEL_W = 470;
    private static final int PANEL_H = 320;
    private static final int AREA_X = 10;
    private static final int AREA_Y = 30;
    private static final int AREA_W = 300;
    private static final int AREA_H = 230;

    private static final int BTN_ROT_CCW = 1;
    private static final int BTN_ROT_CW = 7;
    private static final int BTN_FH = 2;
    private static final int BTN_FV = 3;
    private static final int BTN_RESET = 4;
    private static final int BTN_SAVE = 5;
    private static final int BTN_CANCEL = 6;
    private static final int BTN_SQUARE = 8;

    private static final int MODE_NONE = 0;
    private static final int MODE_MOVE = 1;
    private static final int MODE_NEW = 2;
    private static final int MODE_L = 3;
    private static final int MODE_R = 4;
    private static final int MODE_T = 5;
    private static final int MODE_B = 6;
    private static final int MODE_TL = 7;
    private static final int MODE_TR = 8;
    private static final int MODE_BL = 9;
    private static final int MODE_BR = 10;

    private final String name;
    private MarkerAssets.Edit working;
    private final int scope;
    private int srcW;
    private int srcH;

    private int selX;
    private int selY;
    private int selW;
    private int selH;

    private int mode = MODE_NONE;
    private boolean draggingAngle;
    private boolean panning;
    private double panLastX;
    private double panLastY;
    private double zoom = 1.0;
    private double panX;
    private double panY;

    private int dragStartX;
    private int dragStartY;
    private int baseSelX;
    private int baseSelY;
    private int baseSelW;
    private int baseSelH;

    private MarkerAssets.Edit previewEdit;
    private boolean previewDirty = true;
    private boolean squareSelection;

    public MarkerEditScreen(String name, int scope) {
        super(Component.translatable("mobtracker.edit.title"));
        this.name = name;
        this.scope = scope;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Override
    protected void init() {
        int[] dim = MarkerAssets.sourceSize(this.name);
        this.srcW = Math.max(1, dim[0]);
        this.srcH = Math.max(1, dim[1]);
        MarkerAssets.Edit existing = MarkerAssets.edit(this.scope, this.name);
        this.working = existing == null
                ? new MarkerAssets.Edit(0, 0, -1, -1, 0F, false, false)
                : new MarkerAssets.Edit(existing.x, existing.y, existing.w, existing.h,
                        existing.rot, existing.flipH, existing.flipV);
        // 恢复上次的缩放/平移视口
        if (existing != null) {
            this.zoom = Math.max(0.3, Math.min(4.0, existing.viewZoom <= 0 ? 1.0 : existing.viewZoom));
            this.panX = existing.viewPanX;
            this.panY = existing.viewPanY;
            clampPan();
        }
        // 默认选框 = 整张图；若之前保存过裁剪，则按上次的裁剪还原选框
        double s = scale();
        int ix = (int) Math.round(imageX());
        int iy = (int) Math.round(imageY());
        int iw = Math.max(4, (int) Math.round(srcW * s));
        int ih = Math.max(4, (int) Math.round(srcH * s));
        if (existing != null && (existing.w > 0 || existing.x != 0 || existing.y != 0)) {
            int[] canvas = canvasSize();
            int cw = existing.w <= 0 ? canvas[0] - existing.x : existing.w;
            int ch = existing.h <= 0 ? canvas[1] - existing.y : existing.h;
            this.selX = (int) Math.round(imageX() + existing.x * s);
            this.selY = (int) Math.round(imageY() + existing.y * s);
            this.selW = Math.max(4, (int) Math.round(cw * s));
            this.selH = Math.max(4, (int) Math.round(ch * s));
        } else {
            this.selX = ix;
            this.selY = iy;
            this.selW = iw;
            this.selH = ih;
        }
        clampSelection();
        this.previewEdit = null;
        this.previewDirty = true;
    }

    private int panelX() {
        return (this.width - PANEL_W) / 2;
    }

    private int panelY() {
        return (this.height - PANEL_H) / 2;
    }

    private int[] canvasSize() {
        double rad = Math.toRadians(working.rot);
        double c = Math.abs(Math.cos(rad));
        double s = Math.abs(Math.sin(rad));
        return new int[]{
                Math.max(1, (int) Math.ceil(srcW * c + srcH * s)),
                Math.max(1, (int) Math.ceil(srcW * s + srcH * c))
        };
    }

    private double scale() {
        int[] size = canvasSize();
        return Math.min(AREA_W / (double) size[0], AREA_H / (double) size[1]) * zoom;
    }

    private double imageX() {
        int[] size = canvasSize();
        return panelX() + AREA_X + (AREA_W - size[0] * scale()) / 2.0 + panX;
    }

    private double imageY() {
        int[] size = canvasSize();
        return panelY() + AREA_Y + (AREA_H - size[1] * scale()) / 2.0 + panY;
    }

    /** Selection converted to canvas (image) coordinates. */
    private MarkerAssets.Edit selectionEdit() {
        double s = scale();
        int x = (int) Math.floor((selX - imageX()) / s);
        int y = (int) Math.floor((selY - imageY()) / s);
        int w = Math.max(1, (int) Math.round(selW / s));
        int h = Math.max(1, (int) Math.round(selH / s));
        return new MarkerAssets.Edit(x, y, w, h, working.rot, working.flipH, working.flipV);
    }

    private void clampSelection() {
        int l = panelX() + AREA_X;
        int t = panelY() + AREA_Y;
        int r = l + AREA_W;
        int b = t + AREA_H;
        selW = Math.max(4, selW);
        selH = Math.max(4, selH);
        selX = Math.max(l, Math.min(selX, r - selW));
        selY = Math.max(t, Math.min(selY, b - selH));
        selW = Math.min(selW, r - selX);
        selH = Math.min(selH, b - selY);
    }

    private void clampPan() {
        int[] size = canvasSize();
        double w = size[0] * scale();
        double h = size[1] * scale();
        double maxX = Math.max(0, (w - AREA_W) / 2.0) + AREA_W / 2.0;
        double maxY = Math.max(0, (h - AREA_H) / 2.0) + AREA_H / 2.0;
        panX = Math.max(-maxX, Math.min(panX, maxX));
        panY = Math.max(-maxY, Math.min(panY, maxY));
    }

    private int buttonAt(double mx, double my) {
        int x = panelX() + 322;
        int y = panelY() + 30;
        if (inside(mx, my, x, y, 136, 18)) {
            return BTN_ROT_CCW;
        }
        if (inside(mx, my, x, y + 24, 136, 18)) {
            return BTN_ROT_CW;
        }
        if (inside(mx, my, x, y + 48, 136, 18)) {
            return BTN_FH;
        }
        if (inside(mx, my, x, y + 72, 136, 18)) {
            return BTN_FV;
        }
        if (inside(mx, my, x, y + 96, 136, 18)) {
            return BTN_RESET;
        }
        if (inside(mx, my, x, y + 120, 136, 18)) {
            return BTN_SQUARE;
        }
        if (inside(mx, my, panelX() + 10, panelY() + 282, 90, 18)) {
            return BTN_SAVE;
        }
        if (inside(mx, my, panelX() + 110, panelY() + 282, 90, 18)) {
            return BTN_CANCEL;
        }
        return 0;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private int angleSliderX() {
        return panelX() + 322;
    }

    private int angleSliderY() {
        return panelY() + 214;
    }

    private int angleSliderW() {
        return 136;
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

        g.text(this.font, tr("mobtracker.edit.title") + ": " + strip(this.name),
                x + 10, y + 8, 0xFFFFFFFF);

        int areaL = x + AREA_X;
        int areaT = y + AREA_Y;
        int areaR = areaL + AREA_W;
        int areaB = areaT + AREA_H;
        g.fill(areaL, areaT, areaR, areaB, 0xFF101013);
        MarkerAssets.Edit noCrop = new MarkerAssets.Edit(0, 0, -1, -1,
                working.rot, working.flipH, working.flipV);
        int[] canvasDim = canvasSize();
        double viewScale = scale();
        g.enableScissor(areaL, areaT, areaR, areaB);
        MarkerAssets.drawStretched(g, this.name, noCrop,
                (int) Math.round(imageX()), (int) Math.round(imageY()),
                Math.max(1, (int) Math.round(canvasDim[0] * viewScale)),
                Math.max(1, (int) Math.round(canvasDim[1] * viewScale)));
        g.disableScissor();

        int clipL = Math.max(areaL, selX);
        int clipT = Math.max(areaT, selY);
        int clipR = Math.min(areaR, selX + selW);
        int clipB = Math.min(areaB, selY + selH);
        g.fill(areaL, areaT, areaR, clipT, 0x88000000);
        g.fill(areaL, clipB, areaR, areaB, 0x88000000);
        g.fill(areaL, clipT, clipL, clipB, 0x88000000);
        g.fill(clipR, clipT, areaR, clipB, 0x88000000);
        g.fill(clipL, clipT, clipR, clipT + 1, 0xFF6FD3FF);
        g.fill(clipL, clipB - 1, clipR, clipB, 0xFF6FD3FF);
        g.fill(clipL, clipT, clipL + 1, clipB, 0xFF6FD3FF);
        g.fill(clipR - 1, clipT, clipR, clipB, 0xFF6FD3FF);

        int rcx = selX + selW / 2;
        int rcy = selY + selH / 2;
        int rcr = selX + selW;
        int rcb = selY + selH;
        int hs = 3;
        int[][] handles = {
                {selX, selY}, {rcr, selY}, {selX, rcb}, {rcr, rcb},
                {rcx, selY}, {rcx, rcb}, {selX, rcy}, {rcr, rcy}
        };
        for (int[] p : handles) {
            g.fill(p[0] - hs, p[1] - hs, p[0] + hs + 1, p[1] + hs + 1, 0xFFFFFFFF);
            g.fill(p[0] - hs + 1, p[1] - hs + 1, p[0] + hs, p[1] + hs, 0xFF1A1A1E);
        }

        button(g, tr("mobtracker.edit.rot_ccw"), x + 322, y + 30, 136, 18, mouseX, mouseY);
        button(g, tr("mobtracker.edit.rot_cw"), x + 322, y + 54, 136, 18, mouseX, mouseY);
        button(g, tr("mobtracker.edit.flip_h"), x + 322, y + 78, 136, 18, mouseX, mouseY);
        button(g, tr("mobtracker.edit.flip_v"), x + 322, y + 102, 136, 18, mouseX, mouseY);
        button(g, tr("mobtracker.edit.reset"), x + 322, y + 126, 136, 18, mouseX, mouseY);
        button(g, squareSelection ? tr("mobtracker.edit.square_on") : tr("mobtracker.edit.square_off"),
                x + 322, y + 150, 136, 18, mouseX, mouseY);

        drawAngleSlider(g, angleSliderX(), angleSliderY(), angleSliderW());
        g.text(this.font, Math.round(working.rot) + "°", x + 322, y + 194, 0xFFA0A0AA);

        g.text(this.font, tr("mobtracker.edit.preview"), x + 322, y + 226, 0xFFA0A0AA);
        g.fill(x + 322, y + 236, x + 458, y + 318, 0xFF101013);
        g.fill(x + 322, y + 236, x + 458, y + 237, 0xFF3A3A42);
        if (previewDirty || previewEdit == null) {
            previewEdit = selectionEdit();
            previewDirty = false;
        }
        MarkerAssets.drawEdit(g, this.name, previewEdit, x + 323, y + 237, 134, 80);

        button(g, tr("mobtracker.edit.save"), x + 10, y + 282, 90, 18, mouseX, mouseY);
        button(g, tr("mobtracker.edit.cancel"), x + 110, y + 282, 90, 18, mouseX, mouseY);

        MarkerAssets.Edit sel = selectionEdit();
        String info = srcW + "×" + srcH + "   " + sel.w + "×" + sel.h
                + "   缩放 " + Math.round(zoom * 100) + "%";
        g.text(this.font, info, x + 10, y + 266, 0xFF888890);
    }

    private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int h,
                        int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, x, y, w, h);
        g.fill(x, y, x + w, y + h, hover ? 0xFF33333C : 0xFF26262C);
        g.fill(x, y, x + w, y + 1, hover ? 0xFF6FD3FF : 0xFF3A3A42);
        g.text(this.font, label, x + (w - this.font.width(label)) / 2, y + (h - 8) / 2, 0xFFE8E8EE);
    }

    private void drawAngleSlider(GuiGraphicsExtractor g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 2, 0xFF2A2A30);
        int knob = x + (int) ((working.rot + 180F) / 360F * w);
        g.fill(x, y, knob, y + 2, 0xFF6FD3FF);
        g.fill(knob - 2, y - 6, knob + 3, y + 8, 0xFFD8D8E0);
    }

    private static String strip(String name) {
        return name.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
    }

    private void setAngle(double mx) {
        double t = (mx - angleSliderX()) / (double) angleSliderW();
        t = Math.max(0.0, Math.min(1.0, t));
        working.rot = Math.round((t * 360.0 - 180.0) * 10.0) / 10.0F;
        previewDirty = true;
    }

    private void openPicker() {
        Minecraft.getInstance().gui.setScreen(new MarkerSelectScreen());
    }

    private int handleAt(double mx, double my) {
        int rcr = selX + selW;
        int rcb = selY + selH;
        int rcx = selX + selW / 2;
        int rcy = selY + selH / 2;
        int tol = 8;
        if (near(mx, my, selX, selY, tol)) {
            return MODE_TL;
        }
        if (near(mx, my, rcr, selY, tol)) {
            return MODE_TR;
        }
        if (near(mx, my, selX, rcb, tol)) {
            return MODE_BL;
        }
        if (near(mx, my, rcr, rcb, tol)) {
            return MODE_BR;
        }
        if (near(mx, my, rcx, selY, tol)) {
            return MODE_T;
        }
        if (near(mx, my, rcx, rcb, tol)) {
            return MODE_B;
        }
        if (near(mx, my, selX, rcy, tol)) {
            return MODE_L;
        }
        if (near(mx, my, rcr, rcy, tol)) {
            return MODE_R;
        }
        boolean inX = mx > selX - 1 && mx < rcr + 1;
        boolean inY = my > selY - 1 && my < rcb + 1;
        boolean onEdge = ((Math.abs(mx - selX) <= 6 || Math.abs(mx - rcr) <= 6) && inY)
                || ((Math.abs(my - selY) <= 6 || Math.abs(my - rcb) <= 6) && inX);
        if (onEdge) {
            return MODE_MOVE;
        }
        return MODE_NONE;
    }

    private static boolean near(double mx, double my, int hx, int hy, int tol) {
        return Math.abs(mx - hx) <= tol && Math.abs(my - hy) <= tol;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() == 2) {
            if (inside(event.x(), event.y(), panelX() + AREA_X, panelY() + AREA_Y, AREA_W, AREA_H)) {
                this.panning = true;
                this.panLastX = event.x();
                this.panLastY = event.y();
            }
            return true;
        }
        int button = buttonAt(event.x(), event.y());
        if (button != 0) {
            switch (button) {
                case BTN_ROT_CW -> {
                    working.rot = (working.rot + 90F) % 360F;
                    previewDirty = true;
                }
                case BTN_ROT_CCW -> {
                    working.rot = (working.rot - 90F) % 360F;
                    previewDirty = true;
                }
                case BTN_FH -> {
                    working.flipH = !working.flipH;
                    previewDirty = true;
                }
                case BTN_FV -> {
                    working.flipV = !working.flipV;
                    previewDirty = true;
                }
                case BTN_RESET -> {
                    working = new MarkerAssets.Edit(0, 0, -1, -1, 0F, false, false);
                    zoom = 1.0;
                    panX = 0;
                    panY = 0;
                    selX = panelX() + AREA_X;
                    selY = panelY() + AREA_Y;
                    selW = AREA_W;
                    selH = AREA_H;
                    previewDirty = true;
                }
                case BTN_SAVE -> {
                    MarkerAssets.Edit saved = selectionEdit();
                    saved.viewZoom = (float) zoom;
                    saved.viewPanX = (float) panX;
                    saved.viewPanY = (float) panY;
                    MarkerAssets.setEdit(this.scope, this.name, saved);
                    openPicker();
                }
                case BTN_SQUARE -> squareSelection = !squareSelection;
                case BTN_CANCEL -> openPicker();
                default -> {
                }
            }
            return true;
        }
        if (inside(event.x(), event.y(), angleSliderX() - 2, angleSliderY() - 8,
                angleSliderW() + 4, 18)) {
            this.draggingAngle = true;
            setAngle(event.x());
            return true;
        }
        // 先判把手（把手可能有一半在编辑区外），再判是否在编辑区
        int handle = handleAt(event.x(), event.y());
        boolean inArea = inside(event.x(), event.y(), panelX() + AREA_X, panelY() + AREA_Y,
                AREA_W, AREA_H);
        if (handle == MODE_NONE && !inArea) {
            return false;
        }
        this.dragStartX = (int) event.x();
        this.dragStartY = (int) event.y();
        this.baseSelX = selX;
        this.baseSelY = selY;
        this.baseSelW = selW;
        this.baseSelH = selH;
        if (handle == MODE_NONE) {
            this.mode = MODE_NEW;
            this.selX = (int) event.x();
            this.selY = (int) event.y();
            this.selW = 2;
            this.selH = 2;
            this.baseSelX = selX;
            this.baseSelY = selY;
        } else {
            this.mode = handle;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.panning) {
            panX += event.x() - panLastX;
            panY += event.y() - panLastY;
            panLastX = event.x();
            panLastY = event.y();
            clampPan();
            return true;
        }
        if (this.draggingAngle) {
            setAngle(event.x());
            return true;
        }
        if (this.mode == MODE_NONE) {
            return super.mouseDragged(event, dragX, dragY);
        }
        int mx = (int) event.x();
        int my = (int) event.y();
        if (this.mode == MODE_NEW) {
            int w = Math.max(2, Math.abs(mx - dragStartX));
            int h = Math.max(2, Math.abs(my - dragStartY));
            if (squareSelection) {
                int side = Math.max(w, h);
                w = side;
                h = side;
            }
            selX = mx >= dragStartX ? dragStartX : dragStartX - w;
            selY = my >= dragStartY ? dragStartY : dragStartY - h;
            selW = w;
            selH = h;
            clampSelection();
            previewDirty = true;
            return true;
        }
        int left = baseSelX;
        int top = baseSelY;
        int right = baseSelX + baseSelW;
        int bottom = baseSelY + baseSelH;
        switch (this.mode) {
            case MODE_MOVE -> {
                selX = baseSelX + (mx - dragStartX);
                selY = baseSelY + (my - dragStartY);
                clampSelection();
                previewDirty = true;
                return true;
            }
            case MODE_L, MODE_TL, MODE_BL -> left = Math.min(mx, right - 2);
            case MODE_R, MODE_TR, MODE_BR -> right = Math.max(mx, left + 2);
            default -> {
            }
        }
        switch (this.mode) {
            case MODE_T, MODE_TL, MODE_TR -> top = Math.min(my, bottom - 2);
            case MODE_B, MODE_BL, MODE_BR -> bottom = Math.max(my, top + 2);
            default -> {
            }
        }
        int w = Math.max(2, right - left);
        int h = Math.max(2, bottom - top);
        if (squareSelection) {
            int side = Math.max(w, h);
            if ((this.mode & 0) == 0) {
                // 角/边缩放：向左/上扩展时保持右/下边不动
            }
            boolean growLeft = (this.mode == MODE_L || this.mode == MODE_TL || this.mode == MODE_BL);
            boolean growTop = (this.mode == MODE_T || this.mode == MODE_TL || this.mode == MODE_TR);
            right = growLeft ? right : left + side;
            bottom = growTop ? bottom : top + side;
            left = growLeft ? right - side : left;
            top = growTop ? bottom - side : top;
            w = side;
            h = side;
        }
        selX = left;
        selY = top;
        selW = w;
        selH = h;
        clampSelection();
        previewDirty = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.panning = false;
        this.mode = MODE_NONE;
        this.draggingAngle = false;
        this.previewDirty = true;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, panelX() + AREA_X, panelY() + AREA_Y, AREA_W, AREA_H)) {
            double next = zoom + (scrollY > 0 ? 0.1 : -0.1);
            zoom = Math.max(0.3, Math.min(4.0, Math.round(next * 10) / 10.0));
            clampPan();
            previewDirty = true;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(new MarkerSelectScreen());
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
