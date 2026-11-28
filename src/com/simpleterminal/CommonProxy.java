package com.simpleterminal;

import net.minecraft.entity.player.EntityPlayer;

import com.simpleterminal.block.TileEntitySimpleTerminal;

public class CommonProxy {

    public void preInit() {}

    public void init() {}

    public void postInit() {}

    public Object getClientGuiElement(EntityPlayer player, TileEntitySimpleTerminal tile, int x, int y, int z) {
        return null;
    }
}
