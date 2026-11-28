package com.simpleterminal.storage;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Identity of an item type as shown in the terminal: item + damage + NBT.
 * Stack size is deliberately ignored.
 */
public final class ItemKey {

    public final Item item;
    public final int damage;
    private final NBTTagCompound tag;
    private final int hash;

    public ItemKey(ItemStack stack) {
        this.item = stack.func_77973_b();
        this.damage = stack.func_77960_j();
        NBTTagCompound t = stack.func_77978_p();
        this.tag = t == null ? null : (NBTTagCompound) t.func_74737_b();
        this.hash = (item == null ? 0 : Item.func_150891_b(item)) * 31 + damage * 17 + (tag == null ? 0 : tag.hashCode());
    }

    public boolean matches(ItemStack stack) {
        if (stack == null || stack.func_77973_b() != item || stack.func_77960_j() != damage) return false;
        NBTTagCompound other = stack.func_77978_p();
        if (tag == null) return other == null;
        return tag.equals(other);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ItemKey)) return false;
        ItemKey other = (ItemKey) obj;
        if (item != other.item || damage != other.damage) return false;
        if (tag == null) return other.tag == null;
        return tag.equals(other.tag);
    }

    /** A display stack of size one for this key. */
    public ItemStack toStack() {
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tag != null) stack.func_77982_d((NBTTagCompound) tag.func_74737_b());
        return stack;
    }
}
