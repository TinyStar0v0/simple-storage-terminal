package com.simpleterminal.network;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import com.simpleterminal.block.TileEntitySimpleTerminal;
import com.simpleterminal.storage.StorageNetwork;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/** Client -> server: take items out of the network. */
public class MessageExtract implements IMessage {

    public int x, y, z;
    public ItemStack stack;
    public int amount;
    public boolean toInventory;

    public MessageExtract() {}

    public MessageExtract(int x, int y, int z, ItemStack stack, int amount, boolean toInventory) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.stack = stack == null ? null : stack.func_77946_l();
        this.amount = amount;
        this.toInventory = toInventory;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        stack = ByteBufUtils.readItemStack(buf);
        amount = buf.readInt();
        toInventory = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeItemStack(buf, stack);
        buf.writeInt(amount);
        buf.writeBoolean(toInventory);
    }

    public static class Handler implements IMessageHandler<MessageExtract, IMessage> {

        @Override
        public IMessage onMessage(MessageExtract message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().field_147369_b;
            if (player == null || message.stack == null) return null;
            // NEI's crafting tree pulls from the terminal without replacing the
            // open container; proximity is the authority here.
            if (player.func_70011_f(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) return null;
            TileEntity tile = player.field_70170_p.func_147438_o(message.x, message.y, message.z);
            if (!(tile instanceof TileEntitySimpleTerminal)) return null;

            TileEntitySimpleTerminal terminal = (TileEntitySimpleTerminal) tile;
            StorageNetwork net = terminal.getNetwork();
            if (net != null) {
                net.withdraw(player, message.stack, message.amount, message.toInventory);
                terminal.sendSnapshotTo(player);
            }
            return null;
        }
    }
}



