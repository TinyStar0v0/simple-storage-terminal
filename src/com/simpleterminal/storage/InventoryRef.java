package com.simpleterminal.storage;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/**
 * A single scanned inventory (one block) plus the face through which the terminal
 * touches it. All accesses are defensive because 1.7.10 storage mods are not
 * always well behaved about slot arrays.
 */
public final class InventoryRef {

    public final IInventory inventory;
    public final int side;
    public final int[] slots;
    public final double distSq;
    public final TileEntity tile;

    public InventoryRef(IInventory inventory, int side, double distSq, TileEntity tile) {
        this.inventory = inventory;
        this.side = side;
        this.distSq = distSq;
        this.tile = tile;
        if (inventory instanceof ISidedInventory) {
            int[] accessible = ((ISidedInventory) inventory).func_94128_d(side);
            this.slots = accessible == null ? new int[0] : accessible;
        } else {
            int size = safeSize();
            this.slots = new int[size];
            for (int i = 0; i < size; i++) this.slots[i] = i;
        }
    }

    private int safeSize() {
        try {
            return Math.max(0, inventory.func_70302_i_());
        } catch (Throwable t) {
            return 0;
        }
    }

    public boolean isValid() {
        return slots.length > 0;
    }

    /**
     * Storage Drawers mutates the ItemStack passed to setInventorySlotContents to
     * the amount it really stored, which is the only reliable immediate feedback:
     * its IInventory read-back can lag one tick. Other inventories are read back
     * normally.
     */
    public boolean isStorageDrawers() {
        return tile != null && tile.getClass()
            .getName()
            .startsWith("com.jaquadro.minecraft.storagedrawers.");
    }

    public boolean isFunctionalStorage() {
        return tile != null && tile.getClass()
            .getName()
            .startsWith("com.hfstudio.functionalstorage.");
    }

    /**
     * Exact live count of one item in this inventory. Used as the authority for
     * how many items an insertion actually moved, because some storage APIs return
     * 0 (or null) even after storing successfully.
     */
    public long countMatching(ItemStack stack) {
        if (stack == null) return 0;
        ItemKey key = new ItemKey(stack);
        try {
            if (isStorageDrawers()) return countDrawerGroup(key);
            if (isFunctionalStorage()) return countFunctional(key);
        } catch (Throwable t) {
            return -1;
        }
        long count = 0;
        for (int slot : slots) {
            ItemStack current = get(slot);
            if (current != null && key.matches(current)) count += current.field_77994_a;
        }
        return count;
    }

    private long countDrawerGroup(ItemKey key) throws Exception {
        java.lang.reflect.Method getCount = tile.getClass()
            .getMethod("getDrawerCount");
        java.lang.reflect.Method getDrawer = tile.getClass()
            .getMethod("getDrawer", int.class);
        int count = (Integer) getCount.invoke(tile);
        long total = 0;
        for (int i = 0; i < count; i++) {
            Object drawer = getDrawer.invoke(tile, i);
            if (drawer == null) continue;
            Class<?> dc = drawer.getClass();
            Object prototype = accessible(dc, "getStoredItemPrototype").invoke(drawer);
            if (!(prototype instanceof ItemStack)) continue;
            if (!key.matches((ItemStack) prototype)) continue;
            total += (Integer) accessible(dc, "getStoredItemCount").invoke(drawer);
        }
        return total;
    }

    private long countFunctional(ItemKey key) throws Exception {
        Object handler = tile.getClass()
            .getMethod("getItemHandler")
            .invoke(tile);
        if (handler == null) return -1;
        Class<?> hc = handler.getClass();
        int count = (Integer) accessible(hc, "getStorageCount").invoke(handler);
        long total = 0;
        for (int i = 0; i < count; i++) {
            Object snapshot = accessible(hc, "getSnapshot", int.class).invoke(handler, i);
            if (snapshot == null) continue;
            Object template = accessible(snapshot.getClass(), "getTemplate")
                .invoke(snapshot);
            if (!(template instanceof ItemStack)) continue;
            if (!key.matches((ItemStack) template)) continue;
            total += (Long) accessible(snapshot.getClass(), "getAmount")
                .invoke(snapshot);
        }
        return total;
    }

    /**
     * Functional Storage exposes an exact item-handler API; the IInventory view is
     * only an adapter and can lag just like Storage Drawers.
     *
     * @return inserted amount, or -1 if the handler is unavailable
     */
    public int insertFunctionalStorage(ItemStack stack, int amount) {
        if (tile == null || amount <= 0) return 0;
        try {
            Object handler = tile.getClass()
                .getMethod("getItemHandler")
                .invoke(tile);
            if (handler == null) return -1;
            Class<?> hc = handler.getClass();
            java.lang.reflect.Method getSlots = accessible(hc, "getSlots");
            java.lang.reflect.Method insert = accessible(hc, "insertItem", int.class, ItemStack.class, boolean.class);
            int slots = (Integer) getSlots.invoke(handler);
            ItemStack remaining = stack.func_77946_l();
            remaining.field_77994_a = amount;
            int moved = 0;
            for (int i = 0; i < slots && remaining != null && remaining.field_77994_a > 0; i++) {
                int before = remaining.field_77994_a;
                Object result = insert.invoke(handler, i, remaining, Boolean.FALSE);
                // Functional Storage returns null when everything was accepted.
                if (result == null) {
                    moved += before;
                    remaining = null;
                    break;
                }
                if (!(result instanceof ItemStack)) break;
                ItemStack leftover = (ItemStack) result;
                int left = leftover.field_77994_a;
                moved += Math.max(0, Math.min(before, before - left));
                if (left <= 0) {
                    remaining = null;
                    break;
                }
                remaining = leftover;
            }
            if (moved > 0) markDirty();
            return moved;
        } catch (Throwable t) {
            return -1;
        }
    }

    /**
     * Storage Drawers does not implement normal IInventory insertion for non-empty
     * drawers (setInventorySlotContents writes the side buffer). Use its own API so
     * the returned amount is exact and no ghost insert can happen.
     *
     * @return inserted amount, or -1 if this drawer flavour has no usable API
     */
    public int insertDrawers(ItemStack stack, int amount) {
        if (tile == null || amount <= 0) return 0;
        try {
            // Individual blocks and controllers both expose the IDrawerGroup API.
            // This avoids the side-dependent IInventory slot mapping and always
            // merges into a matching drawer before opening a new one.
            return insertDrawerGroup(stack, amount);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static java.lang.reflect.Method accessible(Class<?> clazz, String name, Class<?>... params)
        throws Exception {
        java.lang.reflect.Method method = clazz.getMethod(name, params);
        method.setAccessible(true);
        return method;
    }

    private int insertDrawerGroup(ItemStack stack, int amount) throws Exception {
        java.lang.reflect.Method getCount = tile.getClass()
            .getMethod("getDrawerCount");
        java.lang.reflect.Method getDrawer = tile.getClass()
            .getMethod("getDrawer", int.class);
        int count = (Integer) getCount.invoke(tile);
        // Existing matching drawers first, then empty ones. This is the "put it
        // where the same item already lives" priority.
        int moved = fillDrawerPass(stack, amount, getDrawer, count, false);
        if (moved < amount) {
            moved += fillDrawerPass(stack, amount - moved, getDrawer, count, true);
        }
        if (moved > 0) markDirty();
        return moved;
    }

    private int fillDrawerPass(ItemStack stack, int amount, java.lang.reflect.Method getDrawer, int count,
        boolean emptyPass) throws Exception {
        int moved = 0;
        for (int i = 0; i < count && amount > 0; i++) {
            Object drawer = getDrawer.invoke(tile, i);
            if (drawer == null) continue;
            Class<?> dc = drawer.getClass();
            boolean empty = (Boolean) accessible(dc, "isEmpty").invoke(drawer);
            if (empty != emptyPass) continue;
            if (empty) {
                // An empty drawer has no stored item yet, so canItemBeStored may
                // report false until the template is installed.
                accessible(dc, "setStoredItem", ItemStack.class, int.class).invoke(drawer, stack, 0);
            }
            java.lang.reflect.Method canStore = accessible(dc, "canItemBeStored", ItemStack.class);
            if (!(Boolean) canStore.invoke(drawer, stack)) {
                if (empty) {
                    accessible(dc, "setStoredItem", ItemStack.class, int.class).invoke(drawer, null, 0);
                }
                continue;
            }
            int capacity = (Integer) accessible(dc, "getRemainingCapacity").invoke(drawer);
            if (capacity <= 0) continue;
            int take = Math.min(amount, capacity);
            int current = (Integer) accessible(dc, "getStoredItemCount").invoke(drawer);
            accessible(dc, "setStoredItemCount", int.class).invoke(drawer, current + take);
            moved += take;
            amount -= take;
        }
        return moved;
    }

    public ItemStack get(int slot) {
        try {
            return inventory.func_70301_a(slot);
        } catch (Throwable t) {
            return null;
        }
    }

    public void set(int slot, ItemStack stack) {
        try {
            inventory.func_70299_a(slot, stack);
        } catch (Throwable ignored) {
            // Some inventories reject direct writes; the re-read in StorageNetwork
            // will notice that nothing changed.
        }
    }

    public ItemStack extract(int slot, int amount) {
        try {
            return inventory.func_70298_a(slot, amount);
        } catch (Throwable t) {
            return null;
        }
    }

    public int limit() {
        try {
            return Math.max(1, inventory.func_70297_j_());
        } catch (Throwable t) {
            return 64;
        }
    }

    public boolean canInsert(int slot, ItemStack stack) {
        try {
            if (!inventory.func_94041_b(slot, stack)) return false;
            if (inventory instanceof ISidedInventory) {
                return ((ISidedInventory) inventory).func_102007_a(slot, stack, side);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean canExtract(int slot, ItemStack stack) {
        try {
            if (inventory instanceof ISidedInventory) {
                return ((ISidedInventory) inventory).func_102008_b(slot, stack, side);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public void markDirty() {
        try {
            inventory.func_70296_d();
        } catch (Throwable ignored) {
            // not all wrappers implement this
        }
    }

    public String describe() {
        String name;
        try {
            name = inventory.func_145825_b();
        } catch (Throwable t) {
            name = "?";
        }
        String cls = tile == null ? "?" : tile.getClass()
            .getName();
        return name + "@" + (tile == null ? "?" : tile.field_145851_c + "," + tile.field_145848_d + "," + tile.field_145849_e)
            + " ["
            + cls
            + "]";
    }
}




