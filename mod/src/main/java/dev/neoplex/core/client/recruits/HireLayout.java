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
import net.minecraft.world.item.Items;

import java.text.DecimalFormat;

/**
 * Hiring one recruit: the recruit, its price as a trade and the hire button on the left, its stats, group and your
 * inventory on the right. The right part keeps the mod's size and position numbers, because the slots depend on them.
 */
public final class HireLayout {
    /** How far the panel reaches out to the left of the mod's own. */
    public static final int LEFT = 134;
    private static final int RIGHT = 176, HEIGHT = 223, PAD = 10, INNER = LEFT - PAD - 8;
    private static final int TRADE = 154, TRADE_HEIGHT = 30, HIRE = 194, GROUP = 93, STAT = 76;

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

    public static void draw(GuiGraphics g, RecruitHireScreen s, AbstractRecruitEntity recruit, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int x = s.getGuiLeft(), y = s.getGuiTop(), left = x - LEFT + PAD;
        OpenField.panel(g, x - LEFT, y, LEFT + RIGHT, HEIGHT);
        g.fill(x, y + 28, x + 1, y + HEIGHT - 8, RecruitsLook.FIELD_EDGE);

        g.drawString(font, font.plainSubstrByWidth(recruit.getDisplayName().getString(), INNER), left, y + 7, 0xFFFFFFFF, false);
        OpenField.field(g, left, y + 28, INNER, TRADE - 36);
        RecruitsLook.portrait(g, left + 1, y + 29, left + INNER - 1, y + TRADE - 9, 48, mouseX, mouseY, recruit);
        OpenField.field(g, left, y + TRADE, INNER, TRADE_HEIGHT);
        RecruitPrices.trade(g, font, recruit.getCost(), true, RecruitPrices.icon(BuiltInRegistries.ENTITY_TYPE.getKey(recruit.getType())), false,
                coinX(s, recruit), y + TRADE + 7);

        g.drawString(font, "Stats", x + 8, y + 7, 0xFFFFFFFF, false);
        int one = x + 8, two = x + 92;
        OpenField.meter(g, font, Items.REDSTONE, "Health", Mth.ceil(recruit.getHealth()) + "/" + Mth.ceil(recruit.getMaxHealth()),
                recruit.getHealth() / recruit.getMaxHealth(), 0xFFE0453A, one, y + 28, STAT);
        OpenField.meter(g, font, Items.GOLDEN_APPLE, "Morale", Mth.ceil(recruit.getMorale()) + "%", recruit.getMorale() / 100, 0xFFE8B649, two, y + 28, STAT);
        OpenField.stat(g, font, Items.IRON_SWORD, "Attack", Mth.ceil(recruit.getAttackDamage()) + "", one, y + 48, STAT);
        OpenField.stat(g, font, Items.IRON_CHESTPLATE, "Armor", recruit.getArmorValue() + "", one, y + 61, STAT);
        OpenField.stat(g, font, Items.LEATHER_BOOTS, "Speed", new DecimalFormat("0.##").format(recruit.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) / 0.3), one, y + 74, STAT);
        OpenField.stat(g, font, Items.EXPERIENCE_BOTTLE, "Level", recruit.getXpLevel() + "", two, y + 48, STAT);
        OpenField.stat(g, font, Items.SKELETON_SKULL, "Kills", recruit.getKills() + "", two, y + 61, STAT);
        OpenField.stat(g, font, Items.LAPIS_LAZULI, "XP", recruit.getXp() + "", two, y + 74, STAT);

        g.drawString(font, "Group", x + 8, y + GROUP + 6, RecruitsLook.CORAL, false);
        g.renderOutline(x + 68, y + GROUP - 1, 102, 22, RecruitsLook.EDGE);
        g.drawString(font, "Your Inventory", x + 8, y + 128, RecruitsLook.DIM, false);
        for (Slot slot : s.getMenu().slots)
            OpenField.field(g, x + slot.x - 1, y + slot.y - 1, 18, 18);
    }

    public static void tooltip(GuiGraphics g, RecruitHireScreen s, AbstractRecruitEntity recruit, int mouseX, int mouseY) {
        RecruitPrices.tooltip(g, recruit.getCost(), coinX(s, recruit), s.getGuiTop() + TRADE + 7, mouseX, mouseY);
    }

    private static int coinX(RecruitHireScreen s, AbstractRecruitEntity recruit) {
        return s.getGuiLeft() - LEFT + PAD + (INNER - RecruitPrices.width(Minecraft.getInstance().font, recruit.getCost(), true)) / 2;
    }
}
