package com.aliahmed.stones;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;

public class StonesMod implements ModInitializer {
    public static final String MOD_ID = "stones";

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(SkyPayload.TYPE, SkyPayload.CODEC);
        ModItems.init();

        // all stones (and the Master Of stones) are available in the Creative inventory
        CreativeTabs.register();

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
            StoneDropCommand.register(dispatcher);
            NightVisionCommand.register(dispatcher);
            ProtectionCommand.register(dispatcher);
        });

        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (world.isClientSide() || !(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) return InteractionResult.PASS;
            return ProtectionManager.isBlocked(serverPlayer.getServer(), serverPlayer, pos, ProtectionManager.BREAK)
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                        || !ProtectionManager.isBlocked(serverPlayer.getServer(), serverPlayer, pos, ProtectionManager.BREAK));

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide() || !(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            String action = stack.getItem() instanceof BlockItem ? ProtectionManager.PLACE : ProtectionManager.INTERACT;
            return ProtectionManager.isBlocked(serverPlayer.getServer(), serverPlayer, hitResult.getBlockPos(), action, stack.getItem())
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClientSide() || !(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            String action = stack.getItem() instanceof BlockItem ? ProtectionManager.PLACE : ProtectionManager.USE;
            return ProtectionManager.isBlocked(serverPlayer.getServer(), serverPlayer, player.blockPosition(), action, stack.getItem())
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                if (ProtectionManager.isBlocked(serverPlayer.getServer(), serverPlayer, entity.blockPosition(), ProtectionManager.ATTACK)) return InteractionResult.FAIL;
                if (entity instanceof LivingEntity target && StoneManager.carries(player, ModItems.PURPLE)) {
                    int duration = 15 * 20;
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, duration, 0, false, true, true));
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, duration, 1, false, true, true));
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, duration, 1, false, true, true));
                }
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            StoneManager.tick(server);
            MeteorEvent.tickCurrent();
            MeteorCleanup.tick(server);
        });

        // Mod is mandatory: a client without it cannot receive our channel -> refused
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!ServerPlayNetworking.canSend(handler.player, SkyPayload.TYPE)) {
                handler.disconnect(Component.literal(
                        "لازم تنزل مود Stones عشان تدخل السيرفر. اطلب الملف من صاحب السيرفر وحطه في مجلد mods (Fabric + Fabric API لنفس إصدار ماينكرافت)."));
                return;
            }
            MeteorEvent.syncJoin(handler.player);
        });
    }
}
