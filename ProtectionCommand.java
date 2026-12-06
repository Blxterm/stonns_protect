package com.aliahmed.stones;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** OP-only commands for cuboid protection, rules and trusted players. */
final class ProtectionCommand {
    private ProtectionCommand() { }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var op = Commands.literal("protect").requires(Compat.gamemaster())
                .then(Commands.argument("x1", IntegerArgumentType.integer())
                .then(Commands.argument("y1", IntegerArgumentType.integer())
                .then(Commands.argument("z1", IntegerArgumentType.integer())
                .then(Commands.argument("x2", IntegerArgumentType.integer())
                .then(Commands.argument("y2", IntegerArgumentType.integer())
                .then(Commands.argument("z2", IntegerArgumentType.integer())
                .then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayer();
                    if (player == null) return fail(ctx.getSource(), "هذا الأمر يحتاج لاعباً لتسجيل مالك المكان.");
                    BlockPos a = new BlockPos(IntegerArgumentType.getInteger(ctx, "x1"), IntegerArgumentType.getInteger(ctx, "y1"), IntegerArgumentType.getInteger(ctx, "z1"));
                    BlockPos b = new BlockPos(IntegerArgumentType.getInteger(ctx, "x2"), IntegerArgumentType.getInteger(ctx, "y2"), IntegerArgumentType.getInteger(ctx, "z2"));
                    String name = StringArgumentType.getString(ctx, "name");
                    ProtectionManager.create(ctx.getSource().getServer(), player, a, b, name);
                    ctx.getSource().sendSuccess(() -> Component.literal("تم إنشاء المكان " + name + " وتسجيله باسم " + player.getGameProfile().name() + "."), true);
                    return 1;
                }))))))));
        dispatcher.register(op);

        dispatcher.register(Commands.literal("setrulest").requires(Compat.gamemaster())
                .then(Commands.argument("name", StringArgumentType.word()).suggests((c, b) -> suggestRegions(c.getSource(), b))
                .then(Commands.argument("job", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(ProtectionManager.ACTIONS, b))
                .then(Commands.argument("permission", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Lists.ALLOW_DENY, b))
                .executes(ctx -> {
                    String permission = StringArgumentType.getString(ctx, "permission");
                    if (!permission.equalsIgnoreCase("allow") && !permission.equalsIgnoreCase("deny")) return fail(ctx.getSource(), "استخدم allow أو deny.");
                    String job = StringArgumentType.getString(ctx, "job").toLowerCase();
                    if (!ProtectionManager.ACTIONS.contains(job)) return fail(ctx.getSource(), "وظيفة غير معروفة. المتاح: " + ProtectionManager.actionsText());
                    String name = StringArgumentType.getString(ctx, "name");
                    if (!ProtectionManager.setRule(ctx.getSource().getServer(), name, job, permission.equalsIgnoreCase("allow"))) return fail(ctx.getSource(), "المكان غير موجود.");
                    ctx.getSource().sendSuccess(() -> Component.literal("تم ضبط " + job + " في " + name + " على " + permission + "."), true);
                    return 1;
                })))));

        registerTrust(dispatcher, "add-trust", true);
        registerTrust(dispatcher, "remove-trust", false);
    }

    private static void registerTrust(CommandDispatcher<CommandSourceStack> d, String command, boolean add) {
        d.register(Commands.literal(command).requires(Compat.gamemaster())
                .then(Commands.argument("name", StringArgumentType.word()).suggests((c, b) -> suggestRegions(c.getSource(), b))
                .then(Commands.argument("player", StringArgumentType.word()).executes(ctx -> {
                    String region = StringArgumentType.getString(ctx, "name");
                    String player = StringArgumentType.getString(ctx, "player");
                    boolean ok = add ? ProtectionManager.addTrust(ctx.getSource().getServer(), region, player)
                            : ProtectionManager.removeTrust(ctx.getSource().getServer(), region, player);
                    if (!ok) return fail(ctx.getSource(), add ? "المكان غير موجود." : "المكان أو الموثوق غير موجود.");
                    ctx.getSource().sendSuccess(() -> Component.literal(add ? "تمت إضافة الموثوق " + player + "." : "تم حذف الموثوق " + player + "."), true);
                    return 1;
                }))));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestRegions(CommandSourceStack source, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(ProtectionManager.names(source.getServer()), builder);
    }

    private static int fail(CommandSourceStack source, String text) { source.sendFailure(Component.literal(text)); return 0; }

    private static final class Lists {
        static final java.util.List<String> ALLOW_DENY = java.util.List.of("allow", "deny");
    }
}
