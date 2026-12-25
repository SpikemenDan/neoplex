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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Sorts the command screen: a title and folder tabs, then the groups, then the orders in named columns by what they do. */
public final class CommandLayout {
    private static final int LEFT = 194, GAP = 8, TAB_GAP = 2, ROW_STEP = 20, BUTTON_HEIGHT = 18;
    private static final String KEY = "gui.recruits.command.text.";

    /** A named column and its orders from top to bottom, by the end of the mod's text key. */
    private record Column(String name, List<String> orders) {
        Column(String name, String... orders) { this(name, List.of(orders)); }
    }

    private static final List<List<Column>> TABS = List.of(
            List.of(new Column("Behavior", "passive", "neutral", "aggressive", "raid"),
                    new Column("Attack", "attack", "clearTargets"),
                    new Column("Ranged Fire", "fire_at_will", "hold_fire", "strategic_fire", "hold_strategic_fire"),
                    new Column("Shields", "shields_up", "shields_down")),
            List.of(new Column("Go", "move", "forward", "backward"),
                    new Column("Stay", "holdPos", "backToPos", "face"),
                    new Column("Follow or Roam", "follow", "wander")),
            List.of(new Column("Mount", "mount", "backToMount", "dismount"),
                    new Column("Supplies", "upkeep", "clear_upkeep", "rest"),
                    new Column("More", "protect", "team")));

    private record Heading(String text, int x, int y) {}

    private static final List<Heading> headings = new ArrayList<>();
    private static final Map<String, AbstractWidget> orders = new HashMap<>();

    /** The Hold and Tight buttons, while they are on. */
    private static final List<AbstractWidget> switchedOn = new ArrayList<>();

    private CommandLayout() {}

    public static void apply(CommandScreen screen) {
        int x = screen.width / 2, y = screen.height / 2;
        List<AbstractWidget> formations = new ArrayList<>(), tabs = new ArrayList<>(), unknown = new ArrayList<>();
        headings.clear();
        orders.clear();
        switchedOn.clear();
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
                w.setY(y - 82);
            }
            else other(w, x, y, middle);
        }

        List<Column> tab = TABS.stream().filter(t -> t.stream().anyMatch(c -> c.orders.stream().anyMatch(orders::containsKey)))
                .findFirst().orElse(List.of(new Column("Orders")));
        Set<String> placed = new HashSet<>();
        int width = (2 * LEFT + GAP) / Math.max(3, tab.size()) - GAP, column = 0, row = 0;
        for (Column c : tab) {
            int left = x - LEFT + column++ * (width + GAP);
            headings.add(new Heading(c.name, left, y - 21));
            row = 0;
            for (String order : c.orders) {
                AbstractWidget w = orders.get(order);
                if (w == null || !placed.add(order)) continue;
                place(w, left, y - 9 + row++ * ROW_STEP, width, BUTTON_HEIGHT);
            }
        }
        // Orders this list doesn't know (a newer version, an add-on) go under the last column.
        orders.forEach((order, w) -> { if (!placed.contains(order)) unknown.add(w); });
        for (AbstractWidget w : unknown)
            place(w, x - LEFT + (column - 1) * (width + GAP), y - 9 + row++ * ROW_STEP, width, BUTTON_HEIGHT);
        if (!formations.isEmpty()) headings.add(new Heading("Formation", x - LEFT, y + 56));

        formations.sort(Comparator.comparingInt(AbstractWidget::getX));
        for (int i = 0; i < formations.size(); i++)
            place(formations.get(i), x - (formations.size() * 23 - 2) / 2 + i * 23, y + 67, 21, 21);

        List<ICommandCategory> categories = CommandCategoryManager.getCategories();
        int tabX = x + LEFT + 5, tabY = top(y) - 16;
        for (int i = Math.min(tabs.size(), categories.size()) - 1; i >= 0; i--) {
            String name = name(categories.get(i));
            AbstractWidget button = tabs.get(i);
            button.setMessage(Component.literal(name));
            button.setTooltip(null);
            int wide = Minecraft.getInstance().font.width(name) + 16;
            tabX -= wide;
            place(button, tabX, tabY, wide, 16);
            tabX -= TAB_GAP;
        }
    }

    /** Whether the tabs and a big title both fit above the groups. */
    private static boolean roomy(int y) { return y >= 150; }

    private static int top(int y) { return y - (roomy(y) ? 130 : 102); }

    private static String name(ICommandCategory category) { return category.getToolTipName().getString().replaceFirst(" Commands$", ""); }

    /** Draws the panel and the column names, and marks the orders that every picked group is following, as far as the mod tells us. */
    public static void draw(GuiGraphics g, int x, int y) {
        boolean big = roomy(y);
        int top = top(y);
        PanelStyle.panel(g, x - LEFT - 13, top, 2 * LEFT + 26, y + 98 - top);
        PanelStyle.title(g, Minecraft.getInstance().font, "Orders", x - LEFT, top + (big ? 13 : 7), 200, big ? 1 : 0.6F);
        for (Heading h : headings) g.drawString(Minecraft.getInstance().font, h.text, h.x, h.y, PanelStyle.MUTED, false);
        RecruitsLook.picked.addAll(switchedOn);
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
            w.setMessage(name.copy().append(on ? ": On" : ": Off"));
            if (on) switchedOn.add(w);
            place(w, tight ? x + LEFT - 78 : x - LEFT, y + 68, 78, BUTTON_HEIGHT);
        } else if (w.getY() == y - 100) {
            w.setMessage(Component.literal("Edit Groups"));
            place(w, x + LEFT - 76, top(y) + (roomy(y) ? 12 : 5), 76, roomy(y) ? BUTTON_HEIGHT : 14);
        }
    }

    private static void place(AbstractWidget w, int x, int y, int width, int height) {
        w.setX(x);
        w.setY(y);
        w.setWidth(width);
        w.setHeight(height);
    }
}
