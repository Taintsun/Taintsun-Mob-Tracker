package dev.local.mobtracker;

import net.minecraft.Util;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Bug report screen: the player writes what went wrong, the mod bundles that text
 * with the environment and the newest log/crash report into one zip.
 */
public class FeedbackScreen extends Screen {
    private static final int PANEL_W = 470;
    private static final int PANEL_H = 300;
    private static final int AREA_X = 12;
    private static final int AREA_Y = 30;
    private static final int AREA_W = PANEL_W - 24;
    private static final int AREA_H = 170;
    private static final String ISSUE_URL = "https://github.com/Taintsun/Taintsun-Mob-Tracker/issues";

    private EditBox input;
    private int pressedId;
    private String status = "";
    private long statusAt;
    private int scrollLines;
    private int lastCaretLine;

    public FeedbackScreen() {
        super(Component.translatable("mobtracker.feedback.title"));
    }

    private int panelX() {
        return (this.width - PANEL_W) / 2;
    }

    private int panelY() {
        return (this.height - PANEL_H) / 2;
    }

    private int buttonY() {
        return panelY() + 210;
    }

    @Override
    protected void init() {
        super.init();
        this.input = new EditBox(this.font, panelX() + AREA_X + 4, panelY() + AREA_Y + 4,
                AREA_W - 8, 14, Component.translatable("mobtracker.feedback.hint"));
        this.input.setBordered(false);
        this.input.setTextColor(0xFFFFFFFF);
        this.input.setMaxLength(20000);
        this.addWidget(this.input);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        int x = panelX();
        int y = panelY();

        g.fill(0, 0, this.width, this.height, 0x90000000);
        g.fill(x - 3, y - 3, x + PANEL_W + 3, y + PANEL_H + 3, 0xFF0E0E10);
        g.fill(x, y, x + PANEL_W, y + PANEL_H, 0xFF1A1A1E);
        g.fill(x, y, x + PANEL_W, y + 1, 0xFF3A3A42);
        g.drawString(this.font, tr("mobtracker.feedback.title"), x + 12, y + 10, 0xFFFFFFFF);

        int bx = x + AREA_X;
        int by = y + AREA_Y;
        boolean focused = this.input != null && this.input.isFocused();
        int border = focused ? 0xFF6FD3FF : 0xFF3A3A42;
        g.fill(bx, by, bx + AREA_W, by + AREA_H, 0xFF101013);
        g.fill(bx, by, bx + AREA_W, by + 1, border);
        g.fill(bx, by + AREA_H - 1, bx + AREA_W, by + AREA_H, border);
        g.fill(bx, by, bx + 1, by + AREA_H, border);
        g.fill(bx + AREA_W - 1, by, bx + AREA_W, by + AREA_H, border);

        String value = this.input == null ? "" : this.input.getValue();
        if (value.isEmpty() && !focused) {
            g.drawString(this.font, tr("mobtracker.feedback.hint"), bx + 5, by + 5, 0xFF6E6E78);
        } else {
            int maxWidth = AREA_W - 12;
            int lineHeight = 10;
            int maxLines = Math.max(1, (AREA_H - 8) / lineHeight);
            int cursor = this.input == null ? 0 : this.input.getCursorPosition();

            // 先按宽度拆行，同时记录光标所在行与列
            java.util.List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            int caretLine = 0;
            int caretX = 0;
            for (int i = 0; i < value.length(); i++) {
                String ch = String.valueOf(value.charAt(i));
                if (this.font.width(line + ch) > maxWidth && line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                line.append(ch);
                if (i + 1 == cursor) {
                    caretLine = lines.size();
                    caretX = this.font.width(line.toString());
                }
            }
            lines.add(line.toString());
            if (cursor == 0) {
                caretLine = 0;
                caretX = 0;
            }

            // 光标所在行变化时自动跟随；滚轮可临时上下翻
            if (caretLine != this.lastCaretLine) {
                this.lastCaretLine = caretLine;
                if (caretLine < this.scrollLines) {
                    this.scrollLines = caretLine;
                } else if (caretLine >= this.scrollLines + maxLines) {
                    this.scrollLines = caretLine - maxLines + 1;
                }
            }
            this.scrollLines = Math.max(0, Math.min(this.scrollLines, Math.max(0, lines.size() - maxLines)));
            int scroll = this.scrollLines;
            int lineY = by + 5;
            for (int i = scroll; i < lines.size() && i < scroll + maxLines; i++) {
                g.drawString(this.font, lines.get(i), bx + 5, lineY, 0xFFFFFFFF);
                lineY += lineHeight;
            }
            if (focused && caretLine >= scroll && caretLine < scroll + maxLines
                    && (System.currentTimeMillis() / 500L) % 2L == 0L) {
                int cy = by + 5 + (caretLine - scroll) * lineHeight;
                g.fill(bx + 5 + caretX, cy, bx + 5 + caretX + 1, cy + 8, 0xFFFFFFFF);
            }
        }

        int by2 = buttonY();
        textButton(g, tr("mobtracker.feedback.make"), x + 12, by2, 140, 20, 1, mouseX, mouseY);
        textButton(g, tr("mobtracker.feedback.copy"), x + 160, by2, 140, 20, 2, mouseX, mouseY);
        textButton(g, tr("mobtracker.feedback.open"), x + 308, by2, 150, 20, 3, mouseX, mouseY);

        if (!this.status.isEmpty() && System.currentTimeMillis() - this.statusAt < 6000L) {
            g.drawString(this.font, this.status, x + 12, by2 + 30, 0xFF8FE08F);
        }
        g.drawString(this.font, tr("mobtracker.feedback.close_hint"), x + 12, y + PANEL_H - 18, 0xFF8A8A94);

    }

    private void textButton(GuiGraphics g, String label, int x, int y, int w, int h,
                            int id, int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, x, y, w, h);
        int border = this.pressedId == id ? 0xFF6FD3FF : (hover ? 0xFF9A9AA6 : 0xFF3A3A42);
        g.fill(x, y, x + w, y + h, 0xFF0E0E10);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        g.drawString(this.font, label, x + (w - this.font.width(label)) / 2, y + (h - 8) / 2, 0xFFE8E8EE);
    }

    private boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
        if (super.mouseClicked(mouseX, mouseY, mouseButton)) {
            return true;
        }
        double mx = mouseX;
        double my = mouseY;
        int x = panelX();
        int y = panelY();

        if (inside(mx, my, x + AREA_X, y + AREA_Y, AREA_W, AREA_H)) {
            if (this.input != null) {
                this.setFocused(this.input);     // 让 Screen 把键盘事件转给它
                this.input.setFocused(true);
            }
            return true;
        }
        if (this.input != null) {
            this.setFocused(null);
            this.input.setFocused(false);
        }

        int by = buttonY();
        if (inside(mx, my, x + 12, by, 140, 20)) {
            this.pressedId = 1;
            makeReport();
            return true;
        }
        if (inside(mx, my, x + 160, by, 140, 20)) {
            this.pressedId = 2;
            copySummary();
            return true;
        }
        if (inside(mx, my, x + 308, by, 150, 20)) {
            this.pressedId = 3;
            openIssuePage();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = panelX();
        int y = panelY();
        if (inside(mouseX, mouseY, x + AREA_X, y + AREA_Y, AREA_W, AREA_H)) {
            this.scrollLines -= (int) Math.signum(scrollY) * 2;
            this.scrollLines = Math.max(0, this.scrollLines);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int mouseButton) {
        this.pressedId = 0;
        return super.mouseReleased(mouseX, mouseY, mouseButton);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(new MarkerHubScreen());
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    private String description() {
        return this.input == null || this.input.getValue().isEmpty()
                ? "(no description)" : this.input.getValue();
    }

    // ---- 报告生成 ----

    private Path feedbackDir() {
        return gameDir().resolve("config").resolve("mobtracker").resolve("feedback");
    }

    private String stamp() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
    }

    private void makeReport() {
        try {
            Path root = feedbackDir();
            Path dir = root.resolve("feedback-" + stamp());
            Files.createDirectories(dir);

            Files.writeString(dir.resolve("report.txt"), description(), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("env.txt"), environment(), StandardCharsets.UTF_8);

            Path game = gameDir();
            Path log = game.resolve("logs").resolve("latest.log");
            if (Files.isRegularFile(log)) {
                Files.copy(log, dir.resolve("latest.log"));
            }
            Path crash = newestCrash(game.resolve("crash-reports"));
            if (crash != null) {
                Files.copy(crash, dir.resolve(crash.getFileName().toString()));
            }

            Path zip = root.resolve(dir.getFileName() + ".zip");
            zipDir(dir, zip);
            try (var files = Files.walk(dir)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                    }
                });
            }

            this.status = tr("mobtracker.feedback.done") + " " + zip.getFileName();
            net.minecraft.Util.getPlatform().openPath(root);
        } catch (Throwable t) {
            this.status = tr("mobtracker.feedback.failed") + " " + t.getMessage();
        }
        this.statusAt = System.currentTimeMillis();
    }

    private void copySummary() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(tr("mobtracker.feedback.title")).append('\n');
            sb.append(description()).append("\n\n");
            sb.append(environment());
            Minecraft.getInstance().keyboardHandler.setClipboard(sb.toString());
            this.status = tr("mobtracker.feedback.copied");
        } catch (Throwable t) {
            this.status = tr("mobtracker.feedback.failed");
        }
        this.statusAt = System.currentTimeMillis();
    }

    private void openIssuePage() {
        boolean opened = false;
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", ISSUE_URL).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", ISSUE_URL).start();
            } else {
                new ProcessBuilder("xdg-open", ISSUE_URL).start();
            }
            opened = true;
        } catch (Throwable ignored) {
            opened = false;
        }
        this.status = opened ? tr("mobtracker.feedback.opened") : ISSUE_URL;
        this.statusAt = System.currentTimeMillis();
    }

    private Path gameDir() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir();
    }

    private String environment() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        sb.append("mod: mobtracker 1.1.0\n");
        sb.append("minecraft: ").append(net.minecraft.SharedConstants.getCurrentVersion().getName()).append('\n');
        sb.append("java: ").append(System.getProperty("java.version"))
          .append(" (").append(System.getProperty("java.vendor")).append(")\n");
        sb.append("os: ").append(System.getProperty("os.name")).append(' ')
          .append(System.getProperty("os.version")).append(' ')
          .append(System.getProperty("os.arch")).append('\n');
        sb.append("guiScale: ").append(mc.options.guiScale().get()).append('\n');
        boolean xaero = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("xaerominimap");
        sb.append("xaero: ").append(xaero ? "yes" : "no").append('\n');
        sb.append("mods:\n");
        List<net.fabricmc.loader.api.ModContainer> mods =
                new ArrayList<>(net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods());
        mods.sort(Comparator.comparing(m -> m.getMetadata().getId()));
        for (net.fabricmc.loader.api.ModContainer mod : mods) {
            sb.append("  ").append(mod.getMetadata().getId()).append(' ')
              .append(mod.getMetadata().getVersion().getFriendlyString()).append('\n');
        }
        return sb.toString();
    }

    private Path newestCrash(Path dir) {
        if (!Files.isDirectory(dir)) {
            return null;
        }
        try (var stream = Files.list(dir)) {
            return stream.filter(p -> p.getFileName().toString().endsWith(".txt"))
                    .max(Comparator.comparingLong(p -> p.toFile().lastModified()))
                    .orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private void zipDir(Path dir, Path zip) throws IOException {
        try (OutputStream out = Files.newOutputStream(zip);
             ZipOutputStream zos = new ZipOutputStream(out)) {
            try (var stream = Files.list(dir)) {
                for (Path file : stream.sorted().toList()) {
                    if (Files.isDirectory(file)) {
                        continue;
                    }
                    zos.putNextEntry(new ZipEntry(file.getFileName().toString()));
                    zos.write(Files.readAllBytes(file));
                    zos.closeEntry();
                }
            }
        }
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }
}
