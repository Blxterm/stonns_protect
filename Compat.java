package com.aliahmed.stones;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;

import java.util.function.Predicate;

/** Minecraft 1.21.11 and newer (incl. 26.x): Identifier + permission checks. */
public final class Compat {
    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(StonesMod.MOD_ID, path);
    }

    private static final Identifier REACH_ID = id("blue_reach");

    private Compat() { }

    public static ResourceKey<Item> itemKey(String path) {
        return ResourceKey.create(Registries.ITEM, id(path));
    }

    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
        return new CustomPacketPayload.Type<>(id(path));
    }

    public static AttributeModifier reachModifier(double amount) {
        return new AttributeModifier(REACH_ID, amount, AttributeModifier.Operation.ADD_VALUE);
    }

    public static void removeReach(AttributeInstance inst) {
        inst.removeModifier(REACH_ID);
    }

    /** Who may see/use the op-only commands. */
    public static Predicate<CommandSourceStack> gamemaster() {
        return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
    }
}
