package com.aliahmed.stones;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every block a meteor changes is written (old + new state) to stones_meteor_log.txt in the world folder.
 * The last column marks the crater of the meteor that carries the stone (kept by /reoipce, removed by /reoipce all).
 * /reoipce replays that log backwards and puts the original blocks back, a few hundred per tick.
 * A block is only restored if it still is the meteor block, so anything built there since is left alone.
 */
final class MeteorCleanup {
    private static final String FILE = "stones_meteor_log.txt";
    private static final int PER_TICK = 800;

    private static final Map<String, BlockState> STATES = new HashMap<>();
    private static List<String> queue;
    private static int next;
    private static CommandSourceStack notify;

    private MeteorCleanup() { }

    private static String encode(BlockState st) {
        return BlockState.CODEC.encodeStart(JsonOps.INSTANCE, st).result().map(JsonElement::toString).orElse(null);
    }

    private static BlockState decode(String json) {
        return STATES.computeIfAbsent(json,
                j -> BlockState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(j)).result().orElse(null));
    }

    static void log(StringBuilder out, ServerLevel level, BlockPos pos, BlockState old, BlockState now, boolean stoneCrater) {
        String o = encode(old), n = encode(now);
        if (o == null || n == null) return;
        out.append(level.dimension()).append('\t')
           .append(pos.getX()).append('\t').append(pos.getY()).append('\t').append(pos.getZ()).append('\t')
           .append(o).append('\t').append(n).append('\t').append(stoneCrater ? '1' : '0').append('\n');
    }

    static void save(MinecraftServer server, StringBuilder out) {
        if (out.length() == 0) return;
        try {
            Path file = server.getWorldPath(LevelResource.ROOT).resolve(FILE);
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("[stones] could not write the meteor log: " + e);
        }
    }

    private static boolean isStone(String line) {
        return line.endsWith("\t1");
    }

    /** @return number of blocks queued, 0 if there is nothing to clean, -1 if a cleanup is already running. */
    static int start(MinecraftServer server, CommandSourceStack source, boolean includeStone) {
        if (queue != null) return -1;
        try {
            Path file = server.getWorldPath(LevelResource.ROOT).resolve(FILE);
            if (!Files.exists(file)) return 0;
            List<String> run = new ArrayList<>(), keep = new ArrayList<>();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!includeStone && isStone(line)) keep.add(line); else run.add(line);
            }
            if (keep.isEmpty()) Files.deleteIfExists(file);
            else Files.write(file, keep, StandardCharsets.UTF_8);   // the stone crater stays
            if (run.isEmpty()) return 0;
            queue = run;
            next = run.size() - 1;
            notify = source;
            return run.size();
        } catch (IOException e) {
            System.err.println("[stones] could not read the meteor log: " + e);
            return 0;
        }
    }

    static void tick(MinecraftServer server) {
        if (queue == null) return;
        Map<String, ServerLevel> levels = new HashMap<>();
        for (ServerLevel w : server.getAllLevels()) levels.put(w.dimension().toString(), w);

        for (int n = 0; n < PER_TICK && next >= 0; n++) {
            String[] f = queue.get(next--).split("\t");
            if (f.length < 6) continue;
            try {
                ServerLevel w = levels.get(f[0]);
                BlockState old = decode(f[4]), now = decode(f[5]);
                if (w == null || old == null || now == null) continue;
                BlockPos pos = new BlockPos(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]));
                if (w.getBlockState(pos).getBlock() == now.getBlock()) w.setBlockAndUpdate(pos, old);
            } catch (RuntimeException ignored) {
                // a bad line must never stop the cleanup
            }
        }
        if (next < 0) {
            CommandSourceStack src = notify;
            queue = null;
            notify = null;
            STATES.clear();
            if (src != null) src.sendSuccess(() -> Component.literal("تمت إزالة النيازك."), false);
        }
    }
}
