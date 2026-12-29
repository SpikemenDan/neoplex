package dev.neoplex.fixes.client;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

/** A sheet of paper over the quest book: a search box, and what to do next while the box is empty. */
public final class QuestFinderScreen extends Screen {
    private static final int ROW = 24;
    private static final int HEADING = 16;
    private static final int INK = 0xFF3A2B2E;
    private static final int FAINT = 0xFF85766A;

    private final Screen book;
    private final QuestFinder finder = new QuestFinder();
    private final List<QuestFinder.Row> next = finder.whatsNext();
    private List<QuestFinder.Row> rows = next;
    private EditBox box;
    private String text = "";
    private int x, y, w, h, top, bottom;
    private double scroll;
    private int picked = -1;
    private boolean dragging;

    public QuestFinderScreen(Screen book, boolean typing) {
        super(Component.literal(typing ? "Find a Quest" : "What's Next"));
        this.book = book;
    }

    public static void open(boolean typing) {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (ClientQuestFile.exists()) {
            minecraft.setScreen(new QuestFinderScreen(minecraft.screen, typing));
        }
    }

    @Override
    protected void init() {
        w = Math.min(320, width - 24);
        h = Math.min(300, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        top = y + 48;
        bottom = y + h - 9;
        box = new EditBox(font, x + 28, y + 29, w - 46, 10, title);
        box.setBordered(false);
        box.setMaxLength(60);
        box.setValue(text);
        box.setResponder(this::typed);
        addRenderableWidget(box);
        setInitialFocus(box);
        scrollTo(scroll);
    }

    private void typed(String now) {
        if (!now.equals(text)) {
            text = now;
            rows = text.isBlank() ? next : finder.search(text);
            scroll = 0;
            picked = text.isBlank() || rows.isEmpty() ? -1 : 0;
        }
    }

    // --- drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (book != null) {
            book.render(g, -1000, -1000, partial);
            g.flush();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 900);
        g.fill(0, 0, width, height, 0x99101522);
        g.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x66100A10);
        paper(g, x, y, w, h);
        g.pose().popPose();
    }

    private static void paper(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFFB03C14);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFFB03C14);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFF27F56);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0xFFFFB59C);
        g.fill(x + 4, y + 4, x + w - 4, y + h - 4, 0xFFB03C14);
        g.fill(x + 5, y + 5, x + w - 5, y + h - 5, 0xFFFFF8EA);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g, mouseX, mouseY, partial);
        g.pose().pushPose();
        g.pose().translate(0, 0, 1000);
        String name = text.isBlank() ? "What's Next" : "Find a Quest";
        g.drawString(font, Component.literal(name).withStyle(s -> s.withBold(true)), x + 12, y + 12, 0xFFB03C14, false);
        if (!text.isBlank()) {
            String found = rows.size() >= QuestFinder.MAX_FOUND ? "First " + rows.size() : rows.size() + " found";
            g.drawString(font, found, x + w - 12 - font.width(found), y + 12, FAINT, false);
        }
        g.fill(x + 11, y + 25, x + w - 11, y + 42, 0xFF1C2233);
        g.fill(x + 12, y + 41, x + w - 12, y + 42, 0xFFF27F56);
        lens(g, x + 16, y + 29);
        box.render(g, mouseX, mouseY, partial);
        if (text.isEmpty()) {
            g.drawString(font, "Type a quest or item to find it", box.getX() + 8, box.getY(), 0xFF8E98AE, false);
        }

        g.enableScissor(x + 5, top, x + w - 5, bottom);
        int at = top - (int) scroll;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int tall = tall(row);
            if (at + tall > top && at < bottom) {
                draw(g, row, at, i == picked);
            }
            at += tall;
        }
        g.disableScissor();
        if (rows.isEmpty()) {
            String none = text.isBlank() ? "You've finished everything here!" : "No quest matches that.";
            g.drawString(font, none, x + (w - font.width(none)) / 2, top + 30, FAINT, false);
        }
        if (most() > 0) {
            int tall = bottom - top;
            int bar = Math.max(16, tall * tall / (tall + most()));
            int from = top + (int) ((tall - bar) * scroll / most());
            g.fill(x + w - 10, top, x + w - 7, bottom, 0xFFEADCC4);
            g.fill(x + w - 10, from, x + w - 7, from + bar, 0xFFF27F56);
        }
        g.pose().popPose();
    }

    private void draw(GuiGraphics g, QuestFinder.Row row, int at, boolean lit) {
        int left = x + 12;
        int right = x + w - 14;
        if (row.quest() == null) {
            g.drawString(font, row.title(), left, at + 5, 0xFFB03C14, false);
            g.fill(left + font.width(row.title()) + 5, at + 9, right, at + 10, 0xFFEBC9B4);
            return;
        }
        if (lit) {
            g.fill(left - 4, at, right + 1, at + ROW - 1, 0xFFFFE3CF);
        }
        g.pose().pushPose();
        g.fill(left - 1, at + 1, left + 21, at + ROW - 2, 0xFF1C2233); // icons are drawn for the book's dark circles
        row.quest().getIcon().draw(g, left + 2, at + 3, 16, 16);
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        int textLeft = left + 26;
        int end = right - 3;
        if (!row.status().isEmpty()) {
            end -= font.width(row.status());
            g.drawString(font, row.status(), end, at + 3, row.color(), false);
            end -= 6;
        }
        g.drawString(font, fit(font, row.title(), end - textLeft), textLeft, at + 3, INK, false);
        String page = fit(font, row.page(), 150);
        int pageLeft = right - 3 - font.width(page);
        g.drawString(font, page, pageLeft, at + 13, FAINT, false);
        g.drawString(font, fit(font, row.line(), pageLeft - 6 - textLeft), textLeft, at + 13, FAINT, false);
        g.pose().popPose();
    }

    private static String fit(Font font, String text, int room) {
        return font.width(text) <= room ? text : font.plainSubstrByWidth(text, Math.max(0, room - font.width("..."))).stripTrailing() + "...";
    }

    private static void lens(GuiGraphics g, int x, int y) {
        int c = 0xFFFFE08A;
        g.fill(x + 1, y, x + 5, y + 1, c);
        g.fill(x + 1, y + 5, x + 5, y + 6, c);
        g.fill(x, y + 1, x + 1, y + 5, c);
        g.fill(x + 5, y + 1, x + 6, y + 5, c);
        for (int i = 0; i < 3; i++) {
            g.fill(x + 5 + i, y + 5 + i, x + 7 + i, y + 7 + i, c);
        }
    }

    // --- the list

    private static int tall(QuestFinder.Row row) {
        return row.quest() == null ? HEADING : ROW;
    }

    private int most() {
        return Math.max(0, rows.stream().mapToInt(QuestFinderScreen::tall).sum() - (bottom - top));
    }

    private void scrollTo(double to) {
        scroll = Mth.clamp(to, 0, most());
    }

    private boolean inList(double mouseX, double mouseY) {
        return mouseX >= x + 8 && mouseX < x + w - 12 && mouseY >= top && mouseY < bottom;
    }

    private QuestFinder.Row at(double mouseX, double mouseY) {
        if (inList(mouseX, mouseY)) {
            int at = top - (int) scroll;
            for (var row : rows) {
                if (mouseY >= at && mouseY < at + tall(row)) {
                    return row.quest() == null ? null : row;
                }
                at += tall(row);
            }
        }
        return null;
    }

    private void go(QuestFinder.Row row) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        minecraft.setScreen(book);
        ClientQuestFile.openGui(row.quest(), true);
    }

    /** The mouse and the arrow keys share one highlight. */
    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        picked = rows.indexOf(at(mouseX, mouseY));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        var row = at(mouseX, mouseY);
        if (row != null && button == 0) {
            go(row);
            return true;
        }
        if (row != null && button == 1 && ModList.get().isLoaded("jei")) { // the same as in the book
            QuestRecipes.show(row.quest().getTasks().stream()
                    .filter(ItemTask.class::isInstance).map(t -> ((ItemTask) t).getItemStack()).toList());
            return true;
        }
        if (button == 0 && most() > 0 && mouseX >= x + w - 12 && mouseX < x + w - 5 && mouseY >= top && mouseY < bottom) {
            dragging = true;
            return true;
        }
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            onClose();
            return true;
        }
        super.mouseClicked(mouseX, mouseY, button);
        setFocused(box); // typing always goes to the box
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging) {
            scrollTo((mouseY - top) / (bottom - top) * (most() + bottom - top) - (bottom - top) / 2.0);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        scrollTo(scroll - dy * ROW);
        mouseMoved(mouseX, mouseY);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP) {
            int step = key == GLFW.GLFW_KEY_DOWN ? 1 : -1;
            int to = picked + step;
            while (to >= 0 && to < rows.size() && rows.get(to).quest() == null) {
                to += step;
            }
            if (to >= 0 && to < rows.size()) {
                picked = to;
                int above = rows.stream().limit(to).mapToInt(QuestFinderScreen::tall).sum();
                scrollTo(Mth.clamp(scroll, above + ROW - (bottom - top), above));
            }
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && picked >= 0 && picked < rows.size()) {
            go(rows.get(picked));
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(book);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
