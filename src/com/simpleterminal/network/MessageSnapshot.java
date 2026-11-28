package com.simpleterminal.network;

import io.netty.buffer.ByteBuf;

import net.minecraft.item.ItemStack;

import com.simpleterminal.client.ClientTerminalCache;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

/** Server -> client: the aggregated item list. */
public class MessageSnapshot implements IMessage {

    public int x, y, z;
    public ItemStack[] stacks = new ItemStack[0];
    public long[] counts = new long[0];

    public MessageSnapshot() {}

    public MessageSnapshot(int x, int y, int z, int size) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.stacks = new ItemStack[size];
        this.counts = new long[size];
    }

    private int cursor;

    public void add(ItemStack stack, long count) {
        if (cursor >= stacks.length) return;
        stacks[cursor] = stack.func_77946_l();
        counts[cursor] = count;
        cursor++;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        int size = buf.readUnsignedShort();
        stacks = new ItemStack[size];
        counts = new long[size];
        for (int i = 0; i < size; i++) {
            stacks[i] = ByteBufUtils.readItemStack(buf);
            counts[i] = buf.readLong();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeShort(stacks.length);
        for (int i = 0; i < stacks.length; i++) {
            ByteBufUtils.writeItemStack(buf, stacks[i]);
            buf.writeLong(counts[i]);
        }
    }

    public static class Handler implements IMessageHandler<MessageSnapshot, IMessage> {

        @Override
        public IMessage onMessage(MessageSnapshot message, MessageContext ctx) {
            ClientTerminalCache.put(message.x, message.y, message.z, message.stacks, message.counts);
            return null;
        }
    }
}
