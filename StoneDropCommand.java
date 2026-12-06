package com.aliahmed.stones;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.List;

public class StoneDropCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("stone-drop")
                .requires(Compat.gamemaster())
                .then(Commands.argument("stone", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                List.of("red", "yellow", "green", "black", "blue", "purple"), b))
                        .then(Commands.argument("meteors", IntegerArgumentType.integer(1, 64))
                                .then(Commands.argument("waves", IntegerArgumentType.integer(1, 15))
                                        .then(Commands.argument("stoneWave", StringArgumentType.word())
                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                                        List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15",
                                                                "random1-3", "random3-6"), b))
                                                .executes(ctx -> {
                                                    CommandSourceStack src = ctx.getSource();
                                                    StoneItem stone = ModItems.find(StringArgumentType.getString(ctx, "stone"));
                                                    if (stone == null) {
                                                        src.sendFailure(Component.literal("حجر غير معروف."));
                                                        return 0;
                                                    }
                                                    int meteors = IntegerArgumentType.getInteger(ctx, "meteors");
                                                    int waves = IntegerArgumentType.getInteger(ctx, "waves");
                                                    String waveText = StringArgumentType.getString(ctx, "stoneWave");
                                                    int stoneWave = MeteorEvent.chooseStoneWave(waveText, new java.util.Random(), waves);
                                                    if (stoneWave < 1) {
                                                        src.sendFailure(Component.literal(
                                                                "موجة الحجر لازم تكون من 1 إلى " + waves
                                                                        + " أو random1-3 أو random3-6."));
                                                        return 0;
                                                    }
                                                    if (!MeteorEvent.start(src.getServer(), stone, meteors, waves, stoneWave)) {
                                                        src.sendFailure(Component.literal("في حدث نيازك شغال حالياً."));
                                                        return 0;
                                                    }
                                                    src.sendSuccess(() -> Component.literal("بدأت زخة النيازك."), false);
                                                    return 1;
                                                }))))));

        // removes the meteors that fell (all craters except the one carrying the stone); "all" removes that one too
        dispatcher.register(Commands.literal("reoipce")
                .requires(Compat.gamemaster())
                .executes(ctx -> cleanup(ctx.getSource(), false))
                .then(Commands.literal("all").executes(ctx -> cleanup(ctx.getSource(), true))));

        dispatcher.register(Commands.literal("fake-drop")
                .requires(Compat.gamemaster())
                .then(Commands.argument("waves", IntegerArgumentType.integer(1, 15))
                        .then(Commands.argument("meteors", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> {
                                    CommandSourceStack src = ctx.getSource();
                                    int waves = IntegerArgumentType.getInteger(ctx, "waves");
                                    int meteors = IntegerArgumentType.getInteger(ctx, "meteors");
                                    if (!MeteorEvent.startFake(src.getServer(), meteors, waves)) {
                                        src.sendFailure(Component.literal("في حدث نيازك شغال حالياً."));
                                        return 0;
                                    }
                                    src.sendSuccess(() -> Component.literal("بدأت زخة النيازك."), false);
                                    return 1;
                                }))));
    }


    private static int cleanup(CommandSourceStack src, boolean includeStone) {
        int queued = MeteorCleanup.start(src.getServer(), src, includeStone);
        if (queued < 0) {
            src.sendFailure(Component.literal("جاري إزالة النيازك حالياً."));
            return 0;
        }
        if (queued == 0) {
            src.sendFailure(Component.literal("ما في نيازك لإزالتها."));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("جاري إزالة النيازك..."), false);
        return 1;
    }
}
