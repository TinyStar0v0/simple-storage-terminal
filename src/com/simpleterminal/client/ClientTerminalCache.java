package com.simpleterminal.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.ItemStack;

/** Last item list received from the server, keyed by block position. */
public final class ClientTerminalCache {

    public static final class Snapshot {

        public final ItemStack[] stacks;
        public final long[] counts;
        public final long receivedAt = System.currentTimeMillis();

        Snapshot(ItemStack[] stacks, long[] counts) {
            this.stacks = stacks;
            this.counts = counts;
        }
    }

    private static final Map<Long, Snapshot> DATA = new ConcurrentHashMap<>();

    private ClientTerminalCache() {}

    public static void put(int x, int y, int z, ItemStack[] stacks, long[] counts) {
        DATA.put(pack(x, y, z), new Snapshot(stacks, counts));
    }

    public static Snapshot get(int x, int y, int z) {
        return DATA.get(pack(x, y, z));
    }

    public static void clear() {
        DATA.clear();
    }

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | ((long) z & 0x3FFFFFFL);
    }
}
