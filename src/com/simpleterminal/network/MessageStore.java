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

/** Client -> server: deposit one/whole cursor stack into the network. */
public class MessageStore implements IMessage {

    public int x, y, z;
    public ItemStack stack;
    public int amount;

    public MessageStore() {}

    public MessageStore(int x, int y, int z, ItemStack stack, int amount) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.stack = stack == null ? null : stack.func_77946_l();
        this.amount = amount;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        stack = ByteBufUtils.readItemStack(buf);
        amount = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeItemStack(buf, stack);
        buf.writeInt(amount);
    }

    public static class Handler implements IMessageHandler<MessageStore, IMessage> {

        @Override
        public IMessage onMessage(MessageStore message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().field_147369_b;
            if (player == null || message.stack == null || message.amount <= 0) return null;
            TileEntity tile = player.field_70170_p.func_147438_o(message.x, message.y, message.z);
            if (!(tile instanceof TileEntitySimpleTerminal)) return null;

            TileEntitySimpleTerminal terminal = (TileEntitySimpleTerminal) tile;
            StorageNetwork net = terminal.getNetwork();
            if (net != null) {
                net.depositCursor(player, message.stack, message.amount);
                terminal.sendSnapshotTo(player);
            }
            return null;
        }
    }
}
