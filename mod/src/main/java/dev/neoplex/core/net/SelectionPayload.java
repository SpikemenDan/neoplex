package dev.neoplex.core.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Active building-plot and storage-area corner selections sent to the client so they render like Create's Super Glue
 * overlay in Government Blue. Optional channel: older clients keep dust particles instead.
 */
public record SelectionPayload(String dim, List<Box> boxes, boolean hasPreview, BlockPos previewFirst) implements CustomPacketPayload {
    public record Box(BlockPos lo, BlockPos hi) {}

    public static final SelectionPayload EMPTY = new SelectionPayload("", List.of(), false, BlockPos.ZERO);
    public static final int MAX_BOXES = 64;

    public static final Type<SelectionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "selection"));
    public static final StreamCodec<FriendlyByteBuf, SelectionPayload> CODEC = StreamCodec.of(
            SelectionPayload::write,
            SelectionPayload::read);

    private static void write(FriendlyByteBuf buf, SelectionPayload p) {
        buf.writeUtf(p.dim);
        int n = Math.min(p.boxes.size(), MAX_BOXES);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            Box b = p.boxes.get(i);
            buf.writeBlockPos(b.lo);
            buf.writeBlockPos(b.hi);
        }
        buf.writeBoolean(p.hasPreview);
        if (p.hasPreview) buf.writeBlockPos(p.previewFirst);
    }

    private static SelectionPayload read(FriendlyByteBuf buf) {
        String dim = buf.readUtf();
        int n = Math.max(0, Math.min(buf.readVarInt(), MAX_BOXES));
        List<Box> boxes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            boxes.add(new Box(buf.readBlockPos(), buf.readBlockPos()));
        }
        boolean hasPreview = buf.readBoolean();
        BlockPos first = hasPreview ? buf.readBlockPos() : BlockPos.ZERO;
        return new SelectionPayload(dim, List.copyOf(boxes), hasPreview, first);
    }

    public boolean isEmpty() {
        return boxes.isEmpty() && !hasPreview;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** Server -> client flag telling the client whether active corner-selection marking is on (distinct from passive Show Plot/Areas). */
    public record State(boolean marking) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "selection_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, s) -> buf.writeBoolean(s.marking),
                buf -> new State(buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server cancel request when left-clicking air while actively marking a building plot or storage area. */
    public record Cancel() implements CustomPacketPayload {
        public static final Cancel INSTANCE = new Cancel();
        public static final Type<Cancel> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "selection_cancel"));
        public static final StreamCodec<FriendlyByteBuf, Cancel> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
