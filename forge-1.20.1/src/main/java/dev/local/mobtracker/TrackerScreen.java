package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One search box. With an empty box it lists nearby mobs and the drops of those
 * mobs; typing searches the whole loot index. Drops are merged per item.
 */
public class TrackerScreen extends Screen {
    private record Row(String text, Runnable action, boolean header) {
    }

    private static final int LIST_TOP = 72;
    private static final int ROW_HEIGHT = 13;
    private static final int LIST_WIDTH = 320;
    private static final int MAX_DROPS = 60;

    private EditBox searchBox;
    private List<Row> rows = List.of();
    private int dropCount;
    private final String initialFilter;
    private final Screen returnTo;

    public TrackerScreen() {
        this("", null);
    }

    /** Opens with a pre-filled search, e.g. the item hovered in a container. */
    public TrackerScreen(String initialFilter) {
        this(initialFilter, null);
    }

    /** Opens over a container and returns to it when closed. */
    public TrackerScreen(String initialFilter, Screen returnTo) {
        super(Component.literal("生物追踪"));
        this.initialFilter = initialFilter == null ? "" : initialFilter;
        this.returnTo = returnTo;
    }

    @Override
    public void onClose() {
        if (this.returnTo != null) {
            Minecraft.getInstance().setScreen(this.returnTo);
            return;
        }
        super.onClose();
    }

    @Override
    protected void init() {
        this.searchBox = new EditBox(this.font, this.width / 2 - 100, 42, 200, 20, Component.literal("搜生物或物品"));
        this.searchBox.setResponder(value -> refresh());
        this.addRenderableWidget(this.searchBox);
        this.setInitialFocus(this.searchBox);
        if (!this.initialFilter.isEmpty()) {
            this.searchBox.setValue(this.initialFilter);
        }
        refresh();
    }

    private void refresh() {
        String filter = this.searchBox == null ? "" : this.searchBox.getValue();
        boolean searching = !filter.trim().isEmpty();
        List<Row> list = new ArrayList<>();

        var mobs = Tracker.nearbyTypes(filter);
        if (!mobs.isEmpty()) {
            list.add(new Row("— 附近生物 —", null, true));
            for (Tracker.TypeEntry mob : mobs) {
                list.add(new Row(String.format("%s   %.0fm", mob.name(), mob.distance()),
                        () -> Tracker.select(mob.name()), false));
            }
        }

        Drops.ensureBuilt();
        List<Drops.Entry> drops;
        if (searching) {
            drops = Drops.search(filter);
        } else {
            Set<String> names = new LinkedHashSet<>();
            for (Tracker.TypeEntry mob : mobs) {
                names.add(mob.name());
            }
            drops = Drops.forMobs(names);
        }
        this.dropCount = drops.size();

        Map<String, List<Drops.Entry>> byItem = new LinkedHashMap<>();
        for (Drops.Entry drop : drops) {
            byItem.computeIfAbsent(drop.key() + "|" + drop.typeName(), k -> new ArrayList<>()).add(drop);
        }
        if (!byItem.isEmpty()) {
            list.add(new Row("— 物品掉落 —", null, true));
            int shown = 0;
            for (List<Drops.Entry> sources : byItem.values()) {
                if (shown++ >= MAX_DROPS) {
                    list.add(new Row("…还有 " + (byItem.size() - MAX_DROPS) + " 种物品，输入名字缩小范围", null, true));
                    break;
                }
                sources.sort(Comparator.comparingDouble(Drops.Entry::perKill).reversed());
                Drops.Entry best = sources.get(0);
                String chance = best.chance() >= 0.995 ? "100%" : String.format("%.1f%%", best.chance() * 100.0);
                String count = best.min() == best.max() ? (best.min() + "个") : (best.min() + "-" + best.max() + "个");

                List<String> names = sources.stream().map(Drops.Entry::typeName).distinct().collect(Collectors.toList());
                String from;
                if (names.size() == 1) {
                    from = names.get(0);
                } else {
                    from = String.join("、", names.subList(0, Math.min(3, names.size())));
                    if (names.size() > 3) {
                        from += " 等" + names.size() + "个";
                    }
                }
                list.add(new Row(String.format("%s ← %s   %s  %s", best.itemName(), from, chance, count),
                        () -> Tracker.selectType(best.type(), best.typeName()), false));
            }
        }

        if (searching) {
            List<Sources.Hit> otherSources = Sources.search(filter);
            if (!otherSources.isEmpty()) {
                list.add(new Row("— 其他来源 —", null, true));
                for (Sources.Hit hit : otherSources) {
                    Runnable action = null;
                    if (hit.mob() != null) {
                        var mob = hit.mob();
                        String mobName = mob.getDescription().getString();
                        action = () -> Tracker.selectType(mob, mobName);
                    }
                    list.add(new Row(hit.itemName() + " —— " + hit.description(), action, false));
                }
            }
        }

        this.rows = list;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        int left = this.width / 2 - LIST_WIDTH / 2;
        int y = LIST_TOP;

        if (this.rows.isEmpty()) {
            graphics.drawString(this.font, "没有匹配的生物或掉落", left, y, 0xFFAAAAAA, false);
        }

        for (Row row : this.rows) {
            boolean hover = !row.header() && mouseX >= left && mouseX <= left + LIST_WIDTH
                    && mouseY >= y - 2 && mouseY < y + ROW_HEIGHT - 3;
            int color = row.header() ? 0xFF8A8A8A : (hover ? 0xFFFFFF80 : 0xFFFFFFFF);
            graphics.drawString(this.font, row.text(), left + 4, y, color, false);
            y += ROW_HEIGHT;
            if (y > this.height - 44) {
                break;
            }
        }

        String footer = "掉落数据: " + this.dropCount + " 条";
        graphics.drawString(this.font, footer, left + 4, this.height - 34, 0xFF707070, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int left = this.width / 2 - LIST_WIDTH / 2;
        int y = LIST_TOP;
        for (Row row : this.rows) {
            if (!row.header() && mouseX >= left && mouseX <= left + LIST_WIDTH
                    && mouseY >= y - 2 && mouseY < y + ROW_HEIGHT - 3) {
                if (row.action() == null) {
                    return true;
                }
                row.action().run();
                this.onClose();
                return true;
            }
            y += ROW_HEIGHT;
            if (y > this.height - 44) {
                break;
            }
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
