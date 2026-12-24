package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.gui.CommandScreen;
import com.talhanation.recruits.client.gui.commandscreen.ICommandCategory;
import com.talhanation.recruits.client.gui.group.RecruitsCategoryButton;
import com.talhanation.recruits.client.gui.group.RecruitsCommandButton;
import com.talhanation.recruits.client.gui.group.RecruitsFormationButton;
import com.talhanation.recruits.client.gui.group.RecruitsGroupButton;
import com.talhanation.recruits.client.events.CommandCategoryManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lines the command screen's buttons up: groups on top, then tabs, then three even columns of orders. */
public final class CommandLayout {
    private static final int COLUMN = 124, COLUMN_STEP = 132, ROW_STEP = 22, BUTTON_HEIGHT = 18, LEFT = 194;

    private CommandLayout() {}

    public static void apply(CommandScreen screen) {
        int x = screen.width / 2, y = screen.height / 2;
        List<List<AbstractWidget>> columns = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        List<AbstractWidget> formations = new ArrayList<>(), tabs = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget w)) continue;
            int middle = w.getX() + w.getWidth() / 2;
            if (w instanceof RecruitsCategoryButton) tabs.add(w);
            else if (w instanceof RecruitsFormationButton) formations.add(w);
            else if (w instanceof RecruitsCommandButton) columns.get(Integer.signum(middle - x) + 1).add(w);
            else if (w instanceof RecruitsGroupButton) w.setX(w.getX() + 200 - LEFT);
            else other(w, x, y, middle);
        }

        for (int c = 0; c < 3; c++) {
            List<AbstractWidget> column = columns.get(c);
            column.sort(Comparator.comparingInt(AbstractWidget::getY));
            for (int r = 0; r < column.size(); r++)
                place(column.get(r), x - LEFT + c * COLUMN_STEP, y - 32 + r * ROW_STEP, COLUMN, BUTTON_HEIGHT);
        }

        formations.sort(Comparator.comparingInt(AbstractWidget::getX));
        for (int i = 0; i < formations.size(); i++)
            place(formations.get(i), x - (formations.size() * 23 - 2) / 2 + i * 23, y + 62, 21, 21);

        List<ICommandCategory> categories = CommandCategoryManager.getCategories();
        int tabX = x - LEFT;
        for (int i = 0; i < tabs.size() && i < categories.size(); i++) {
            String name = categories.get(i).getToolTipName().getString().replaceFirst(" Commands$", "");
            AbstractWidget tab = tabs.get(i);
            tab.setMessage(Component.literal(name));
            tab.setTooltip(null);
            place(tab, tabX, y - 58, 20 + Minecraft.getInstance().font.width(name), 18);
            tabX += tab.getWidth() + 14;
        }
    }

    /** The group editor button beside the groups, and the two switches beside the formations. */
    private static void other(AbstractWidget w, int x, int y, int middle) {
        if (w.getY() == y + 70) {
            boolean tight = middle > x;
            boolean on = tight ? CommandScreen.tightFormation : CommandScreen.holdFormation;
            Component name = Component.translatable(tight ? "gui.recruits.command.text.tight" : "gui.recruits.command.text.hold_formation");
            w.setMessage(name.copy().append(on ? ": On" : ": Off").withStyle(s -> on ? s.withColor(RecruitsLook.CORAL & 0xFFFFFF) : s));
            place(w, tight ? x + LEFT - 78 : x - LEFT, y + 63, 78, BUTTON_HEIGHT);
        } else if (w.getY() == y - 100) {
            w.setMessage(Component.literal("Edit"));
            place(w, w.getX() + 200 - LEFT, y - 109, 40, BUTTON_HEIGHT);
        }
    }

    private static void place(AbstractWidget w, int x, int y, int width, int height) {
        w.setX(x);
        w.setY(y);
        w.setWidth(width);
        w.setHeight(height);
    }
}
