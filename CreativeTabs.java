package com.aliahmed.stones;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.ItemLike;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Puts the stones into the Creative menu (Tools & Utilities tab).
 * Fabric API renamed its creative-tab event between Minecraft versions, so the class is looked up by name
 * instead of being imported - the mod compiles and runs on every version and uses whichever one exists.
 */
final class CreativeTabs {
    private static final String[][] EVENTS = {
            {"net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents", "modifyEntriesEvent"},
            {"net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents", "modifyOutputEvent"},
            {"net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents", "modifyEntriesEvent"},
    };

    private CreativeTabs() { }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void register() {
        for (String[] candidate : EVENTS) {
            try {
                Class<?> cls = Class.forName(candidate[0]);
                Object event = cls.getMethod(candidate[1], ResourceKey.class)
                        .invoke(null, CreativeModeTabs.TOOLS_AND_UTILITIES);

                Class<?> listener = null;
                for (Class<?> nested : cls.getDeclaredClasses()) {
                    if (nested.isInterface() && nested.getSimpleName().startsWith("Modify")) {
                        listener = nested;
                        break;
                    }
                }
                if (listener == null) continue;

                Object proxy = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener},
                        (self, method, args) -> {
                            if (method.getDeclaringClass() == Object.class) {
                                return switch (method.getName()) {
                                    case "hashCode" -> System.identityHashCode(self);
                                    case "equals" -> self == args[0];
                                    default -> "StonesCreativeTabs";
                                };
                            }
                            if (args != null && args.length == 1 && args[0] != null) addAll(args[0]);
                            return null;
                        });
                ((Event) event).register(proxy);
                return;
            } catch (ClassNotFoundException ignored) {
                // not this Fabric API version - try the next name
            } catch (Throwable t) {
                System.err.println("[stones] creative tab hook " + candidate[1] + " failed: " + t);
            }
        }
        System.err.println("[stones] could not add the stones to the Creative menu (use /give stones:red_stone etc.)");
    }

    private static void addAll(Object entries) throws Exception {
        if (entries instanceof CreativeModeTab.Output out) {
            for (StoneItem s : ModItems.ALL) out.accept(s);
            return;
        }
        for (String name : new String[]{"accept", "add"}) {
            try {
                Method m = entries.getClass().getMethod(name, ItemLike.class);
                for (StoneItem s : ModItems.ALL) m.invoke(entries, s);
                return;
            } catch (NoSuchMethodException ignored) { }
        }
    }
}
