package com.simpleterminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;

import com.simpleterminal.CommonProxy;
import com.simpleterminal.block.TileEntitySimpleTerminal;

import cpw.mods.fml.common.Loader;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void postInit() {
        NEICompat.register();
    }

    @SubscribeEvent
    public void onMouseEvent(MouseEvent event) {
        if (event.dwheel == 0) return;
        Minecraft mc = Minecraft.func_71410_x();
        if (mc != null && mc.field_71462_r instanceof GuiSimpleTerminal) {
            ((GuiSimpleTerminal) mc.field_71462_r).scrollBy(event.dwheel);
        }
    }

    @Override
    public Object getClientGuiElement(EntityPlayer player, TileEntitySimpleTerminal tile, int x, int y, int z) {
        if (Loader.isModLoaded("NotEnoughItems")) {
            return new GuiSimpleTerminalNei(player, tile, x, y, z);
        }
        return new GuiSimpleTerminal(player, tile, x, y, z);
    }
}


