package com.simpleterminal.storage;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.simpleterminal.ModConfig;

/**
 * Finds inventories around a terminal and turns them into {@link InventoryRef}s.
 *
 * <p>
 * Generic 1.7.10 mods are handled through {@link IInventory}. Functional Storage's
 * tile entities are not IInventory themselves, so their public
 * {@code getInventoryView()} adapter is used. Drawers that are already part of a
 * controller network are skipped to avoid counting every item twice.
 */
public final class StorageScanner {

    private static final Map<Class<?>, Method> INVENTORY_VIEW = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method> CONTROLLER_POS = new ConcurrentHashMap<>();
    private static final Method MISSING;

    static {
        Method missing = null;
        try {
            missing = StorageScanner.class.getDeclaredMethod("missing");
        } catch (Throwable ignored) {}
        MISSING = missing;
    }

    private static void missing() {}

    private StorageScanner() {}

    private static final class Candidate {

        final TileEntity tile;
        final IInventory inventory;
        final double distSq;

        Candidate(TileEntity tile, IInventory inventory, double distSq) {
            this.tile = tile;
            this.inventory = inventory;
            this.distSq = distSq;
        }
    }

    public static List<InventoryRef> scan(World world, int tx, int ty, int tz, TileEntity self) {
        int r = ModConfig.range;
        List<Candidate> candidates = new ArrayList<>();
        Set<Long> fsControllers = new HashSet<>();
        boolean hasStorageDrawersController = false;

        for (int x = tx - r; x <= tx + r; x++) {
            for (int y = Math.max(0, ty - r); y <= Math.min(255, ty + r); y++) {
                for (int z = tz - r; z <= tz + r; z++) {
                    if (!world.func_72899_e(x, y, z)) continue;
                    TileEntity te = world.func_147438_o(x, y, z);
                    if (te == null || te == self) continue;
                    if (te instanceof com.simpleterminal.block.TileEntitySimpleTerminal) continue;

                    String cn = te.getClass()
                        .getName();
                    String lower = cn.toLowerCase(Locale.ROOT);
                    if (ModConfig.isBlacklisted(cn)) continue;
                    if (!accepted(lower)) continue;

                    IInventory inv = resolveInventory(te);
                    if (inv == null || !hasSlots(inv)) continue;

                    if (lower.contains("functionalstorage") && lower.contains("controller")) {
                        fsControllers.add(pack(x, y, z));
                    }
                    if (cn.equals("com.jaquadro.minecraft.storagedrawers.block.tile.TileEntityController")) {
                        hasStorageDrawersController = true;
                    }

                    double dx = x - tx;
                    double dy = y - ty;
                    double dz = z - tz;
                    candidates.add(new Candidate(te, inv, dx * dx + dy * dy + dz * dz));
                }
            }
        }

        List<InventoryRef> out = new ArrayList<>();
        Map<IInventory, Boolean> seen = new IdentityHashMap<>();
        for (Candidate c : candidates) {
            String cn = c.tile.getClass()
                .getName();
            String lower = cn.toLowerCase(Locale.ROOT);

            // A Storage Drawers controller aggregates every linked drawer.
            if (hasStorageDrawersController && lower.contains("storagedrawers")
                && lower.contains("tileentitydrawers")) {
                continue;
            }

            // Functional Storage: only skip drawers that point at a controller we actually found.
            if (lower.contains("functionalstorage") && !lower.contains("controller")) {
                int[] pos = controllerPos(c.tile);
                if (pos != null && fsControllers.contains(pack(pos[0], pos[1], pos[2]))) continue;
            }

            if (seen.put(c.inventory, Boolean.TRUE) != null) continue;

            int side = sideFrom(c.tile, tx, ty, tz);
            InventoryRef ref = new InventoryRef(c.inventory, side, c.distSq, c.tile);
            if (ref.isValid()) out.add(ref);
        }

        Collections.sort(out, new Comparator<InventoryRef>() {

            @Override
            public int compare(InventoryRef a, InventoryRef b) {
                return Double.compare(a.distSq, b.distSq);
            }
        });
        return out;
    }

    private static boolean accepted(String lower) {
        if (lower.contains("gregtech") && !looksLikeStorage(lower)) return false;
        if (lower.contains("enderchest")) return false;

        if (looksLikeStorage(lower)) return true;

        // Never route player items into machine slots of other mods.
        if (!ModConfig.acceptAllInventories) return false;
        if (lower.contains("machine") || lower.contains("machines")
            || lower.contains("generator")
            || lower.contains("boiler")
            || lower.contains("reactor")
            || lower.contains("furnace")) {
            return false;
        }

        // Vanilla containers that are not really storage: never route player items into them.
        if (lower.startsWith("net.minecraft.tileentity.tileentity")) {
            if (lower.contains("furnace") || lower.contains("brewing") || lower.contains("dispenser")
                || lower.contains("dropper") || lower.contains("hopper")) {
                return false;
            }
        }
        return true;
    }

    private static boolean looksLikeStorage(String lower) {
        return lower.contains("chest") || lower.contains("barrel")
            || lower.contains("drawer")
            || lower.contains("crate")
            || lower.contains("cabinet")
            || lower.contains("storage")
            || lower.contains("vault")
            || lower.contains("strongbox")
            || lower.contains("compactor");
    }

    private static boolean hasSlots(IInventory inventory) {
        try {
            return inventory.func_70302_i_() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static IInventory resolveInventory(TileEntity te) {
        if (te instanceof IInventory) return (IInventory) te;

        Class<?> clazz = te.getClass();
        Method m = INVENTORY_VIEW.get(clazz);
        if (m == null) {
            m = findNoArgMethod(clazz, "getInventoryView", IInventory.class);
            INVENTORY_VIEW.put(clazz, m == null ? MISSING : m);
        }
        if (m == null || m == MISSING) {
            // A couple of 1.7.10 storage mods use this name instead.
            m = findNoArgMethod(clazz, "getInventory", IInventory.class);
            if (m == null) return null;
        }
        try {
            Object value = m.invoke(te);
            return value instanceof IInventory ? (IInventory) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int[] controllerPos(TileEntity te) {
        Class<?> clazz = te.getClass();
        Method m = CONTROLLER_POS.get(clazz);
        if (m == null) {
            m = findNoArgMethod(clazz, "getControllerPosition", int[].class);
            CONTROLLER_POS.put(clazz, m == null ? MISSING : m);
        }
        if (m == null || m == MISSING) return null;
        try {
            Object value = m.invoke(te);
            if (value instanceof int[]) {
                int[] pos = (int[]) value;
                if (pos.length >= 3) return pos;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Method findNoArgMethod(Class<?> clazz, String name, Class<?> returnType) {
        try {
            Method m = clazz.getMethod(name);
            if (returnType.isAssignableFrom(m.getReturnType())) {
                m.setAccessible(true);
                return m;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** Side of the scanned inventory that faces the terminal. */
    private static int sideFrom(TileEntity te, int tx, int ty, int tz) {
        int dx = Integer.signum(tx - te.field_145851_c);
        int dy = Integer.signum(ty - te.field_145848_d);
        int dz = Integer.signum(tz - te.field_145849_e);
        if (dx > 0) return 5; // east
        if (dx < 0) return 4; // west
        if (dy > 0) return 1; // up
        if (dy < 0) return 0; // down
        if (dz > 0) return 3; // south
        return 2; // north
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (z & 0x3FFFFFF);
    }

}


