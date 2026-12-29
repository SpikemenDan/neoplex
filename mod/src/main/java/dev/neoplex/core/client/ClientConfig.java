package dev.neoplex.core.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Player-side display settings, in config/neoplexcore-client.toml on each player's game. */
public final class ClientConfig {
    public enum Corner { TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT }
    public enum Mode { FULL, COMPACT, HIDDEN }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Corner> CORNER;
    public static final ModConfigSpec.EnumValue<Mode> MODE;
    public static final ModConfigSpec.IntValue OFFSET_X, OFFSET_Y;
    public static final ModConfigSpec.BooleanValue BORDERS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Neoplex status display").push("display");
        CORNER = b.comment("Corner of the screen it sits in").defineEnum("corner", Corner.TOP_RIGHT);
        // A new name, so everyone starts on the compact strip (the old "mode" setting is ignored)
        MODE = b.comment("COMPACT (one line), FULL (season, time, place and bank) or HIDDEN. The period key cycles these in game.").defineEnum("displayMode", Mode.COMPACT);
        OFFSET_X = b.comment("Extra distance from the side, in GUI pixels (move it clear of other mods' displays)").defineInRange("offsetX", 4, 0, 400);
        OFFSET_Y = b.comment("Extra distance from the top or bottom, in GUI pixels").defineInRange("offsetY", 4, 0, 400);
        b.pop();
        b.comment("Land borders").push("borders");
        BORDERS = b.comment("Show the glow along the edges of claimed land (only on your screen; the land rules don't change)").define("showBorders", true);
        b.pop();
        SPEC = b.build();
    }

    private ClientConfig() {}
}
