package dev.local.mobtracker;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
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
        super(Component.translatable("mobtracker.title"));
        this.initialFilter = initialFilter == null ? "" : initialFilter;
        this.returnTo = returnTo;
    }

    /** Translated text, resolved in the player's current language. */
    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Override
    public void onClose() {
        if (this.returnTo != null) {
            Minecraft.getInstance().setScreenAndShow(this.returnTo);
            return;
        }
        super.onClose();
    }

    @Override
    protected void init() {
        this.searchBox = new EditBox(this.font, this.width / 2 - 100, 42, 200, 20,
                Component.translatable("mobtracker.search.hint"));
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
            list.add(new Row(tr("mobtracker.list.nearby"), null, true));
            for (Tracker.TypeEntry mob : mobs) {
                list.add(new Row(tr("mobtracker.row.mob", mob.name(), String.format("%.0f", mob.distance())),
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
            list.add(new Row(tr("mobtracker.list.drops"), null, true));
            int shown = 0;
            for (List<Drops.Entry> sources : byItem.values()) {
                if (shown++ >= MAX_DROPS) {
                    list.add(new Row(tr("mobtracker.list.more", byItem.size() - MAX_DROPS), null, true));
                    break;
                }
                sources.sort(Comparator.comparingDouble(Drops.Entry::perKill).reversed());
                Drops.Entry best = sources.get(0);
                String chance = best.chance() >= 0.995 ? "100%" : String.format("%.1f%%", best.chance() * 100.0);
                String count = best.min() == best.max()
                        ? tr("mobtracker.count.one", String.valueOf(best.min()))
                        : tr("mobtracker.count.range", String.valueOf(best.min()), String.valueOf(best.max()));

                List<String> names = sources.stream()
                        .map(e -> Tracker.entityName(e.type(), e.typeName()))
                        .distinct().collect(Collectors.toList());
                String from;
                if (names.size() == 1) {
                    from = names.get(0);
                } else {
                    String sep = tr("mobtracker.list.sep");
                    from = String.join(sep, names.subList(0, Math.min(3, names.size())));
                    if (names.size() > 3) {
                        from = tr("mobtracker.list.etc", from, String.valueOf(names.size()));
                    }
                }
                list.add(new Row(tr("mobtracker.row.drop", best.itemName(), from, chance, count),
                        () -> Tracker.selectType(best.type(), Tracker.entityName(best.type(), best.typeName())), false));
            }
        }

        if (searching) {
            List<Sources.Hit> otherSources = Sources.search(filter);
            if (!otherSources.isEmpty()) {
                list.add(new Row(tr("mobtracker.list.sources"), null, true));
                for (Sources.Hit hit : otherSources) {
                    Runnable action = null;
                    if (hit.mob() != null) {
                        var mob = hit.mob();
                        String mobName = mob.getDescription().getString();
                        action = () -> Tracker.selectType(mob, mobName);
                    }
                    list.add(new Row(tr("mobtracker.row.source", hit.itemName(), hit.description()), action, false));
                }
            }
        }

        this.rows = list;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);

        int left = this.width / 2 - LIST_WIDTH / 2;
        int y = LIST_TOP;

        if (this.rows.isEmpty()) {
            g.text(this.font, tr("mobtracker.list.empty"), left, y, 0xFFAAAAAA);
        }

        for (Row row : this.rows) {
            boolean hover = !row.header() && mouseX >= left && mouseX <= left + LIST_WIDTH
                    && mouseY >= y - 2 && mouseY < y + ROW_HEIGHT - 3;
            int color = row.header() ? 0xFF8A8A8A : (hover ? 0xFFFFFF80 : 0xFFFFFFFF);
            g.text(this.font, row.text(), left + 4, y, color);
            y += ROW_HEIGHT;
            if (y > this.height - 44) {
                break;
            }
        }

        String footer = tr("mobtracker.footer.drops", String.valueOf(this.dropCount));
        g.text(this.font, footer, left + 4, this.height - 34, 0xFF707070);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int left = this.width / 2 - LIST_WIDTH / 2;
        int y = LIST_TOP;
        for (Row row : this.rows) {
            if (!row.header() && event.x() >= left && event.x() <= left + LIST_WIDTH
                    && event.y() >= y - 2 && event.y() < y + ROW_HEIGHT - 3) {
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
