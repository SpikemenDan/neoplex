package dev.neoplex.core.market;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

/** Several chests acting as one, for a counter with more than one intake or shelf chest. */
final class MultiHandler implements IItemHandler {
    private final List<IItemHandler> parts;

    MultiHandler(List<IItemHandler> parts) { this.parts = parts; }

    private int[] find(int slot) {
        for (int i = 0; i < parts.size(); i++) {
            int n = parts.get(i).getSlots();
            if (slot < n) return new int[] {i, slot};
            slot -= n;
        }
        return null;
    }

    @Override
    public int getSlots() {
        int n = 0;
        for (IItemHandler h : parts) n += h.getSlots();
        return n;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        int[] f = find(slot);
        return f == null ? ItemStack.EMPTY : parts.get(f[0]).getStackInSlot(f[1]);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        int[] f = find(slot);
        return f == null ? stack : parts.get(f[0]).insertItem(f[1], stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        int[] f = find(slot);
        return f == null ? ItemStack.EMPTY : parts.get(f[0]).extractItem(f[1], amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        int[] f = find(slot);
        return f == null ? 0 : parts.get(f[0]).getSlotLimit(f[1]);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        int[] f = find(slot);
        return f != null && parts.get(f[0]).isItemValid(f[1], stack);
    }
}
