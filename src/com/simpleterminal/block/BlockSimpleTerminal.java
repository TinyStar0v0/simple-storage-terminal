package com.simpleterminal.block;

import java.lang.reflect.Method;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.simpleterminal.SimpleTerminalMod;

/** The terminal block. It has no GUI of its own beyond the container. */
public class BlockSimpleTerminal extends BlockContainer {

    private IIcon iconFront;
    private IIcon iconSide;
    private IIcon iconTop;

    public BlockSimpleTerminal() {
        super(Material.field_151573_f);
        func_149663_c("simpleterminal.terminal");
        func_149711_c(2.0F);
        func_149752_b(10.0F);
        func_149647_a(net.minecraft.creativetab.CreativeTabs.field_78031_c);
        func_149676_a(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public TileEntity func_149915_a(World world, int meta) {
        TileEntitySimpleTerminal tile = new TileEntitySimpleTerminal();
        tile.setFacing(meta & 7);
        return tile;
    }

    @Override
    public void func_149651_a(IIconRegister register) {
        iconFront = register.func_94245_a("simpleterminal:terminal_front");
        iconSide = register.func_94245_a("simpleterminal:terminal_side");
        iconTop = register.func_94245_a("simpleterminal:terminal_top");
    }

    @Override
    public IIcon func_149691_a(int side, int meta) {
        int front = meta & 7;
        // 0/1 is only used by the inventory item before placement.
        if (front < 2 || front > 5) front = 3;
        if (side == front) return iconFront;
        if (side == 0 || side == 1) return iconTop;
        return iconSide;
    }

    @Override
    public boolean func_149727_a(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.field_72995_K) return true;

        TileEntity tile = world.func_147438_o(x, y, z);
        if (!(tile instanceof TileEntitySimpleTerminal)) return false;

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
            open.invoke(player, SimpleTerminalMod.INSTANCE, Integer.valueOf(0), world, x, y, z);
        } catch (Throwable t) {
            SimpleTerminalMod.LOG.warn("Could not open terminal GUI: " + t);
        }
        return true;
    }

    @Override
    public void func_149689_a(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int dir = ((int) Math.floor(placer.field_70177_z * 4.0F / 360.0F + 0.5D)) & 3;
        // player yaw 0=south, 1=west, 2=north, 3=east; the screen faces the player
        int meta = dir == 0 ? 2 : dir == 1 ? 5 : dir == 2 ? 3 : 4;
        world.func_72921_c(x, y, z, meta, 2);
        TileEntity tile = world.func_147438_o(x, y, z);
        if (tile instanceof TileEntitySimpleTerminal) {
            ((TileEntitySimpleTerminal) tile).setFacing(meta);
        }
    }

    @Override
    public boolean func_149662_c() {
        return true;
    }

    @Override
    public boolean func_149686_d() {
        return true;
    }
}
