package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.gui.CommandScreen;
import com.talhanation.recruits.client.gui.commandscreen.ICommandCategory;
import com.talhanation.recruits.client.gui.group.RecruitsCategoryButton;
import com.talhanation.recruits.client.gui.group.RecruitsCommandButton;
import com.talhanation.recruits.client.gui.group.RecruitsFormationButton;
import com.talhanation.recruits.client.gui.group.RecruitsGroupButton;
import com.talhanation.recruits.client.events.CommandCategoryManager;
import com.talhanation.recruits.client.ClientManager;
import com.talhanation.recruits.world.RecruitsGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Sorts the command screen: tabs in the header, then the groups, then the orders in named columns by what they do. */
public final class CommandLayout {
    private static final int LEFT = 194, GAP = 8, ROW_STEP = 21, BUTTON_HEIGHT = 18;
    private static final String KEY = "gui.recruits.command.text.";

    /** A named column and its orders from top to bottom, by the end of the mod's text key. */
    private record Column(String name, ItemLike icon, int color, List<String> orders) {
        Column(String name, ItemLike icon, int color, String... orders) { this(name, icon, color, List.of(orders)); }
    }

    private static final List<List<Column>> TABS = List.of(
            List.of(new Column("Behavior", Items.IRON_SWORD, OpenField.RED, "passive", "neutral", "aggressive", "raid"),
                    new Column("Attack", Items.TARGET, OpenField.GOLD, "attack", "clearTargets"),
                    new Column("Ranged Fire", Items.BOW, OpenField.GREEN, "fire_at_will", "hold_fire", "strategic_fire", "hold_strategic_fire"),
                    new Column("Shields", Items.IRON_CHESTPLATE, OpenField.BLUE, "shields_up", "shields_down")),
            List.of(new Column("Go", Items.LEATHER_BOOTS, OpenField.GREEN, "move", "forward", "backward"),
                    new Column("Stay", Items.RED_BANNER, OpenField.BLUE, "holdPos", "backToPos", "face"),
                    new Column("Follow or Roam", Items.COMPASS, OpenField.GOLD, "follow", "wander")),
            List.of(new Column("Mount", Items.SADDLE, OpenField.GOLD, "mount", "backToMount", "dismount"),
                    new Column("Supplies", Items.BREAD, OpenField.GREEN, "upkeep", "clear_upkeep", "rest"),
                    new Column("More", Items.WRITABLE_BOOK, OpenField.BLUE, "protect", "team")));

    private record Heading(ItemLike icon, String text, int x, int y) {}

    private static final List<Heading> headings = new ArrayList<>();
    private static final Map<String, AbstractWidget> orders = new HashMap<>();

    private CommandLayout() {}

    public static void apply(CommandScreen screen) {
        int x = screen.width / 2, y = screen.height / 2;
        List<AbstractWidget> formations = new ArrayList<>(), tabs = new ArrayList<>(), unknown = new ArrayList<>();
        headings.clear();
        orders.clear();
        OpenField.clearTints();
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget w)) continue;
            int middle = w.getX() + w.getWidth() / 2;
            if (w instanceof RecruitsCategoryButton) tabs.add(w);
            else if (w instanceof RecruitsFormationButton) formations.add(w);
            else if (w instanceof RecruitsCommandButton) {
                String key = RecruitsLook.key(w.getMessage());
                w.setMessage(RecruitsLook.label(w.getMessage()));
                if (key.startsWith(KEY)) orders.put(key.substring(KEY.length()), w);
                else unknown.add(w);
            }
            else if (w instanceof RecruitsGroupButton) {
                w.setX(x - LEFT + (w.getX() - x + 200) / 45 * 43);
                w.setY(y - 95);
            }
            else other(w, x, y, middle);
        }

        List<Column> tab = TABS.stream().filter(t -> t.stream().anyMatch(c -> c.orders.stream().anyMatch(orders::containsKey)))
                .findFirst().orElse(List.of(new Column("Orders", Items.WRITABLE_BOOK, OpenField.BLUE)));
        Set<String> placed = new HashSet<>();
        int width = (2 * LEFT + GAP) / Math.max(3, tab.size()) - GAP, column = 0, row = 0;
        for (Column c : tab) {
            int left = x - LEFT + column++ * (width + GAP);
            headings.add(new Heading(c.icon, c.name, left, y - 33));
            row = 0;
            for (String order : c.orders) {
                AbstractWidget w = orders.get(order);
                if (w == null || !placed.add(order)) continue;
                OpenField.tint(w, c.color);
                place(w, left, y - 21 + row++ * ROW_STEP, width, BUTTON_HEIGHT);
            }
        }
        // Orders this list doesn't know (a newer version, an add-on) go under the last column.
        orders.forEach((order, w) -> { if (!placed.contains(order)) unknown.add(w); });
        for (AbstractWidget w : unknown)
            place(w, x - LEFT + (column - 1) * (width + GAP), y - 21 + row++ * ROW_STEP, width, BUTTON_HEIGHT);
        if (!formations.isEmpty()) headings.add(new Heading(Items.WHITE_BANNER, "Formation", x - LEFT, y + 48));

        formations.sort(Comparator.comparingInt(AbstractWidget::getX));
        for (int i = 0; i < formations.size(); i++)
            place(formations.get(i), x - (formations.size() * 23 - 2) / 2 + i * 23, y + 62, 21, 21);

        List<ICommandCategory> categories = CommandCategoryManager.getCategories();
        int tabX = x - LEFT;
        for (int i = 0; i < tabs.size() && i < categories.size(); i++) {
            String name = categories.get(i).getToolTipName().getString().replaceFirst(" Commands$", "");
            AbstractWidget button = tabs.get(i);
            button.setMessage(Component.literal(name));
            button.setTooltip(null);
            place(button, tabX, y - 118, 32 + Minecraft.getInstance().font.width(name), 19);
            tabX += button.getWidth() + 2;
        }
    }

    /** Draws the panel and the column names, and marks the orders that every picked group is following, as far as the mod tells us. */
    public static void draw(GuiGraphics g, int x, int y) {
        OpenField.panel(g, x - LEFT - 8, y - 120, 2 * LEFT + 16, 211);
        g.fill(x - LEFT, y - 38, x + LEFT, y - 37, RecruitsLook.FIELD_EDGE);
        for (Heading h : headings) OpenField.heading(g, Minecraft.getInstance().font, h.icon, h.text, h.x, h.y);
        if (ClientManager.groups == null) return;
        List<RecruitsGroup> picked = ClientManager.groups.stream().filter(group -> !group.isDisabled() && group.getCount() > 0).toList();
        if (picked.isEmpty()) return;
        for (String behavior : TABS.getFirst().getFirst().orders)
            mark(behavior, picked, group -> {
                Component state = ClientManager.getGroupAggroState(group.getUUID());
                return state != null && RecruitsLook.key(state).equals(KEY + behavior);
            });
        for (String state : List.of("hold_fire", "strategic_fire", "shields_up"))
            mark(state, picked, group -> {
                Set<String> states = ClientManager.getGroupSpecialStates(group.getUUID());
                return states != null && states.contains(state);
            });
    }

    private static void mark(String order, List<RecruitsGroup> picked, Predicate<RecruitsGroup> follows) {
        AbstractWidget w = orders.get(order);
        if (w != null && picked.stream().allMatch(follows)) RecruitsLook.picked.add(w);
    }

    /** The group editor button across from the tabs, and the two switches beside the formations. */
    private static void other(AbstractWidget w, int x, int y, int middle) {
        if (w.getY() == y + 70) {
            boolean tight = middle > x;
            boolean on = tight ? CommandScreen.tightFormation : CommandScreen.holdFormation;
            Component name = Component.translatable(tight ? "gui.recruits.command.text.tight" : "gui.recruits.command.text.hold_formation");
            w.setMessage(name.copy().append(on ? ": On" : ": Off").withStyle(s -> on ? s.withColor(RecruitsLook.CORAL & 0xFFFFFF) : s));
            place(w, tight ? x + LEFT - 78 : x - LEFT, y + 63, 78, BUTTON_HEIGHT);
        } else if (w.getY() == y - 100) {
            w.setMessage(Component.literal("Edit Groups"));
            place(w, x + LEFT - 76, y - 118, 76, 16);
        }
    }

    private static void place(AbstractWidget w, int x, int y, int width, int height) {
        w.setX(x);
        w.setY(y);
        w.setWidth(width);
        w.setHeight(height);
    }
}
