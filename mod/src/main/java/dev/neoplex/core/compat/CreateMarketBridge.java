package dev.neoplex.core.compat;

import dev.neoplex.core.NeoplexCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Runtime-safe bridge to Create 6.0 logistics (Cardboard Packages, Stock Links, LogisticsManager).
 * Uses reflection so Neoplex Core keeps running cleanly on servers/tests without Create installed.
 */
public final class CreateMarketBridge {
    private static Boolean present;
    private static Class<?> packageItemClass;
    private static Method isPackageMethod;
    private static Method getContentsMethod;
    private static Object packageContentsComponent;
    private static Class<?> packagerLinkBeClass;
    private static Class<?> logisticsManagerClass;
    private static Class<?> packageOrderClass;
    private static Class<?> bigItemStackClass;
    private static Method getSummaryOfNetworkMethod;
    private static Method broadcastPackageRequestMethod;

    public static boolean loaded() {
        if (present == null) {
            present = ModList.get().isLoaded("create");
            if (present) initReflection();
        }
        return present;
    }

    private static void initReflection() {
        try {
            packageItemClass = Class.forName("com.simibubi.create.content.logistics.box.PackageItem");
            isPackageMethod = packageItemClass.getMethod("isPackage", ItemStack.class);
            getContentsMethod = packageItemClass.getMethod("getContents", ItemStack.class);
            try {
                Class<?> allComponents = Class.forName("com.simibubi.create.AllDataComponents");
                Object holder = allComponents.getField("PACKAGE_CONTENTS").get(null);
                if (holder instanceof net.minecraft.core.component.DataComponentType<?>) {
                    packageContentsComponent = holder;
                } else if (holder instanceof java.util.function.Supplier<?> sup) {
                    packageContentsComponent = sup.get();
                }
            } catch (Throwable ignored) {}
            packagerLinkBeClass = Class.forName("com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity");
            logisticsManagerClass = Class.forName("com.simibubi.create.content.logistics.packagerLink.LogisticsManager");
            packageOrderClass = Class.forName("com.simibubi.create.content.logistics.stockTicker.PackageOrder");
            bigItemStackClass = Class.forName("com.simibubi.create.content.logistics.BigItemStack");
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Create 6.0 logistics reflection partial/unavailable: {}", t.toString());
        }
    }

    /**
     * Writes updated contents back into a Create Cardboard Package stack.
     * Returns true only when the component was successfully updated.
     */
    @SuppressWarnings("unchecked")
    public static boolean setPackageContents(ItemStack stack, IItemHandler contents) {
        if (!loaded() || stack.isEmpty() || contents == null || packageContentsComponent == null) return false;
        try {
            List<ItemStack> items = new ArrayList<>(contents.getSlots());
            for (int i = 0; i < contents.getSlots(); i++) {
                items.add(contents.getStackInSlot(i).copy());
            }
            var type = (net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>) packageContentsComponent;
            stack.set(type, net.minecraft.world.item.component.ItemContainerContents.fromItems(items));
            return true;
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Failed to write updated Create package contents: {}", t.toString());
            return false;
        }
    }

    /** True if the stack is a Create Cardboard Package. */
    public static boolean isPackage(ItemStack stack) {
        if (!loaded() || isPackageMethod == null || stack.isEmpty()) return false;
        try {
            return Boolean.TRUE.equals(isPackageMethod.invoke(null, stack));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Reads the IItemHandler inside a Create Cardboard Package, or null if not a package / unsupported. */
    public static IItemHandler packageContents(ItemStack stack) {
        if (!isPackage(stack) || getContentsMethod == null) return null;
        try {
            Object res = getContentsMethod.invoke(null, stack);
            return res instanceof IItemHandler h ? h : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Extracts the network UUID from a Create Stock Link block entity at pos, or null if not a Stock Link. */
    public static UUID stockLinkNetwork(ServerLevel level, BlockPos pos) {
        if (!loaded() || packagerLinkBeClass == null || !level.isLoaded(pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || !packagerLinkBeClass.isInstance(be)) return null;
        try {
            var field = be.getClass().getField("freqId");
            Object val = field.get(be);
            if (val instanceof UUID u) return u;
        } catch (Throwable ignored) {}
        try {
            var m = be.getClass().getMethod("getNetworkId");
            Object val = m.invoke(be);
            if (val instanceof UUID u) return u;
        } catch (Throwable ignored) {}
        return null;
    }

    /** Reads all stacks inside a Create Cardboard Package (copy). */
    public static List<ItemStack> peekPackage(ItemStack pkg) {
        IItemHandler h = packageContents(pkg);
        if (h == null) return List.of();
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack st = h.getStackInSlot(i);
            if (!st.isEmpty()) out.add(st.copy());
        }
        return out;
    }

    /** True if the block at pos is a Create Stock Link or Stock Ticker. */
    public static boolean isStockNode(ServerLevel level, BlockPos pos) {
        if (!loaded() || !level.isLoaded(pos)) return false;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        return id != null && id.getNamespace().equals("create")
                && (id.getPath().equals("stock_link") || id.getPath().equals("stock_ticker"));
    }

    /** True if the block at pos is a Create Frogport or Packager/Postbox/Chest pickup node. */
    public static boolean isPickupContainer(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        return level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, null) != null;
    }

    public static void reset() {
        present = null;
    }

    private CreateMarketBridge() {}
}
