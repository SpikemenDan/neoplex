package dev.neoplex.core.client;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.MenuPayload;
import dev.neoplex.core.opac.Opac;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** TEMPORARY: opens every menu page in a real game and saves pictures. Removed before this branch is finished. */
@EventBusSubscriber(modid = "neoplexcore", value = Dist.CLIENT)
public final class PreviewRun {
    static final boolean ACTIVE = Boolean.getBoolean("neoplex.preview");
    record Step(int ticks, Runnable act) {}
    private static final List<Step> STEPS = new ArrayList<>();
    private static int at, left = 40, stage;
    static final Minecraft mc = Minecraft.getInstance();

    static void log(String s) { System.out.println("[PREVIEW] " + s); }
    static void step(int wait, Runnable r) { STEPS.add(new Step(wait, r)); }
    static ServerPlayer sp() { return mc.getSingleplayerServer().getPlayerList().getPlayers().get(0); }
    static void server(java.util.function.Consumer<ServerPlayer> r) {
        var s = mc.getSingleplayerServer();
        s.executeBlocking(() -> { try { r.accept(sp()); } catch (Throwable t) { log("ERROR " + t); t.printStackTrace(); } });
    }
    static void cmd(String c) { server(p -> p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c)); }

    static Object call(Object on, Class<?> k, String name, Object... args) {
        try {
            for (var m : k.getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == args.length) { m.setAccessible(true); return m.invoke(on, args); }
            throw new NoSuchMethodException(name);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static void open(int tab, String page) {
        NeoplexScreen.lastTab = tab;
        LandMap.clearPicked();
        NeoplexScreen.open();
        if (!page.isEmpty()) call(mc.screen, NeoplexScreen.class, "run", MenuPayload.PAGE + page);
    }

    static void shot(String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
        MenuPayload m = ClientStatus.menu;
        if (m != null) for (var r : m.tabs().get(m.open()).rows())
            if (r.kind() != MenuPayload.MAP) log(name + " | " + r.kind() + " | " + r.label() + " | " + r.value() + " | " + r.command());
    }

    static void page(String name, int tab, String page) { page(name, tab, page, 0); }
    static void page(String name, int tab, String page, double scroll) {
        step(14, () -> open(tab, page));
        if (scroll > 0) step(4, () -> { try { var f = NeoplexScreen.class.getDeclaredField("scroll"); f.setAccessible(true); f.setDouble(mc.screen, scroll); } catch (Exception e) { log("ERROR " + e); } });
        step(2, () -> shot(name));
    }

    static BlockPos gov;
    static int cx, cz;
    static String building = "";

    static void script() {
        if (Boolean.getBoolean("neoplex.previewTop")) try { var f = NeoplexScreen.class.getDeclaredField("previewTop"); f.setAccessible(true); f.setBoolean(null, true); } catch (Exception e) { log("ERROR " + e); }
        step(60, () -> cmd("neoplex on"));
        step(20, () -> server(p -> {
            cx = p.chunkPosition().x; cz = p.chunkPosition().z;
            var claims = Opac.api(p.getServer()).getServerClaimsManager();
            var dim = p.serverLevel().dimension().location();
            for (int[] c : new int[][] {{0, 0}, {1, 0}, {0, 1}, {-1, 0}}) claims.claim(dim, p.getUUID(), 0, cx + c[0], cz + c[1], false);
            for (int x = 4; x < 7; x++) for (int z = -1; z < 1; z++) claims.claim(dim, xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID, 0, cx + x, cz + z, false);
            PPData d = PPData.get(p.getServer());
            for (String n : new String[] {"Maya", "Leo", "Priya"}) {
                UUID u = UUID.nameUUIDFromBytes(n.getBytes());
                d.player(u).lastName = n;
                if (!n.equals("Priya")) d.employees.put(u, "president");
            }
        }));
        for (String c : new String[] {"ppadmin setstatus @s settler", "ppadmin pay @s 7171", "ppadmin role set president Tester", "clear @s", "gamemode creative @s",
                "give @s minecraft:iron_ingot 32", "give @s minecraft:wheat 20", "give @s minecraft:diamond_sword", "give @s minecraft:torch 48", "give @s minecraft:chest 3",
                "give @s minecraft:shulker_box", "give @s minecraft:elytra", "give @s minecraft:gold_nugget 8", "give @s minecraft:white_wool 12"})
            step(3, () -> cmd(c));
        step(10, () -> server(p -> {
            for (String n : new String[] {"Maya", "Leo"}) dev.neoplex.core.land.Outskirts.allow(p, UUID.nameUUIDFromBytes(n.getBytes()), n, false, true);
        }));
        // a government market with marked chests
        step(40, () -> cmd("tp @s " + ((cx + 5) * 16 + 8) + " 120 " + (cz * 16 + 8)));
        step(20, () -> { cmd("gov building new market"); });
        step(20, () -> server(p -> {
            building = dev.neoplex.core.building.Buildings.ids(p.getServer()).stream().findFirst().orElse("");
            log("building " + building);
            BlockPos b = p.blockPosition().offset(0, -3, 0);
            for (int i = 0; i < 6; i += 2) p.serverLevel().setBlockAndUpdate(b.offset(i - 3, 0, 0), Blocks.BARREL.defaultBlockState());
            var jobs = dev.neoplex.core.building.StorageMarker.jobs("market");
            for (int i = 0; i < Math.min(3, jobs.size()); i++)
                log("mark " + call(null, dev.neoplex.core.building.StorageMarker.class, "mark", p, building, jobs.get(i), b.offset(i * 2 - 3, 0, 0), b.offset(i * 2 - 3, 0, 0)));
        }));
        step(40, () -> cmd("tp @s " + (cx * 16 + 8) + " 120 " + (cz * 16 + 8)));

        for (String size : new String[] {"", "small-"}) {
            step(20, () -> { mc.setScreen(null); mc.options.guiScale().set(size.isEmpty() ? 2 : 3); mc.resizeDisplay(); });
            page(size + "01-status", 0, "");
            page(size + "02-land", 1, "");
            step(14, () -> open(1, "c=" + cx + "," + cz + ";s=" + (cx + 1) + "," + (cz + 1) + "," + (cx + 1) + "," + (cz + 2)));
            step(2, () -> shot(size + "03-land-buy"));
            step(14, () -> open(1, "c=" + cx + "," + cz + ";s=" + cx + "," + (cz + 1)));
            step(2, () -> shot(size + "04-land-give-up"));
            step(14, () -> open(1, "c=" + cx + "," + cz + ";s=" + (cx + 4) + "," + cz));
            step(2, () -> shot(size + "04b-land-government"));
            page(size + "05-outskirts", 1, "outskirts");
            step(14, () -> open(2, ""));
            step(6, () -> { // two placed bounties, so sorting shows
                MenuPayload m = ClientStatus.menu;
                List<MenuPayload.Row> rows = new ArrayList<>(m.tabs().get(2).rows());
                rows.removeIf(r -> r.label().equals("None right now."));
                rows.add(rows.size() - 1, MenuPayload.Row.row("minecraft:skeleton_skull", "Leo", "128 Plex", 0xFF8559));
                rows.add(rows.size() - 1, MenuPayload.Row.row("minecraft:skeleton_skull", "Maya", "64 Plex", 0xFF8559));
                List<MenuPayload.Tab> tabs = new ArrayList<>(m.tabs());
                tabs.set(2, new MenuPayload.Tab("Bounties", rows));
                ClientStatus.menu = new MenuPayload(2, "", tabs);
                ClientStatus.menuVersion++;
            });
            step(2, () -> shot(size + "06-bounties"));
            page(size + "07-prices", 3, "gov");
            page(size + "08-prices-farm", 3, "farm");
            page(size + "09-prices-item", 3, "i:gov:minecraft:iron_ingot");
            page(size + "10-prices-worth", 3, "i:gov:minecraft:diamond_sword");
            page(size + "11-prices-worth-box", 3, "i:gov:minecraft:shulker_box");
            page(size + "12-prices-search", 3, "s:gov:sword");
            page(size + "13-government", 4, "");
            step(14, () -> open(4, "b:" + building));
            step(2, () -> shot(size + "14-building"));
            step(4, () -> { try { var f = NeoplexScreen.class.getDeclaredField("scroll"); f.setAccessible(true); f.setDouble(mc.screen, 9999); } catch (Exception e) { log("ERROR " + e); } });
            step(2, () -> shot(size + "15-building-end"));
            step(14, () -> open(4, "b:" + building + "/manager"));
            step(2, () -> shot(size + "16-manager"));
            page(size + "17-new-building", 4, "new");
            page(size + "18-admin", 5, "");
            page(size + "19-admin-setting", 5, "set:deathCarriedPercent");
            page(size + "20-admin-switch", 5, "set:questMoney");
        }

        // the death cost against what Prices says
        for (String[] t : new String[][] {{"minecraft:diamond_sword", "1"}, {"minecraft:elytra", "1"}, {"minecraft:torch", "64"}, {"minecraft:beacon", "3"}, {"minecraft:shulker_box", "1"}}) {
            step(10, () -> { mc.setScreen(null); cmd("gamemode survival @s"); cmd("clear @s"); cmd("give @s " + t[0] + " " + t[1]); });
            step(12, () -> open(3, "i:gov:" + t[0]));
            step(30, () -> { log("DEATH worth " + t[0] + " x" + t[1] + " = " + ClientStatus.menu.tabs().get(3).rows().stream().filter(r -> r.label().equals("Its Value")).map(MenuPayload.Row::value).findFirst().orElse("?")); mc.setScreen(null); cmd("kill @s"); });
            step(20, () -> { if (mc.player != null) mc.player.respawn(); mc.setScreen(null); });
        }
        step(40, () -> log("DONE"));
    }

    @SubscribeEvent
    public static void chat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System e) { if (ACTIVE) log("CHAT " + e.getMessage().getString()); }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ACTIVE || mc.getOverlay() != null) return;
        try {
            if (stage == 0) {
                if (mc.screen == null || --left > 0) return;
                stage = 1;
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(8);
                log("creating world");
                GameRules rules = new GameRules();
                mc.createWorldOpenFlows().createFreshLevel("preview", new LevelSettings("preview", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(20261230L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
                script();
                left = 200;
                return;
            }
            if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
            if (--left > 0) return;
            if (at >= STEPS.size()) { stage = 2; mc.stop(); return; }
            Step s = STEPS.get(at++);
            left = s.ticks();
            s.act().run();
        } catch (Throwable t) { log("ERROR " + t); t.printStackTrace(); }
    }
}
