package com.simpleterminal.block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.simpleterminal.ModConfig;
import com.simpleterminal.SimpleTerminalMod;
import com.simpleterminal.container.ContainerSimpleTerminal;
import com.simpleterminal.network.MessageSnapshot;
import com.simpleterminal.storage.ItemKey;
import com.simpleterminal.storage.NetworkEntry;
import com.simpleterminal.storage.StorageNetwork;

/** The terminal block's server-side state. */
public class TileEntitySimpleTerminal extends TileEntity implements ISidedInventory {

    private StorageNetwork network;
    private final Map<UUID, EntityPlayerMP> viewers = new HashMap<>();
    private int tickCounter;
    private int facing = 2;
    private List<NetworkEntry> cachedEntries = new ArrayList<>();
    private List<ExternalSlot> externalSlots = new ArrayList<>();
    private long cacheTime = Long.MIN_VALUE;
    private boolean cacheReady;

    private static final class ExternalSlot {

        final NetworkEntry entry;
        final int offset;

        ExternalSlot(NetworkEntry entry, int offset) {
            this.entry = entry;
            this.offset = offset;
        }
    }

    public StorageNetwork getNetwork() {
        if (network == null && func_145831_w() != null) {
            network = new StorageNetwork(this, func_145831_w(), field_145851_c, field_145848_d, field_145849_e);
        }
        return network;
    }

    public int getFacing() {
        return facing;
    }

    public void setFacing(int facing) {
        this.facing = facing & 7;
    }

    public void addViewer(EntityPlayerMP player) {
        if (player == null) return;
        viewers.put(player.func_110124_au(), player);
        sendSnapshotTo(player);
    }

    public void removeViewer(EntityPlayerMP player) {
        if (player == null) return;
        viewers.remove(player.func_110124_au());
    }

    public void sendSnapshotTo(EntityPlayerMP player) {
        if (player == null || func_145831_w() == null || func_145831_w().field_72995_K) return;
        StorageNetwork net = getNetwork();
        if (net == null) return;
        net.refresh(false);

        List<NetworkEntry> entries = net.getEntries();
        cacheEntries(net);
        int limit = Math.min(entries.size(), ModConfig.maxEntries);
        MessageSnapshot message = new MessageSnapshot(field_145851_c, field_145848_d, field_145849_e, limit);
        for (int i = 0; i < limit; i++) {
            NetworkEntry entry = entries.get(i);
            message.add(entry.display, entry.count);
        }
        try {
            SimpleTerminalMod.NETWORK.sendTo(message, player);
        } catch (Throwable t) {
            SimpleTerminalMod.LOG.warn("snapshot send failed: " + t);
        }
    }

    private void sendSnapshots() {
        Iterator<Map.Entry<UUID, EntityPlayerMP>> it = viewers.entrySet()
            .iterator();
        while (it.hasNext()) {
            EntityPlayerMP player = it.next()
                .getValue();
            if (player == null || !player.func_70089_S()) {
                it.remove();
                continue;
            }
            sendSnapshotTo(player);
        }
    }

    @Override
    public void func_145845_h() {
        World world = func_145831_w();
        if (world == null || world.field_72995_K) return;

        tickCounter++;
        if (!viewers.isEmpty() && tickCounter % 20 == 0) {
            sendSnapshots();
        }
    }

    @Override
    public void func_145839_a(NBTTagCompound tag) {
        super.func_145839_a(tag);
        facing = tag.func_74762_e("Facing");
    }

    @Override
    public void func_145841_b(NBTTagCompound tag) {
        super.func_145841_b(tag);
        tag.func_74768_a("Facing", facing);
    }

    @Override
    public void func_145843_s() {
        super.func_145843_s();
        viewers.clear();
        network = null;
        cachedEntries.clear();
        externalSlots.clear();
        cacheReady = false;
    }

    @Override
    public void func_70296_d() {
        super.func_70296_d();
    }

    // ------------------------------------------------------------------
    // Read-only IInventory view. Other mods may inspect the aggregated
    // contents and insert, but never poll-extract: extraction would refresh
    // the whole network and is far too expensive for pipe round-robins.
    // ------------------------------------------------------------------

    private void ensureCache() {
        if (func_145831_w() == null) return;
        long now = func_145831_w().func_82737_E();
        if (cacheReady && now - cacheTime < 100L) return;
        StorageNetwork net = getNetwork();
        if (net == null) return;
        net.refresh(false);
        cacheEntries(net);
        cacheTime = now;
        cacheReady = true;
    }

    private void cacheEntries(StorageNetwork net) {
        // Keep external slot indices stable. A pipe/Tinkers station may cache a
        // slot number while the network list is re-sorted; rebuilding the list
        // from scratch makes those readers point at the wrong item. Preserve old
        // positions, turn removed items into empty slots, and append new keys.
        Map<ItemKey, NetworkEntry> fresh = new HashMap<>();
        for (NetworkEntry entry : net.getEntries()) fresh.put(entry.key, entry);
        List<NetworkEntry> stable = new ArrayList<>(cachedEntries.size());
        for (NetworkEntry old : cachedEntries) {
            if (old == null) {
                stable.add(null);
                continue;
            }
            NetworkEntry current = fresh.remove(old.key);
            stable.add(current);
        }
        for (NetworkEntry entry : net.getEntries()) {
            if (fresh.remove(entry.key) != null) stable.add(entry);
        }
        cachedEntries = stable;

        // Expose one stack per 64 items so IInventory readers (Tinkers'
        // Crafting Station, pipes) do not clamp a 128-item type to a single 64.
        List<ExternalSlot> slots = new ArrayList<>();
        for (NetworkEntry entry : stable) {
            if (entry == null || entry.count <= 0) continue;
            int chunks = (int) ((entry.count + 63L) / 64L);
            for (int chunk = 0; chunk < chunks; chunk++) {
                slots.add(new ExternalSlot(entry, chunk * 64));
            }
        }
        externalSlots = slots;
    }

    @Override
    public int func_70302_i_() {
        ensureCache();
        return externalSlots.size();
    }

    @Override
    public ItemStack func_70301_a(int slot) {
        ensureCache();
        if (slot < 0 || slot >= externalSlots.size()) return null;
        ExternalSlot view = externalSlots.get(slot);
        NetworkEntry entry = view.entry;
        if (entry == null || entry.count <= view.offset) return null;
        ItemStack stack = entry.display.func_77946_l();
        stack.field_77994_a = (int) Math.min(entry.count - view.offset, 64L);
        return stack;
    }

    @Override
    public ItemStack func_70298_a(int slot, int amount) {
        if (!ModConfig.allowExternalExtraction || amount <= 0) return null;
        ensureCache();
        if (slot < 0 || slot >= externalSlots.size()) return null;
        ExternalSlot view = externalSlots.get(slot);
        NetworkEntry entry = view.entry;
        if (entry == null || entry.count <= view.offset) return null;
        StorageNetwork net = getNetwork();
        if (net == null) return null;
        int want = Math.min(amount, (int) Math.min(entry.count - view.offset, 64L));
        ItemStack taken = net.extract(entry.display, want);
        cacheEntries(net);
        if (func_145831_w() != null) cacheTime = func_145831_w().func_82737_E();
        cacheReady = true;
        return taken;
    }

    @Override
    public ItemStack func_70304_b(int slot) {
        return func_70298_a(slot, 64);
    }

    @Override
    public void func_70299_a(int slot, ItemStack stack) {
        if (stack == null || stack.field_77994_a <= 0 || func_145831_w() == null) return;
        if (func_145831_w().field_72995_K) return;
        StorageNetwork net = getNetwork();
        if (net == null) return;
        ItemStack copy = stack.func_77946_l();
        int moved = net.insert(copy);
        cacheEntries(net);
        if (moved < stack.field_77994_a) {
            ItemStack remainder = stack.func_77946_l();
            remainder.field_77994_a = stack.field_77994_a - moved;
            EntityItem entity = new EntityItem(
                func_145831_w(),
                field_145851_c + 0.5D,
                field_145848_d + 0.5D,
                field_145849_e + 0.5D,
                remainder);
            func_145831_w().func_72838_d(entity);
        }
    }

    @Override
    public String func_145825_b() {
        return "Simple Storage Terminal";
    }

    @Override
    public boolean func_145818_k_() {
        return false;
    }

    @Override
    public int func_70297_j_() {
        return 64;
    }

    @Override
    public boolean func_70300_a(EntityPlayer player) {
        return player.func_70011_f(field_145851_c + 0.5D, field_145848_d + 0.5D, field_145849_e + 0.5D) <= 64.0D;
    }

    @Override
    public void func_70295_k_() {}

    @Override
    public void func_70305_f() {}

    @Override
    public boolean func_94041_b(int slot, ItemStack stack) {
        return true;
    }

    @Override
    public int[] func_94128_d(int side) {
        int size = func_70302_i_();
        int[] slots = new int[size];
        for (int i = 0; i < size; i++) slots[i] = i;
        return slots;
    }

    @Override
    public boolean func_102007_a(int slot, ItemStack stack, int side) {
        return true;
    }

    @Override
    public boolean func_102008_b(int slot, ItemStack stack, int side) {
        return ModConfig.allowExternalExtraction;
    }
    /** Used by the optional startup self-test. */
    public List<String> debugDump() {
        List<String> lines = new ArrayList<>();
        StorageNetwork net = getNetwork();
        if (net == null) return lines;
        net.refresh(true);
        lines.add("inventories=" + net.getInventories().size());
        for (com.simpleterminal.storage.InventoryRef ref : net.getInventories()) {
            lines.add("  " + ref.describe());
        }
        lines.add("types=" + net.getTypeCount() + " total=" + net.getTotalCount());
        return lines;
    }
}












