package com.simpleterminal.client;

import net.minecraft.entity.player.EntityPlayer;

import com.simpleterminal.block.TileEntitySimpleTerminal;

import codechicken.nei.guihook.IGuiHandleMouseWheel;

/**
 * Optional NEI-aware subclass. Kept separate so the base GUI still loads in
 * packs without NotEnoughItems.
 */
public class GuiSimpleTerminalNei extends GuiSimpleTerminal implements IGuiHandleMouseWheel {

    public GuiSimpleTerminalNei(EntityPlayer player, TileEntitySimpleTerminal tile, int x, int y, int z) {
        super(player, tile, x, y, z);
    }

    @Override
    public void mouseScrolled(int wheel) {
        scrollBy(wheel);
    }
}
