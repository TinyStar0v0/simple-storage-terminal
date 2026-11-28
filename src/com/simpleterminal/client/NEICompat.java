package com.simpleterminal.client;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.Loader;

/**
 * Optional NEI bridge: tells NEI which item is under the mouse in our custom
 * item grid, so NEI's R/U recipe and usage keys work there too.
 */
public final class NEICompat {

    private static boolean available;

    private NEICompat() {}

    public static boolean isAvailable() {
        return available;
    }


    public static void register() {
        if (!Loader.isModLoaded("NotEnoughItems")) return;
        try {
            Class<?> manager = Class.forName("codechicken.nei.guihook.GuiContainerManager");
            Class<?> handlerInterface = Class.forName("codechicken.nei.guihook.IContainerObjectHandler");
            Object handler = Proxy.newProxyInstance(
                NEICompat.class.getClassLoader(),
                new Class<?>[] { handlerInterface },
                new Handler());
            manager.getMethod("addObjectHandler", handlerInterface)
                .invoke(null, handler);
            available = true;
            System.out.println("[simpleterminal] NEI object handler registered");
        } catch (Throwable t) {
            System.out.println("[simpleterminal] NEI integration unavailable: " + t);
        }
    }

    private static final class Handler implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if ("toString".equals(name)) return "SimpleTerminalNEIHandler";
            if ("hashCode".equals(name)) return System.identityHashCode(proxy);
            if ("equals".equals(name)) return proxy == args[0];
            if ("getStackUnderMouse".equals(name)) {
                if (args != null && args.length >= 3 && args[0] instanceof GuiSimpleTerminal) {
                    return ((GuiSimpleTerminal) args[0]).getHoveredStack((Integer) args[1], (Integer) args[2]);
                }
                return null;
            }
            if ("objectUnderMouse".equals(name)) {
                if (args != null && args.length >= 3 && args[0] instanceof GuiSimpleTerminal) {
                    ItemStack stack = ((GuiSimpleTerminal) args[0])
                        .getHoveredStack((Integer) args[1], (Integer) args[2]);
                    return stack != null;
                }
                return false;
            }
            if ("shouldShowTooltip".equals(name)) {
                return true;
            }
            return null;
        }
    }
}


