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
    public static final int LEFT = 146;
    private static final int RIGHT = 184, HEIGHT = 225, PAD = 16, INNER = LEFT - PAD - 14;
    private static final int TRADE = 160, HIRE = 194, GROUP = 88, STAT = 72, ICONS = 13 + 16 + 2 * 8;

    private HireLayout() {}

    /** How far the panel reaches above the mod's own. */
    private static int rise(RecruitHireScreen s) { return PanelStyle.roomy(s.height) ? 16 : 2; }

    public static Rect2i panel(RecruitHireScreen s) {
        return new Rect2i(s.getGuiLeft() - LEFT, s.getGuiTop() - rise(s), LEFT + RIGHT, HEIGHT + rise(s));
    }

    /** Runs after the mod has made its buttons and the screen has been moved to make room on the left. */
    public static void apply(RecruitHireScreen s, AbstractWidget hire, AbstractWidget group) {
        hire.setMessage(Component.literal("Hire"));
        hire.setX(s.getGuiLeft() - LEFT + PAD);
        hire.setY(s.getGuiTop() + HIRE);
        hire.setWidth(INNER);
        group.setX(s.getGuiLeft() + 68);
        group.setY(s.getGuiTop() + GROUP);
        group.setWidth(100);
    }

    public static void draw(GuiGraphics g, RecruitHireScreen s, AbstractRecruitEntity recruit, AbstractWidget hire, int mouseX, int mouseY) {
        RecruitsLook.main = hire;
        Font font = Minecraft.getInstance().font;
        int x = s.getGuiLeft(), y = s.getGuiTop(), left = x - LEFT + PAD;
        Rect2i panel = panel(s);
        boolean big = PanelStyle.roomy(s.height);
        PanelStyle.panel(g, panel.getX(), panel.getY(), panel.getWidth(), panel.getHeight());
        PanelStyle.ribbon(g, font, recruit.getDisplayName().getString(), panel.getX() + panel.getWidth() / 2, panel.getY() - (big ? 9 : 5), 240, big);
        PanelStyle.down(g, x - 4, y + 22, HEIGHT - 38);

        RecruitsLook.portrait(g, left, y + 22, left + INNER, y + TRADE - 8, 50, mouseX, mouseY, recruit);
        int coin = coinX(s, recruit), arrow = coin + RecruitPrices.width(font, recruit.getCost()) + 8;
        RecruitPrices.price(g, font, recruit.getCost(), coin, y + TRADE, false);
        PanelStyle.arrow(g, arrow, y + TRADE + 4, true);
        g.renderFakeItem(RecruitPrices.icon(BuiltInRegistries.ENTITY_TYPE.getKey(recruit.getType())), arrow + 13 + 8, y + TRADE + 1);

        int one = x + 8, two = x + 96;
        PanelStyle.stat(g, font, "Health", Mth.ceil(recruit.getHealth()) + "/" + Mth.ceil(recruit.getMaxHealth()), one, y + 24, STAT);
        PanelStyle.stat(g, font, "Attack", Mth.ceil(recruit.getAttackDamage()) + "", one, y + 38, STAT);
        PanelStyle.stat(g, font, "Armor", recruit.getArmorValue() + "", one, y + 52, STAT);
        PanelStyle.stat(g, font, "Speed", new DecimalFormat("0.##").format(recruit.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) / 0.3), one, y + 66, STAT);
        PanelStyle.stat(g, font, "Morale", Mth.ceil(recruit.getMorale()) + "%", two, y + 24, STAT);
        PanelStyle.stat(g, font, "Level", recruit.getXpLevel() + "", two, y + 38, STAT);
        PanelStyle.stat(g, font, "Kills", recruit.getKills() + "", two, y + 52, STAT);
        PanelStyle.stat(g, font, "XP", recruit.getXp() + "", two, y + 66, STAT);

        g.drawString(font, "Group", x + 8, y + GROUP + 6, PanelStyle.MUTED, false);
        g.renderOutline(x + 67, y + GROUP - 1, 102, 22, PanelStyle.LINE);
        PanelStyle.across(g, x + 8, y + 122, 160);
        for (Slot slot : s.getMenu().slots)
            PanelStyle.slot(g, x + slot.x, y + slot.y);
    }

    public static void tooltip(GuiGraphics g, RecruitHireScreen s, AbstractRecruitEntity recruit, int mouseX, int mouseY) {
        RecruitPrices.tooltip(g, recruit.getCost(), coinX(s, recruit), s.getGuiTop() + TRADE + 1, mouseX, mouseY);
    }

    private static int coinX(RecruitHireScreen s, AbstractRecruitEntity recruit) {
        return s.getGuiLeft() - LEFT + PAD + (INNER - RecruitPrices.width(Minecraft.getInstance().font, recruit.getCost()) - ICONS) / 2;
    }
}
