package com.simpleterminal.network;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

import com.simpleterminal.block.TileEntitySimpleTerminal;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/** Client -> server: "please send me the current item list". */
public class MessageRequest implements IMessage {

    public int x, y, z;

    public MessageRequest() {}

    public MessageRequest(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    public static class Handler implements IMessageHandler<MessageRequest, IMessage> {

        @Override
        public IMessage onMessage(MessageRequest message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().field_147369_b;
            if (player == null) return null;
            TileEntity tile = player.field_70170_p.func_147438_o(message.x, message.y, message.z);
            if (tile instanceof TileEntitySimpleTerminal) {
                ((TileEntitySimpleTerminal) tile).sendSnapshotTo(player);
            }
            return null;
        }
    }
}
