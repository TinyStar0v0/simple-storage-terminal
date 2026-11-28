package com.simpleterminal.storage;

import net.minecraft.item.ItemStack;

/** One aggregated item type in the terminal list. */
public final class NetworkEntry {

    public final ItemKey key;
    public final ItemStack display;
    public long count;

    public NetworkEntry(ItemKey key, ItemStack display) {
        this.key = key;
        this.display = display;
        this.display.field_77994_a = 1;
    }

    public void add(long amount) {
        this.count += amount;
    }
}
