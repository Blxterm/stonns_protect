package com.aliahmed.stones;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** /nightvision - anyone can use it; gives the sender Night Vision that never runs out. */
final class NightVisionCommand {
    private NightVisionCommand() { }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("nightvision").executes(ctx -> {
            CommandSourceStack src = ctx.getSource();
            ServerPlayer p = src.getPlayer();
            if (p == null) {
                src.sendFailure(Component.literal("هذا الأمر للاعبين فقط."));
                return 0;
            }
            // duration -1 = infinite
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, false, false, true));
            src.sendSuccess(() -> Component.literal("تم تفعيل الرؤية الليلية."), false);
            return 1;
        }));
    }
}
