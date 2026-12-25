package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.gui.RecruitHireScreen;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.Slot;

import java.text.DecimalFormat;

/**
 * Hiring one recruit: the recruit, its price as a trade and the hire button on the left, its stats, group and your
 * inventory on the right. The right part keeps the mod's size and position numbers, because the slots depend on them.
 */
public final class HireLayout {
    /** How far the panel reaches out to the left of the mod's own. */
    public static final int LEFT = 134;
    private static final int RIGHT = 176, HEIGHT = 223, PAD = 10, INNER = LEFT - PAD - 8;
    private static final int TRADE = 154, HIRE = 194, GROUP = 93, STAT = 72;

    private HireLayout() {}

    public static Rect2i panel(RecruitHireScreen s) {
        return new Rect2i(s.getGuiLeft() - LEFT, s.getGuiTop(), LEFT + RIGHT, HEIGHT);
    }

    /** Runs after the mod has made its buttons and the screen has been moved to make room on the left. */
    public static void apply(RecruitHireScreen s, AbstractWidget hire, AbstractWidget group) {
        hire.setMessage(Component.literal("Hire"));
        hire.setX(s.getGuiLeft() - LEFT + PAD);
        hire.setY(s.getGuiTop() + HIRE);
        hire.setWidth(INNER);
        group.setX(s.getGuiLeft() + 69);
        group.setY(s.getGuiTop() + GROUP);
        group.setWidth(100);
    }

    public static void draw(GuiGraphics g, RecruitHireScreen s, AbstractRecruitEntity recruit, AbstractWidget hire, int mouseX, int mouseY) {
        RecruitsLook.main = hire;
        Font font = Minecraft.getInstance().font;
        int x = s.getGuiLeft(), y = s.getGuiTop(), left = x - LEFT + PAD;
        PanelStyle.panel(g, x - LEFT, y, LEFT + RIGHT, HEIGHT);

        PanelStyle.title(g, font, recruit.getDisplayName().getString(), left + 2, y + 6, INNER);
        RecruitsLook.portrait(g, left + 1, y + 29, left + INNER - 1, y + TRADE - 9, 48, mouseX, mouseY, recruit);
        RecruitPrices.trade(g, font, recruit.getCost(), true, RecruitPrices.icon(BuiltInRegistries.ENTITY_TYPE.getKey(recruit.getType())), false,
                coinX(s, recruit), y + TRADE + 7);

        int one = x + 8, two = x + 96;
        PanelStyle.stat(g, font, "Health", Mth.ceil(recruit.getHealth()) + "/" + Mth.ceil(recruit.getMaxHealth()), one, y + 20, STAT);
        PanelStyle.stat(g, font, "Attack", Mth.ceil(recruit.getAttackDamage()) + "", one, y + 36, STAT);
        PanelStyle.stat(g, font, "Armor", recruit.getArmorValue() + "", one, y + 52, STAT);
        PanelStyle.stat(g, font, "Speed", new DecimalFormat("0.##").format(recruit.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) / 0.3), one, y + 68, STAT);
        PanelStyle.stat(g, font, "Morale", Mth.ceil(recruit.getMorale()) + "%", two, y + 20, STAT);
        PanelStyle.stat(g, font, "Level", recruit.getXpLevel() + "", two, y + 36, STAT);
        PanelStyle.stat(g, font, "Kills", recruit.getKills() + "", two, y + 52, STAT);
        PanelStyle.stat(g, font, "XP", recruit.getXp() + "", two, y + 68, STAT);

        g.drawString(font, "Group", x + 8, y + GROUP + 6, RecruitsLook.DIM, false);
        g.drawString(font, "Your Inventory", x + 8, y + 128, RecruitsLook.DIM, false);
        for (Slot slot : s.getMenu().slots)
            PanelStyle.slot(g, x + slot.x, y + slot.y);
    }

    public static void tooltip(GuiGraphics g, RecruitHireScreen s, AbstractRecruitEntity recruit, int mouseX, int mouseY) {
        RecruitPrices.tooltip(g, recruit.getCost(), coinX(s, recruit), s.getGuiTop() + TRADE + 7, mouseX, mouseY);
    }

    private static int coinX(RecruitHireScreen s, AbstractRecruitEntity recruit) {
        return s.getGuiLeft() - LEFT + PAD + (INNER - RecruitPrices.width(Minecraft.getInstance().font, recruit.getCost(), true)) / 2;
    }
}
