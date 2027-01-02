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

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Runtime-safe bridge to Create 6.0 logistics (Cardboard Packages, Stock Links/Tickers, LogisticsManager).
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
    private static Class<?> packageOrderWithCraftsClass;
    private static Class<?> bigItemStackClass;
    private static Class<?> requestTypeClass;
    private static Method getSummaryOfNetworkMethod;
    private static Method getCountOfMethod;
    private static Method broadcastPackageRequestMethod;
    private static Method orderWithCraftsSimpleMethod;
    private static Constructor<?> packageOrderCtor;
    private static Constructor<?> bigItemStackCtor;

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
            try {
                packageOrderCtor = packageOrderClass.getConstructor(List.class);
                bigItemStackCtor = bigItemStackClass.getConstructor(ItemStack.class, int.class);
            } catch (Throwable ignored) {}
            try {
                packageOrderWithCraftsClass = Class.forName("com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts");
                orderWithCraftsSimpleMethod = packageOrderWithCraftsClass.getMethod("simple", List.class);
            } catch (Throwable ignored) {}
            try {
                requestTypeClass = Class.forName("com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour$RequestType");
            } catch (Throwable ignored) {}
            try {
                getSummaryOfNetworkMethod = logisticsManagerClass.getMethod("getSummaryOfNetwork", UUID.class, boolean.class);
            } catch (Throwable ignored) {}
            for (Method m : logisticsManagerClass.getMethods()) {
                if (m.getName().equals("broadcastPackageRequest") && m.getParameterCount() == 5) {
                    broadcastPackageRequestMethod = m;
                    break;
                }
            }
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

    /** Extracts the network UUID from a Create Stock Link or Stock Ticker block entity at pos, or null. */
    public static UUID stockLinkNetwork(ServerLevel level, BlockPos pos) {
        if (!loaded() || !level.isLoaded(pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        // PackagerLinkBlockEntity (stock_link) and StockTickerBlockEntity (stock_ticker) both expose behaviour/freqId
        try {
            var field = be.getClass().getField("freqId");
            Object val = field.get(be);
            if (val instanceof UUID u) return u;
        } catch (Throwable ignored) {}
        try {
            var behaviour = be.getClass().getField("behaviour").get(be);
            if (behaviour != null) {
                Object val = behaviour.getClass().getField("freqId").get(behaviour);
                if (val instanceof UUID u) return u;
            }
        } catch (Throwable ignored) {}
        try {
            var m = be.getClass().getMethod("getNetworkId");
            Object val = m.invoke(be);
            if (val instanceof UUID u) return u;
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Finds a Create Stock Ticker or Stock Link network UUID adjacent to (or within 2 blocks of) a lectern.
     * Returns null if Create isn't installed or no linked stock node is nearby.
     */
    public static UUID findNearbyStockNetwork(ServerLevel level, BlockPos lecternPos) {
        if (!loaded() || level == null || lecternPos == null) return null;
        // Check immediate 6 neighbors first
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            BlockPos p = lecternPos.relative(dir);
            if (isStockNode(level, p)) {
                UUID id = stockLinkNetwork(level, p);
                if (id != null) return id;
            }
        }
        // Then scan within 2 blocks
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) <= 1) continue;
                    BlockPos p = lecternPos.offset(dx, dy, dz);
                    if (isStockNode(level, p)) {
                        UUID id = stockLinkNetwork(level, p);
                        if (id != null) return id;
                    }
                }
            }
        }
        return null;
    }

    /** Returns how many of {@code sample} are available in the Create logistics network, or -1 if unavailable. */
    public static int networkStockCount(UUID networkId, ItemStack sample) {
        if (!loaded() || networkId == null || sample.isEmpty() || getSummaryOfNetworkMethod == null) return -1;
        try {
            Object summary = getSummaryOfNetworkMethod.invoke(null, networkId, true);
            if (summary == null) return -1;
            if (getCountOfMethod == null) {
                getCountOfMethod = summary.getClass().getMethod("getCountOf", ItemStack.class);
            }
            Object count = getCountOfMethod.invoke(summary, sample);
            return count instanceof Integer i ? i : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /**
     * Returns all item stacks currently available in the Create logistics network summary (with full counts),
     * or {@code null} if Create isn't installed or the summary cannot be read.
     */
    public static List<ItemStack> networkSummaryStacks(UUID networkId) {
        if (!loaded() || networkId == null || getSummaryOfNetworkMethod == null) return null;
        try {
            Object summary = getSummaryOfNetworkMethod.invoke(null, networkId, true);
            if (summary == null) return null;
            Object raw = summary.getClass().getMethod("getStacks").invoke(summary);
            if (!(raw instanceof List<?> list)) return null;
            List<ItemStack> out = new ArrayList<>(list.size());
            for (Object entry : list) {
                if (entry == null) continue;
                Object stObj = entry.getClass().getField("stack").get(entry);
                int count = entry.getClass().getField("count").getInt(entry);
                if (stObj instanceof ItemStack st && !st.isEmpty() && count > 0) {
                    out.add(st.copyWithCount(count));
                }
            }
            return out;
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Failed to read Create network summary for {}: {}", networkId, t.toString());
            return null;
        }
    }

    /**
     * Broadcasts a Create 6.0 package request on {@code networkId} addressed to {@code address}.
     * Returns true if Create accepted and dispatched the request.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean requestPackage(UUID networkId, ItemStack sample, int count, String address) {
        if (!loaded() || networkId == null || sample.isEmpty() || count <= 0) return false;
        if (broadcastPackageRequestMethod == null || bigItemStackCtor == null || requestTypeClass == null) return false;
        try {
            Object bigStack = bigItemStackCtor.newInstance(sample.copyWithCount(1), count);
            List<Object> entries = List.of(bigStack);
            Object order;
            Class<?> orderParam = broadcastPackageRequestMethod.getParameterTypes()[2];
            if (packageOrderWithCraftsClass != null && orderParam.isAssignableFrom(packageOrderWithCraftsClass) && orderWithCraftsSimpleMethod != null) {
                order = orderWithCraftsSimpleMethod.invoke(null, entries);
            } else if (packageOrderCtor != null && orderParam.isAssignableFrom(packageOrderClass)) {
                order = packageOrderCtor.newInstance(entries);
            } else {
                return false;
            }
            Object reqType = Enum.valueOf((Class<Enum>) requestTypeClass, "PLAYER");
            Object res = broadcastPackageRequestMethod.invoke(null, networkId, reqType, order, null, address == null ? "" : address);
            return Boolean.TRUE.equals(res);
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Create package request failed for {}: {}", address, t.toString());
            return false;
        }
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
        getCountOfMethod = null;
    }

    private CreateMarketBridge() {}
}
