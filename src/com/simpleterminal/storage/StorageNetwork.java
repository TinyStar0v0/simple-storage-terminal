package com.simpleterminal.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.world.World;

import com.simpleterminal.ModConfig;
import com.simpleterminal.block.TileEntitySimpleTerminal;

/**
 * Aggregated view over every inventory around one terminal.
 *
 * <p>
 * Nothing is cached between rescans except the list of inventories: item counts are
 * always read live, so hoppers, pipes and drawer insertions are visible immediately.
 */
public final class StorageNetwork {

    private final TileEntitySimpleTerminal tile;
    private final World world;
    private final int x, y, z;

    private List<InventoryRef> refs = new ArrayList<>();
    private final Map<ItemKey, NetworkEntry> entries = new LinkedHashMap<>();
    private List<NetworkEntry> sorted = new ArrayList<>();
    private long lastScan = Long.MIN_VALUE;

    public StorageNetwork(TileEntitySimpleTerminal tile, World world, int x, int y, int z) {
        this.tile = tile;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void refresh(boolean force) {
        long now = world.func_82737_E();
        if (force || refs.isEmpty() || now - lastScan >= ModConfig.scanInterval) {
            refs = StorageScanner.scan(world, x, y, z, tile);
            lastScan = now;
        }
        rebuildIndex();
    }

    public List<InventoryRef> getInventories() {
        return refs;
    }

    public List<NetworkEntry> getEntries() {
        return sorted;
    }

    public long getTotalCount() {
        long total = 0;
        for (NetworkEntry entry : sorted) total += entry.count;
        return total;
    }

    public int getTypeCount() {
        return sorted.size();
    }

    public void rebuildIndexNow() {
        rebuildIndex();
    }

    private void rebuildIndex() {
        entries.clear();
        for (InventoryRef ref : refs) {
            for (int slot : ref.slots) {
                ItemStack stack = ref.get(slot);
                if (stack == null || stack.field_77994_a <= 0) continue;
                ItemKey key = new ItemKey(stack);
                NetworkEntry entry = entries.get(key);
                if (entry == null) {
                    entry = new NetworkEntry(key, stack.func_77946_l());
                    entries.put(key, entry);
                }
                entry.add(stack.field_77994_a);
            }
        }

        sorted = new ArrayList<>(entries.values());
        Collections.sort(sorted, new Comparator<NetworkEntry>() {

            @Override
            public int compare(NetworkEntry a, NetworkEntry b) {
                String na = a.display.func_82833_r();
                String nb = b.display.func_82833_r();
                int cmp = String.CASE_INSENSITIVE_ORDER.compare(na == null ? "" : na, nb == null ? "" : nb);
                if (cmp != 0) return cmp;
                return Integer.compare(
                    net.minecraft.item.Item.func_150891_b(a.display.func_77973_b()),
                    net.minecraft.item.Item.func_150891_b(b.display.func_77973_b()));
            }
        });
    }

    public NetworkEntry find(ItemStack stack) {
        if (stack == null) return null;
        return entries.get(new ItemKey(stack));
    }

    // ------------------------------------------------------------------
    // insertion
    // ------------------------------------------------------------------

    /** Inserts as much of {@code stack} as possible and returns the amount moved. */
    public int insert(ItemStack stack) {
        if (stack == null || stack.field_77994_a <= 0) return 0;
        refresh(false);

        int remaining = stack.field_77994_a;
        ItemKey wanted = new ItemKey(stack);

        // 1) top up existing matching stacks in normal inventories.
        for (InventoryRef ref : refs) {
            if (remaining <= 0) break;
            if (ref.isStorageDrawers() || ref.isFunctionalStorage()) continue;
            for (int slot : ref.slots) {
                if (remaining <= 0) break;
                ItemStack current = ref.get(slot);
                if (current == null || !wanted.matches(current)) continue;
                int before = current.field_77994_a;
                ItemStack copy = current.func_77946_l();
                copy.field_77994_a = before + remaining;
                ref.set(slot, copy);

                int moved = Math.max(0, Math.min(afterSize(ref, slot) - before, remaining));
                if (moved <= 0) {
                    // Never leave a write behind that we could not account for.
                    ref.set(slot, current);
                    break;
                }
                remaining -= moved;
                ref.markDirty();
            }
        }

        // 2) Storage Drawers: its IInventory insertion is not a normal slot write
        // (non-empty drawers treat it as a side buffer). Use the exact drawer API.
        for (InventoryRef ref : refs) {
            if (remaining <= 0) break;
            if (!ref.isStorageDrawers()) continue;
            long before = ref.countMatching(stack);
            int apiMoved = ref.insertDrawers(stack.func_77946_l(), remaining);
            long after = ref.countMatching(stack);
            int actual = (before < 0 || after < before) ? 0 : (int) Math.min(remaining, after - before);
            int moved = actual > 0 ? actual : Math.max(0, Math.min(apiMoved, remaining));
            if (moved <= 0) continue;
            remaining -= moved;
        }

        // 2b) Functional Storage: exact handler API, same reason as above.
        for (InventoryRef ref : refs) {
            if (remaining <= 0) break;
            if (!ref.isFunctionalStorage()) continue;
            long before = ref.countMatching(stack);
            int apiMoved = ref.insertFunctionalStorage(stack.func_77946_l(), remaining);
            long after = ref.countMatching(stack);
            int actual = (before < 0 || after < before) ? 0 : (int) Math.min(remaining, after - before);
            int moved = actual > 0 ? actual : Math.max(0, Math.min(apiMoved, remaining));
            if (moved <= 0) continue;
            remaining -= moved;
        }

        // 3) empty slots of normal inventories.
        for (InventoryRef ref : refs) {
            if (remaining <= 0) break;
            if (ref.isStorageDrawers() || ref.isFunctionalStorage()) continue;
            for (int slot : ref.slots) {
                if (remaining <= 0) break;
                if (ref.get(slot) != null) continue;
                ItemStack probe = stack.func_77946_l();
                probe.field_77994_a = 1;
                if (!ref.canInsert(slot, probe)) continue;
                ItemStack copy = stack.func_77946_l();
                copy.field_77994_a = remaining;
                ref.set(slot, copy);

                int moved = Math.max(0, Math.min(afterSize(ref, slot), remaining));
                if (moved <= 0) {
                    ref.set(slot, null);
                    break;
                }
                remaining -= moved;
                ref.markDirty();
            }
        }

        int inserted = stack.field_77994_a - remaining;
        if (inserted > 0) rebuildIndex();
        return inserted;
    }

    private int afterSize(InventoryRef ref, int slot) {
        ItemStack after = ref.get(slot);
        return after == null ? 0 : after.field_77994_a;
    }

    // ------------------------------------------------------------------
    // extraction
    // ------------------------------------------------------------------

    public ItemStack extract(ItemStack keyStack, int amount) {
        if (keyStack == null || amount <= 0) return null;
        refresh(false);
        ItemStack result = extractInternal(keyStack, amount);
        if (result != null) rebuildIndex();
        return result;
    }

    /** Extraction without a fresh scan; caller must refresh once and rebuild after. */
    public ItemStack extractInternal(ItemStack keyStack, int amount) {
        if (keyStack == null || amount <= 0) return null;
        ItemKey key = new ItemKey(keyStack);
        int remaining = amount;
        ItemStack result = null;

        for (InventoryRef ref : refs) {
            if (remaining <= 0) break;
            for (int slot : ref.slots) {
                if (remaining <= 0) break;
                ItemStack current = ref.get(slot);
                if (current == null || !key.matches(current)) continue;
                if (!ref.canExtract(slot, current)) continue;
                int take = Math.min(remaining, current.field_77994_a);
                ItemStack extracted = ref.extract(slot, take);
                if (extracted == null) continue;
                // Always account for everything the inventory actually removed.
                int got = extracted.field_77994_a;
                if (got <= 0) continue;
                remaining -= got;
                if (result == null) {
                    result = extracted.func_77946_l();
                } else {
                    result.field_77994_a += got;
                }
                ref.markDirty();
            }
        }

        return result;
    }

    /**
     * One scan for a whole NEI pull. Builds a wanted-key map and walks the refs
     * once, instead of rescanning every ref for every requested item.
     */
    public void withdrawBatch(EntityPlayer player, ItemStack[] stacks, int[] amounts) {
        if (player == null || stacks == null || stacks.length == 0) return;
        InventoryPlayer inventory = player.field_71071_by;
        refresh(false);

        java.util.Map<ItemKey, Integer> wanted = new java.util.HashMap<>();
        java.util.Map<ItemKey, ItemStack> results = new java.util.HashMap<>();
        for (int i = 0; i < stacks.length; i++) {
            ItemStack stack = stacks[i];
            if (stack == null) continue;
            int amount = amounts != null && i < amounts.length ? amounts[i] : stack.field_77994_a;
            if (amount <= 0) continue;
            ItemKey key = new ItemKey(stack);
            Integer old = wanted.get(key);
            wanted.put(key, (old == null ? 0 : old) + amount);
        }
        if (wanted.isEmpty()) return;

        for (InventoryRef ref : refs) {
            if (wanted.isEmpty()) break;
            for (int slot : ref.slots) {
                if (wanted.isEmpty()) break;
                ItemStack current = ref.get(slot);
                if (current == null) continue;
                ItemKey key = new ItemKey(current);
                Integer remaining = wanted.get(key);
                if (remaining == null || remaining <= 0) continue;
                if (!ref.canExtract(slot, current)) continue;
                int take = Math.min(remaining, current.field_77994_a);
                ItemStack extracted = ref.extract(slot, take);
                if (extracted == null || extracted.field_77994_a <= 0) continue;
                int got = extracted.field_77994_a;
                int left = remaining - got;
                if (left <= 0) wanted.remove(key);
                else wanted.put(key, left);
                ItemStack result = results.get(key);
                if (result == null) {
                    results.put(key, extracted.func_77946_l());
                } else {
                    result.field_77994_a += got;
                }
                ref.markDirty();
            }
        }
        rebuildIndex();
        for (ItemStack result : results.values()) {
            if (!inventory.func_70441_a(result)) player.func_71019_a(result, false);
        }
    }

    public boolean withdraw(EntityPlayer player, ItemStack keyStack, int amount, boolean toInventory) {
        if (player == null || keyStack == null || amount <= 0) return false;
        InventoryPlayer inventory = player.field_71071_by;

        ItemStack cursor = inventory.func_70445_o();
        int maxStack = Math.max(1, keyStack.func_77976_d());

        if (!toInventory) {
            if (cursor != null) {
                if (!new ItemKey(cursor).equals(new ItemKey(keyStack))) return false;
                int room = Math.min(maxStack, cursor.func_77976_d()) - cursor.field_77994_a;
                if (room <= 0) return false;
                amount = Math.min(amount, room);
            } else {
                amount = Math.min(amount, maxStack);
            }
        }

        ItemStack taken = extract(keyStack, amount);
        if (taken == null || taken.field_77994_a <= 0) return false;

        if (toInventory) {
            if (!inventory.func_70441_a(taken)) {
                player.func_71019_a(taken, false);
            }
            return true;
        }

        if (cursor == null) {
            inventory.func_70437_b(taken);
        } else {
            cursor.field_77994_a += taken.field_77994_a;
            inventory.func_70437_b(cursor);
        }
        syncCursor(player, inventory.func_70445_o());
        return true;
    }

    /** Puts one or a whole cursor stack into the network. */
    public boolean depositCursor(EntityPlayer player, ItemStack stack, int amount) {
        if (stack == null || stack.field_77994_a <= 0 || amount <= 0) return false;
        ItemStack cursor = player.field_71071_by.func_70445_o();
        if (cursor == null || !new ItemKey(cursor).equals(new ItemKey(stack))) return false;

        // Take the requested part off the cursor first; storage write happens after.
        int request = Math.min(amount, cursor.field_77994_a);
        ItemStack taken = cursor.func_77946_l();
        taken.field_77994_a = request;
        ItemStack rest = cursor.func_77946_l();
        rest.field_77994_a = cursor.field_77994_a - request;
        player.field_71071_by.func_70437_b(rest.field_77994_a <= 0 ? null : rest);
        syncCursor(player, player.field_71071_by.func_70445_o());

        int inserted;
        try {
            inserted = Math.max(0, Math.min(taken.field_77994_a, insert(taken)));
        } catch (Throwable t) {
            inserted = 0;
        }
        if (inserted < taken.field_77994_a) {
            ItemStack remainder = taken.func_77946_l();
            remainder.field_77994_a = taken.field_77994_a - inserted;
            ItemStack current = player.field_71071_by.func_70445_o();
            if (current == null) {
                player.field_71071_by.func_70437_b(remainder);
            } else if (new ItemKey(current).equals(new ItemKey(remainder))) {
                current.field_77994_a += remainder.field_77994_a;
                player.field_71071_by.func_70437_b(current);
            } else {
                player.field_71071_by.func_70441_a(remainder);
            }
            syncCursor(player, player.field_71071_by.func_70445_o());
        }
        return inserted > 0;
    }

    public static void syncCursor(EntityPlayer player, ItemStack stack) {
        if (!(player instanceof EntityPlayerMP)) return;
        EntityPlayerMP mp = (EntityPlayerMP) player;
        try {
            // 1.7.10 signals "cursor stack" with windowId -1, not slot -1.
            mp.field_71135_a.func_147359_a(new S2FPacketSetSlot(-1, 0, stack));
        } catch (Throwable ignored) {}
    }
}













