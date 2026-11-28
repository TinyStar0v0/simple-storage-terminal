package com.simpleterminal.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.simpleterminal.block.TileEntitySimpleTerminal;
import com.simpleterminal.storage.StorageNetwork;

/** Container for the storage terminal: player inventory only. */
public class ContainerSimpleTerminal extends Container {

    public static final int SLOT_PLAYER_START = 0;
    public static final int SLOT_PLAYER_END = 36;

    private final TileEntitySimpleTerminal tile;
    private final EntityPlayer player;
    private final InventoryPlayer playerInventory;
    private final int x, y, z;

    public ContainerSimpleTerminal(EntityPlayer player, TileEntitySimpleTerminal tile, int x, int y, int z) {
        this.player = player;
        this.playerInventory = player.field_71071_by;
        this.tile = tile;
        this.x = x;
        this.y = y;
        this.z = z;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                func_75146_a(new Slot(playerInventory, 9 + row * 9 + col, 8 + col * 18, 104 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            func_75146_a(new Slot(playerInventory, col, 8 + col * 18, 162));
        }

        if (!player.field_70170_p.field_72995_K && player instanceof EntityPlayerMP && tile != null) {
            tile.addViewer((EntityPlayerMP) player);
        }
    }

    @Override
    public boolean func_75145_c(EntityPlayer player) {
        return player.func_70011_f(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D
            && player.field_70170_p.func_147439_a(x, y, z) instanceof com.simpleterminal.block.BlockSimpleTerminal;
    }

    @Override
    public ItemStack func_82846_b(EntityPlayer player, int index) {
        Slot slot = (Slot) field_75151_b.get(index);
        if (slot == null || !slot.func_75216_d()) return null;
        ItemStack stack = slot.func_75211_c();
        ItemStack original = stack.func_77946_l();

        // Player inventory -> storage. Remove the stack from the slot before the
        // storage write, then put back only what the storage refused.
        if (tile != null) {
            if (player.field_70170_p.field_72995_K) return null;
            StorageNetwork net = tile.getNetwork();
            if (net != null) {
                int amount = stack.field_77994_a;
                ItemStack taken = slot.func_75209_a(amount);
                if (taken != null) {
                    int inserted;
                    try {
                        inserted = Math.max(0, Math.min(taken.field_77994_a, net.insert(taken)));
                    } catch (Throwable t) {
                        inserted = 0;
                    }
                    if (inserted < taken.field_77994_a) {
                        ItemStack remainder = taken.func_77946_l();
                        remainder.field_77994_a = taken.field_77994_a - inserted;
                        if (slot.func_75211_c() == null) {
                            slot.func_75215_d(remainder);
                        } else if (!player.field_71071_by.func_70441_a(remainder)) {
                            player.func_71019_a(remainder, false);
                        }
                    }
                    slot.func_75218_e();
                    this.func_75142_b();
                    tile.sendSnapshotTo((EntityPlayerMP) player);
                    return null;
                }
            }
        }

        if (!func_75135_a(stack, SLOT_PLAYER_START, SLOT_PLAYER_END, false)) {
            return original;
        }
        slot.func_75218_e();
        return null;
    }

    @Override
    public void func_75134_a(EntityPlayer player) {
        super.func_75134_a(player);
        if (tile != null && player instanceof EntityPlayerMP) {
            tile.removeViewer((EntityPlayerMP) player);
        }
    }

    public TileEntitySimpleTerminal getTile() {
        return tile;
    }
}
