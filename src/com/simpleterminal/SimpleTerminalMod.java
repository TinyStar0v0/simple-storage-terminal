package com.simpleterminal;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.simpleterminal.block.BlockSimpleTerminal;
import com.simpleterminal.block.TileEntitySimpleTerminal;
import com.simpleterminal.network.MessageExtract;
import com.simpleterminal.network.MessageRequest;
import com.simpleterminal.network.MessageSnapshot;
import com.simpleterminal.network.MessageStore;
import com.simpleterminal.util.Log;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;

@Mod(
    modid = SimpleTerminalMod.MODID,
    name = SimpleTerminalMod.NAME,
    version = SimpleTerminalMod.VERSION,
    acceptableRemoteVersions = "*",
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "after:functionalstorage;after:StorageDrawers;after:appliedenergistics2")
public class SimpleTerminalMod {

    public static final String MODID = "simpleterminal";
    public static final String NAME = "Simple Crafting Terminal";
    public static final String VERSION = "1.2.3";

    public static SimpleTerminalMod INSTANCE;
    public static final Log LOG = new Log();
    public static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);

    public static Block BLOCK_TERMINAL;

    @SidedProxy(clientSide = "com.simpleterminal.client.ClientProxy", serverSide = "com.simpleterminal.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        INSTANCE = this;
        ModConfig.load(event.getSuggestedConfigurationFile());

        BLOCK_TERMINAL = new BlockSimpleTerminal();
        GameRegistry.registerBlock(BLOCK_TERMINAL, "terminal");
        GameRegistry.registerTileEntity(TileEntitySimpleTerminal.class, MODID + ":terminal");

        NETWORK.registerMessage(MessageSnapshot.Handler.class, MessageSnapshot.class, 0, Side.CLIENT);
        NETWORK.registerMessage(MessageRequest.Handler.class, MessageRequest.class, 1, Side.SERVER);
        NETWORK.registerMessage(MessageExtract.Handler.class, MessageExtract.class, 2, Side.SERVER);
        NETWORK.registerMessage(MessageStore.Handler.class, MessageStore.class, 3, Side.SERVER);

        proxy.preInit();
        LOG.info("preInit complete (range=" + ModConfig.range + ")");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new GuiHandler());
        proxy.init();
        LOG.info("init complete");
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        try {
            GameRegistry.addRecipe(
                new ItemStack(BLOCK_TERMINAL, 1),
                "IGI",
                "GCG",
                "IGI",
                'I',
                net.minecraft.init.Items.field_151042_j,
                'G',
                net.minecraft.init.Blocks.field_150359_w,
                'C',
                net.minecraft.init.Blocks.field_150462_ai);
        } catch (Throwable t) {
            LOG.warn("recipe registration failed: " + t);
        }
        proxy.postInit();
        LOG.info("postInit complete");
    }

    @Mod.EventHandler
    public void serverStarting(cpw.mods.fml.common.event.FMLServerStartingEvent event) {
        event.registerServerCommand(new SctermCommand());
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        if (Boolean.getBoolean("simpleterminal.selftest")) {
            SelfTest.run();
        }
        if (Boolean.getBoolean("simpleterminal.testworld")) {
            net.minecraft.server.MinecraftServer server = cpw.mods.fml.common.FMLCommonHandler.instance()
                .getMinecraftServerInstance();
            TestWorldBuilder.build(server);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new TestWorldBuilder());
        }
    }

    public static class GuiHandler implements cpw.mods.fml.common.network.IGuiHandler {

        @Override
        public Object getServerGuiElement(int id, net.minecraft.entity.player.EntityPlayer player,
            net.minecraft.world.World world, int x, int y, int z) {
            if (id != 0) return null;
            net.minecraft.tileentity.TileEntity tile = world.func_147438_o(x, y, z);
            if (tile instanceof TileEntitySimpleTerminal) {
                return new com.simpleterminal.container.ContainerSimpleTerminal(
                    player,
                    (TileEntitySimpleTerminal) tile,
                    x,
                    y,
                    z);
            }
            return null;
        }

        @Override
        public Object getClientGuiElement(int id, net.minecraft.entity.player.EntityPlayer player,
            net.minecraft.world.World world, int x, int y, int z) {
            if (id != 0) return null;
            net.minecraft.tileentity.TileEntity tile = world.func_147438_o(x, y, z);
            if (tile instanceof TileEntitySimpleTerminal) {
                return proxy.getClientGuiElement(player, (TileEntitySimpleTerminal) tile, x, y, z);
            }
            return null;
        }
    }

    /** Optional startup verification; enabled with -Dsimpleterminal.selftest=true. */
    static final class SelfTest {

        static void run() {
            LOG.info("selftest: mod loaded, block=" + Block.func_149682_b(BLOCK_TERMINAL));
            LOG.info("selftest: config range=" + ModConfig.range + " acceptAll=" + ModConfig.acceptAllInventories);
            net.minecraft.server.MinecraftServer server = cpw.mods.fml.common.FMLCommonHandler.instance()
                .getMinecraftServerInstance();
            if (server == null || server.field_71305_c == null || server.field_71305_c.length == 0) return;
            net.minecraft.world.World world = server.field_71305_c[0];
            if (world == null) return;
            LOG.info("selftest: world=" + world.func_72912_H().func_76065_j());
        }
    }
}

































