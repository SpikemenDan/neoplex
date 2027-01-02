package dev.neoplex.core.net;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Network {
    private static final java.util.Map<java.util.UUID, Long> LAST_MENU = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<java.util.UUID, Long> LAST_LECTERN = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register(RegisterPayloadHandlersEvent e) {
        // Version "1" channels never change, so any Core version can join any server (see LegacyPayloads)
        var old = e.registrar("1").optional();
        old.playToClient(LegacyPayloads.Status.TYPE, LegacyPayloads.Status.CODEC, (payload, ctx) -> ClientStatus.current = payload.upgrade());
        old.playToClient(LegacyPayloads.Menu.TYPE, LegacyPayloads.Menu.CODEC, (payload, ctx) -> ClientStatus.menu(payload.upgrade()));
        old.playToServer(LegacyPayloads.MenuRequest.TYPE, LegacyPayloads.MenuRequest.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p && allowed(p)) PacketDistributor.sendToPlayer(p, LegacyPayloads.Menu.of(MenuData.build(p, payload.tab(), "", true)));
        });
        // Newer channels: new names, so an older game simply doesn't have them. Change a codec = new name.
        var reg = e.registrar("1").optional();
        reg.playToClient(StatusPayload.TYPE, StatusPayload.CODEC, (payload, ctx) -> ClientStatus.current = payload);
        reg.playToClient(MenuPayload.TYPE, MenuPayload.CODEC, (payload, ctx) -> ClientStatus.menu(payload));
        reg.playToServer(MenuRequestPayload.TYPE, MenuRequestPayload.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p && allowed(p)) PacketDistributor.sendToPlayer(p, MenuData.build(p, payload.tab(), payload.page()));
        });
        reg.playToClient(PursePayload.TYPE, PursePayload.CODEC, (payload, ctx) -> ClientStatus.purse = payload.counts());
        reg.playToClient(OutskirtsNamePayload.TYPE, OutskirtsNamePayload.CODEC, (payload, ctx) -> ClientStatus.outskirts = payload.name());
        reg.playToClient(SelectionPayload.TYPE, SelectionPayload.CODEC, (payload, ctx) -> ClientStatus.selection = payload);
        reg.playToClient(SelectionPayload.State.TYPE, SelectionPayload.State.CODEC, (payload, ctx) -> ClientStatus.selectionMarking = payload.marking());
        reg.playToServer(SelectionPayload.Cancel.TYPE, SelectionPayload.Cancel.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p && dev.neoplex.core.building.StorageMarker.marking(p.getUUID()))
                dev.neoplex.core.building.StorageMarker.cancel(p);
        });
        reg.playToClient(LecternPayload.TYPE, LecternPayload.CODEC, (payload, ctx) -> ClientStatus.lectern = payload);
        reg.playToClient(TradePayload.TYPE, TradePayload.CODEC, (payload, ctx) -> ClientStatus.trade = payload);
        reg.playToClient(LecternPayload.Info.TYPE, LecternPayload.Info.CODEC, (payload, ctx) -> dev.neoplex.core.net.ClientStatus.marketInfo.add(payload.data()));
        reg.playToServer(LecternPayload.Ask.TYPE, LecternPayload.Ask.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p && allowed(p, LAST_LECTERN, 50) && p.containerMenu instanceof dev.neoplex.core.market.CounterMenu m) m.ask(payload.what()); // only from an open counter
        });
        reg.playToServer(PursePayload.Take.TYPE, PursePayload.Take.CODEC, (payload, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer p) || !allowed(p)) return;
            var ids = new java.util.ArrayList<>(dev.neoplex.core.economy.Economies.coins().keySet());
            if (payload.count() > 0 && payload.coin() >= 0 && payload.coin() < ids.size())
                dev.neoplex.core.economy.Purse.takeOut(p, ids.get(payload.coin()), Math.min(payload.count(), 64));
            else if (payload.coin() == -2) dev.neoplex.core.economy.Purse.sweep(p); // put loose coins in
            else if (payload.coin() == -3) dev.neoplex.core.economy.Purse.depositCarried(p, payload.count()); // put cursor coins in (0 = all)
            else if (payload.coin() == -4) dev.neoplex.core.economy.Purse.depositSlot(p, payload.count()); // shift-click inventory coin slot in
            else dev.neoplex.core.economy.Purse.sync(p);
        });
    }

    /** A held key or a spammed button can't flood the server. */
    private static boolean allowed(ServerPlayer p) {
        return allowed(p, LAST_MENU, 150);
    }

    private static boolean allowed(ServerPlayer p, java.util.Map<java.util.UUID, Long> lastMap, long gapMs) {
        if (!dev.neoplex.core.Gate.on) return false;
        long now = System.currentTimeMillis();
        Long last = lastMap.get(p.getUUID());
        if (last != null && now - last < gapMs) return false;
        lastMap.put(p.getUUID(), now);
        return true;
    }

    /** Whether this player's game has Neoplex Core and can show the status display. */
    public static boolean hasDisplay(ServerPlayer p) {
        return p.connection.hasChannel(StatusPayload.TYPE) || p.connection.hasChannel(LegacyPayloads.Status.TYPE);
    }

    public static void send(ServerPlayer p, StatusPayload s) {
        if (p.connection.hasChannel(StatusPayload.TYPE)) PacketDistributor.sendToPlayer(p, s);
        else if (p.connection.hasChannel(LegacyPayloads.Status.TYPE)) PacketDistributor.sendToPlayer(p, LegacyPayloads.Status.of(s));
    }

    public static void resetForNewWorld() { LAST_MENU.clear(); LAST_LECTERN.clear(); }

    private Network() {}
}
