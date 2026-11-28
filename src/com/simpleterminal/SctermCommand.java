package com.simpleterminal;

import java.util.Collections;
import java.util.List;

import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;

import com.simpleterminal.block.TileEntitySimpleTerminal;

/** Small diagnostic command: /scterm dump */
public class SctermCommand implements ICommand {

    @Override
    public String func_71517_b() {
        return "scterm";
    }

    @Override
    public String func_71518_a(ICommandSender sender) {
        return "/scterm dump";
    }

    @Override
    public List func_71514_a() {
        return Collections.emptyList();
    }

    @Override
    public void func_71515_b(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayer)) {
            sender.func_145747_a(new ChatComponentText("[scterm] Run this as a player."));
            return;
        }
        EntityPlayer player = (EntityPlayer) sender;
        TileEntitySimpleTerminal terminal = findNearest(player);
        if (terminal == null) {
            sender.func_145747_a(new ChatComponentText("[scterm] No terminal within 8 blocks."));
            return;
        }
        List<String> lines = terminal.debugDump();
        sender.func_145747_a(new ChatComponentText("[scterm] " + lines.size() + " diagnostic lines:"));
        int sent = 0;
        for (String line : lines) {
            if (sent++ >= 20) {
                sender.func_145747_a(new ChatComponentText("[scterm] ..."));
                break;
            }
            sender.func_145747_a(new ChatComponentText("  " + line));
        }
    }

    private TileEntitySimpleTerminal findNearest(EntityPlayer player) {
        int px = (int) Math.floor(player.field_70165_t);
        int py = (int) Math.floor(player.field_70163_u);
        int pz = (int) Math.floor(player.field_70161_v);
        TileEntitySimpleTerminal best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = px - 8; x <= px + 8; x++) {
            for (int y = Math.max(0, py - 4); y <= Math.min(255, py + 4); y++) {
                for (int z = pz - 8; z <= pz + 8; z++) {
                    TileEntity te = player.field_70170_p.func_147438_o(x, y, z);
                    if (!(te instanceof TileEntitySimpleTerminal)) continue;
                    double dist = player.func_70011_f(x + 0.5D, y + 0.5D, z + 0.5D);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = (TileEntitySimpleTerminal) te;
                    }
                }
            }
        }
        return best;
    }

    @Override
    public boolean func_71519_b(ICommandSender sender) {
        return true;
    }

    @Override
    public List func_71516_a(ICommandSender sender, String[] args) {
        return Collections.emptyList();
    }

    @Override
    public boolean func_82358_a(String[] args, int index) {
        return false;
    }

    @Override
    public int compareTo(Object other) {
        return func_71517_b().compareTo(((ICommand) other).func_71517_b());
    }
}
