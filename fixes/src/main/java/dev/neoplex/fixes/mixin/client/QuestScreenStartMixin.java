package dev.neoplex.fixes.mixin.client;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.FTBQuestsClientConfig;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestPanel;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObject;
import it.unimi.dsi.fastutil.doubles.DoubleDoublePair;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every page starts centered, at a zoom that fits its width in the window. The book itself places the page before it
 * knows the window's size, never adapts its zoom, and keeps the old place when the window changes.
 * Pages without a focus picture and editing mode are left alone.
 */
@Mixin(value = QuestScreen.class, remap = false)
public abstract class QuestScreenStartMixin {
    /** The focus picture sits this far below the top of the page (see build_quests.py). */
    @Unique
    private static final double FOCUS_BELOW_TOP = 3.5;
    /** Room for the box around the outermost quests, and for the ribbon above the first box. */
    @Unique
    private static final double EDGE = 2;
    @Unique
    private static final int MIN_ZOOM = 4;
    @Unique
    private static final int MAX_ZOOM = 20;

    @Shadow
    Chapter selectedChapter;
    @Shadow
    int zoom;
    @Shadow
    @Final
    public QuestPanel questPanel;
    @Shadow
    @Final
    private Long2ObjectMap<DoubleDoublePair> lastScrollPos;

    /** The window may have another size the next time, so the top of the page can't be remembered as a place. */
    @Unique
    private static boolean neoplex$closedAtTop;

    @Unique
    private int neoplex$width;
    @Unique
    private int neoplex$height;
    @Unique
    private int neoplex$covered;
    /** Where the middle of the window is on the page, or NaN for the top of the page. */
    @Unique
    private double neoplex$y = Double.NaN;
    /** Where the page was put, to notice when the player moves it. */
    @Unique
    private double neoplex$start;

    @Shadow
    public abstract int getChapterPanelRight();

    @Shadow
    public abstract double getQuestButtonSize();

    @Shadow
    public abstract double getQuestButtonSpacing();

    @Inject(method = "selectChapter", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/client/gui/quests/QuestPanel$BezierController;deactivate(Z)V"))
    private void neoplex$startPage(Chapter chapter, CallbackInfo ci) {
        DoubleDoublePair last = chapter == null ? null : lastScrollPos.get(chapter.id);
        neoplex$fit(last == null ? Double.NaN : last.secondDouble());
    }

    /** A page left at its top starts there again, whatever the window or the page list looks like by then. */
    @Inject(method = "storeScrollPos", at = @At("RETURN"))
    private void neoplex$forgetTop(CallbackInfo ci) {
        if (selectedChapter != null && Double.isNaN(neoplex$y)) {
            lastScrollPos.remove(selectedChapter.id);
        }
    }

    @Inject(method = "restorePersistedScreenData", at = @At("RETURN"))
    private void neoplex$startAgain(CallbackInfo ci) {
        neoplex$fit(neoplex$closedAtTop ? Double.NaN : ((QuestPanelAccess) questPanel).neoplex$centerY());
    }

    @Inject(method = "onClosed", at = @At("HEAD"))
    private void neoplex$rememberTop(CallbackInfo ci) {
        neoplex$closedAtTop = Double.isNaN(neoplex$y);
    }

    @Inject(method = "open", at = @At("RETURN"))
    private void neoplex$startAtQuest(QuestObject object, boolean focus, CallbackInfo ci) {
        if (focus && object instanceof Quest quest) {
            neoplex$fit(quest.getY());
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void neoplex$followWindow(CallbackInfo ci) {
        QuestScreen screen = (QuestScreen) (Object) this;
        if (screen.width != neoplex$width || screen.height != neoplex$height || neoplex$covered() != neoplex$covered) {
            neoplex$width = screen.width;
            neoplex$height = screen.height;
            neoplex$covered = neoplex$covered();
            neoplex$fit(neoplex$y);
        } else if (selectedChapter != null && (!Double.isNaN(neoplex$y) || Math.abs(neoplex$middle() - neoplex$start) > 0.3)) {
            neoplex$y = neoplex$middle();
        }
    }

    /** The recenter key (space) brings back the same start instead of the middle of the page. */
    @Redirect(method = "keyPressed", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/client/gui/quests/QuestPanel;resetScroll()V"))
    private void neoplex$recenter(QuestPanel panel) {
        if (!neoplex$fit(Double.NaN)) {
            panel.resetScroll();
        }
    }

    /** The place in the middle of the window. The book's own value is only right after the next frame is drawn. */
    @Unique
    private double neoplex$middle() {
        return (questPanel.getScrollY() + questPanel.height / 2.0) / (getQuestButtonSize() + getQuestButtonSpacing())
                + ((QuestPanelAccess) questPanel).neoplex$minY();
    }

    @Unique
    private boolean neoplex$fit(double y) {
        neoplex$y = y;
        if (selectedChapter == null || selectedChapter.getAutofocus().isEmpty() || ClientQuestFile.INSTANCE.canEdit()
                || questPanel.width <= 0) {
            return false;
        }
        double middle = selectedChapter.getAutofocus().get().getX();
        double half = 1;
        for (Quest quest : selectedChapter.getQuests()) {
            half = Math.max(half, Math.abs(quest.getX() - middle) + quest.getWidth() / 2);
        }
        double unit = (getQuestButtonSize() + getQuestButtonSpacing()) / zoom;
        zoom = Mth.clamp((int) ((questPanel.width - neoplex$covered()) / (2 * (half + EDGE)) / unit), MIN_ZOOM, MAX_ZOOM);
        questPanel.alignWidgets();

        double top = neoplex$top();
        questPanel.scrollTo(middle - neoplex$covered() / 2.0 / (getQuestButtonSize() + getQuestButtonSpacing()), Double.isNaN(y) ? top : Mth.clamp(y, top, Math.max(top, neoplex$bottom() - neoplex$view() / 2)));
        neoplex$start = neoplex$middle();
        return true;
    }

    /** The part of the page behind the page list when a player pinned it open. */
    @Unique
    private int neoplex$covered() {
        return FTBQuestsClientConfig.CHAPTER_PANEL_PINNED.get() ? Math.max(0, getChapterPanelRight() - 20) : 0;
    }

    /** How many quest spaces fit in the window's height. */
    @Unique
    private double neoplex$view() {
        return questPanel.height / (getQuestButtonSize() + getQuestButtonSpacing());
    }

    @Unique
    private double neoplex$bottom() {
        return selectedChapter.getQuests().stream().mapToDouble(q -> q.getY() + q.getHeight() / 2).max().orElse(0) + EDGE;
    }

    /** The first title sits near the top of the window, or a short page in the middle of it. */
    @Unique
    private double neoplex$top() {
        double top = selectedChapter.getAutofocus().get().getY() - FOCUS_BELOW_TOP - EDGE / 2;
        return top + neoplex$view() / 2 - Math.max(0, (neoplex$view() - (neoplex$bottom() - top)) / 2);
    }
}
