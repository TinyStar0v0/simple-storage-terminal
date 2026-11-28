package com.simpleterminal;

import java.lang.reflect.Method;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;

/**
 * Debug-only helper, enabled with {@code -Dsimpleterminal.testworld=true}.
 * Builds a small storage room at the world spawn and opens the terminal once.
 */
public final class TestWorldBuilder {

    private static int bx, by, bz;
    private static boolean opened;

    @SubscribeEvent
    public void onLogin(PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (opened) return;
        opened = true;

        player.func_70107_b(bx + 0.5D, by, bz + 2.5D);
        player.field_70177_z = 180.0F;
        player.field_70125_A = 15.0F;
        player.field_71075_bZ.field_75098_d = true;
        player.field_71075_bZ.field_75101_c = true;

        if (bx == 0 && by == 0 && bz == 0) return;
        try {
            Method open = player.getClass()
                .getMethod(
                    "openGui",
                    Object.class,
                    int.class,
                    World.class,
                    int.class,
                    int.class,
                    int.class);
            open.invoke(player, SimpleTerminalMod.INSTANCE, Integer.valueOf(0), player.field_70170_p, bx, by, bz - 2);
        } catch (Throwable t) {
            SimpleTerminalMod.LOG.warn("test GUI open failed: " + t);
        }
    }

    public static void build(MinecraftServer server) {
        if (server == null || server.field_71305_c == null || server.field_71305_c.length == 0) return;
        World world = server.field_71305_c[0];
        if (world == null) return;
        WorldInfo info = world.func_72912_H();
        bx = info.func_76079_c();
        by = info.func_76075_d();
        bz = info.func_76074_e();
        if (by < 5) by = 64;

        // floor and clear space
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                world.func_147465_d(bx + dx, by - 1, bz + dz, Blocks.field_150348_b, 0, 3);
                for (int dy = 0; dy <= 3; dy++) {
                    world.func_147468_f(bx + dx, by + dy, bz + dz);
                }
            }
        }

        world.func_147465_d(bx, by, bz - 2, SimpleTerminalMod.BLOCK_TERMINAL, 3, 3);
        world.func_147465_d(bx + 2, by, bz - 2, Blocks.field_150486_ae, 0, 3);
        world.func_147465_d(bx - 2, by, bz - 2, Blocks.field_150486_ae, 0, 3);

        fillChest(world, bx + 2, by, bz - 2, 0, new ItemStack(Items.field_151042_j, 64));
        fillChest(world, bx + 2, by, bz - 2, 1, new ItemStack(Items.field_151034_e, 32));
        fillChest(world, bx - 2, by, bz - 2, 0, new ItemStack(Blocks.field_150359_w, 64));
        fillChest(world, bx - 2, by, bz - 2, 1, new ItemStack(Items.field_151045_i, 16));

        SimpleTerminalMod.LOG.info("test room built at " + bx + "," + by + "," + bz);
    }

    private static void fillChest(World world, int x, int y, int z, int slot, ItemStack stack) {
        TileEntity te = world.func_147438_o(x, y, z);
        if (te instanceof TileEntityChest) {
            ((TileEntityChest) te).func_70299_a(slot, stack);
        }
    }
}

