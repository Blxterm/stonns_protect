package com.aliahmed.stones;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class MeteorEvent {
    private static final int COUNTDOWN = 5 * 20;
    private static final int WAVE_GAP = 30 * 20;
    private static final int TRAVEL = 60;

    private static MeteorEvent current;

    private final MinecraftServer server;
    private final ServerLevel level;
    private final StoneItem stone;
    private final Random rnd = new Random();
    private final int waves;
    private final int meteorsPerPlayer;
    private final int stoneWave;
    private final boolean fake;
    private final List<Meteor> meteors = new ArrayList<>();
    /** Meteors waiting for their moment: every player's meteors fall one after another, 2-4 s apart. */
    private record Pending(int at, java.util.UUID player, boolean stone) { }
    private final List<Pending> pending = new ArrayList<>();
    private final int duration;
    private int tick = 0;
    private boolean stoneDone = false;
    private int announceLeft = 0;
    private int nextAnnounce = 0;
    private Component announceText;
    private Component announceSub;

    private MeteorEvent(MinecraftServer server, StoneItem stone, int meteorsPerPlayer,
                        int waves, int stoneWave, boolean fake) {
        this.server = server;
        this.level = server.overworld();
        this.stone = stone;
        this.meteorsPerPlayer = meteorsPerPlayer;
        this.waves = waves;
        this.stoneWave = stoneWave;
        this.fake = fake;
        this.duration = COUNTDOWN + (waves - 1) * WAVE_GAP + meteorsPerPlayer * 80 + 80 + TRAVEL + 40;
    }

    public static boolean start(MinecraftServer server, StoneItem stone, int meteorsPerPlayer,
                                int waves, int stoneWave) {
        if (current != null) return false;
        current = new MeteorEvent(server, stone, meteorsPerPlayer, waves, stoneWave, false);
        current.begin();
        return true;
    }

    public static boolean startFake(MinecraftServer server, int meteorsPerPlayer, int waves) {
        if (current != null) return false;
        current = new MeteorEvent(server, null, meteorsPerPlayer, waves, -1, true);
        current.begin();
        return true;
    }

    /** Returns the wave the stone falls in, or -1 if the value is invalid. */
    public static int chooseStoneWave(String value, Random random, int waves) {
        String v = value.toLowerCase();
        if (v.equals("random1-3")) {
            return randomBetween(1, Math.min(3, waves), random);
        }
        if (v.equals("random3-6")) {
            return randomBetween(Math.min(3, waves), Math.min(6, waves), random);
        }
        try {
            int n = Integer.parseInt(v);
            return (n >= 1 && n <= waves) ? n : -1;   // exactly the wave you typed, never silently changed
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static int randomBetween(int min, int max, Random random) {
        if (max <= min) return min;
        return min + random.nextInt(max - min + 1);
    }

    public static void tickCurrent() {
        if (current != null && current.tick()) {
            current.finish();
            current = null;
        }
    }

    public static void syncJoin(ServerPlayer p) {
        if (current != null) sendSky(p, true);
    }

    static void sendSky(ServerPlayer p, boolean on) {
        if (ServerPlayNetworking.canSend(p, SkyPayload.TYPE)) {
            ServerPlayNetworking.send(p, new SkyPayload(on));
        }
    }

    private void begin() {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendSky(p, true);
        String message = "☄ بدأت زخة النيازك";
        server.getPlayerList().broadcastSystemMessage(Component.literal(message), false);
    }

    private boolean tick() {
        for (int k = 0; k < waves; k++) {
            int spawnTick = COUNTDOWN + k * WAVE_GAP;
            int left = spawnTick - tick;
            if (left > 0 && left <= COUNTDOWN && left % 20 == 0) {
                server.getPlayerList().broadcastSystemMessage(
                        Component.literal("☄ الموجة " + (k + 1) + " بعد " + (left / 20) + "...")
                                .withStyle(ChatFormatting.AQUA), true);
            }
            if (tick == spawnTick) spawnWave(k + 1);
        }
        launchDue();
        meteors.removeIf(Meteor::tick);

        if (announceLeft > 0 && tick >= nextAnnounce) {
            for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
                pl.connection.send(new ClientboundSetTitlesAnimationPacket(0, 30, 10));
                pl.connection.send(new ClientboundSetSubtitleTextPacket(announceSub));
                pl.connection.send(new ClientboundSetTitleTextPacket(announceText));
            }
            announceLeft--;
            nextAnnounce = tick + 20;
        }
        tick++;
        return tick >= duration;
    }

    private void finish() {
        for (Meteor mt : meteors) mt.release();
        meteors.clear();
        pending.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendSky(p, false);
        server.getPlayerList().broadcastSystemMessage(
                Component.literal("☄ انتهت زخة النيازك."), false);
    }

    private void spawnWave(int waveNumber) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return;

        boolean stoneNow = !fake && !stoneDone && waveNumber == stoneWave;
        int stonePlayer = stoneNow ? rnd.nextInt(players.size()) : -1;
        int stoneSlot = stoneNow ? rnd.nextInt(meteorsPerPlayer) : -1;
        if (stoneNow) stoneDone = true;

        // The requested count is per player. A player's meteors fall one after another, 2-4 seconds apart,
        // and the players start at slightly different moments, so nothing lands all at once.
        for (int pi = 0; pi < players.size(); pi++) {
            int at = tick + rnd.nextInt(81);
            for (int i = 0; i < meteorsPerPlayer; i++) {
                pending.add(new Pending(at, players.get(pi).getUUID(), pi == stonePlayer && i == stoneSlot));
                at += 40 + rnd.nextInt(41);
            }
        }
    }

    private void launchDue() {
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending pd = it.next();
            if (pd.at() > tick) continue;
            it.remove();

            ServerPlayer p = server.getPlayerList().getPlayer(pd.player());
            if (p == null && pd.stone() && !level.players().isEmpty()) p = level.players().get(0);
            if (p == null) continue;

            BlockPos target = pd.stone() ? pickFar() : pickTarget(p);
            if (target == null && pd.stone()) target = pickNear(p);
            if (target == null) continue;

            meteors.add(new Meteor(target, pd.stone()));
            if (pd.stone()) {
                announceText = Component.literal("☄ نيزك فيه " + stone.displayName + "!").withStyle(stone.color);
                announceSub = Component.literal("X: " + target.getX() + "   Y: " + target.getY()
                        + "   Z: " + target.getZ()).withStyle(ChatFormatting.YELLOW);
                announceLeft = 3;
                nextAnnounce = tick;
            }
        }
    }

    /**
     * Random spot whose nearest player is 800-1300 blocks away (relaxed to "at least 800" if the players are
     * spread out so much that no such spot exists). Prefers dry land.
     */
    private BlockPos pickFar() {
        List<ServerPlayer> all = server.getPlayerList().getPlayers();
        if (all.isEmpty()) return null;
        BlockPos fallback = null;
        for (double maxNearest : new double[]{1300, 3000}) {
            int loads = 0;
            for (int attempt = 0; attempt < 400 && loads < 10; attempt++) {
                ServerPlayer base = all.get(rnd.nextInt(all.size()));
                double a = rnd.nextDouble() * Math.PI * 2;
                double d = 800 + rnd.nextDouble() * (maxNearest - 800);
                int x = (int) (base.getX() + Math.cos(a) * d);
                int z = (int) (base.getZ() + Math.sin(a) * d);
                double nearest = Double.MAX_VALUE;
                for (ServerPlayer o : all) nearest = Math.min(nearest, Math.hypot(o.getX() - x, o.getZ() - z));
                if (nearest < 800 || nearest > maxNearest) continue;
                if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 64, z))) continue;
                loads++;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z); // loads that chunk
                BlockPos pos = new BlockPos(x, y, z);
                if (level.getBlockState(pos.below()).getFluidState().isEmpty()) return pos;   // not water/lava
                if (fallback == null) fallback = pos;
            }
            if (fallback != null) return fallback;
        }
        return null;
    }

    private BlockPos pickNear(ServerPlayer p) {
        int x = p.getBlockX() + 8, z = p.getBlockZ();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y, z);
    }

    private static boolean isBuilt(BlockState st) {
        return st.is(BlockTags.PLANKS) || st.is(BlockTags.STAIRS) || st.is(BlockTags.SLABS)
                || st.is(BlockTags.WOOL) || st.is(Blocks.GLASS) || st.is(Blocks.BRICKS) || st.is(Blocks.STONE_BRICKS);
    }

    /** About half the meteors look for a roof/building near the player, the rest hit random ground. */
    private BlockPos pickTarget(ServerPlayer p) {
        boolean wantHouse = rnd.nextInt(100) < 55;
        BlockPos fallback = null;
        for (int attempt = 0; attempt < (wantHouse ? 40 : 8); attempt++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double d = wantHouse ? 10 + rnd.nextDouble() * 50 : 18 + rnd.nextDouble() * 32;
            int x = (int) (p.getX() + Math.cos(a) * d);
            int z = (int) (p.getZ() + Math.sin(a) * d);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (!wantHouse) return pos;
            if (isBuilt(level.getBlockState(pos.below()))) return pos;
            if (fallback == null) fallback = pos;
        }
        return fallback;
    }

    private class Meteor {
        private Vec3 pos;
        private final Vec3 step;
        private final BlockPos target;
        private final boolean hasStone;
        private final List<BlockState> body = new ArrayList<>();
        private int age = 0;

        Meteor(BlockPos target, boolean hasStone) {
            this.target = target;
            this.hasStone = hasStone;
            Vec3 end = Vec3.atBottomCenterOf(target);
            Vec3 start = end.add(-26 + rnd.nextDouble() * 10, 92, -18 + rnd.nextDouble() * 10);
            this.pos = start;
            this.step = end.subtract(start).scale(1.0 / TRAVEL);

            body.add(Blocks.MAGMA_BLOCK.defaultBlockState());
            body.add(Blocks.OBSIDIAN.defaultBlockState());
            body.add(Blocks.CRYING_OBSIDIAN.defaultBlockState());
            body.add(Blocks.COAL_BLOCK.defaultBlockState());
            if (hasStone) body.add(Blocks.DIAMOND_BLOCK.defaultBlockState());
            if (hasStone) setForced(true);
        }

        private boolean forced = false;

        /** The stone lands far from every player, so its chunks must be kept loaded until it hits. */
        private void setForced(boolean on) {
            if (forced == on) return;
            forced = on;
            int x0 = (target.getX() - 7) >> 4, x1 = (target.getX() + 7) >> 4;
            int z0 = (target.getZ() - 7) >> 4, z1 = (target.getZ() + 7) >> 4;
            for (int cx = x0; cx <= x1; cx++) {
                for (int cz = z0; cz <= z1; cz++) level.setChunkForced(cx, cz, on);
            }
        }

        void release() { setForced(false); }

        boolean tick() {
            pos = pos.add(step);
            age++;

            // Layered fire, smoke, lava and block debris make a rounded meteor with a long trail.
            level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 60, 2.0, 2.0, 2.0, 0.05);
            level.sendParticles(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 16, 1.7, 1.7, 1.7, 0.0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x - step.x * 3, pos.y - step.y * 3,
                    pos.z - step.z * 3, 30, 1.5, 1.5, 1.5, 0.03);
            for (BlockState st : body) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), pos.x, pos.y, pos.z,
                        16, 1.5, 1.5, 1.5, 0.06);
            }
            if (hasStone) {
                level.sendParticles(stone.dust(3.0f), pos.x, pos.y, pos.z, 50, 2.2, 2.2, 2.2, 0.03);
                level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 10, 1.0, 1.0, 1.0, 0.01);
            }

            if (age >= TRAVEL) {
                land();
                return true;
            }
            return false;
        }

        private int surfaceY(int x, int z) {
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        }

        private BlockState melt(double dist) {
            int r = rnd.nextInt(100);
            if (dist < 2.2) return r < 40 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                    : r < 85 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState();
            return r < 55 ? Blocks.OBSIDIAN.defaultBlockState()
                    : r < 75 ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                    : r < 90 ? Blocks.COAL_BLOCK.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();
        }

        private BlockState pile() {
            int r = rnd.nextInt(100);
            return r < 55 ? Blocks.OBSIDIAN.defaultBlockState()
                    : r < 75 ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                    : r < 90 ? Blocks.COAL_BLOCK.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();
        }

        /** Sets a block and writes old/new state to the meteor log so /reoipce can undo it. */
        private void put(StringBuilder log, BlockPos pos, BlockState now) {
            BlockState old = level.getBlockState(pos);
            if (old == now) return;
            MeteorCleanup.log(log, level, pos, old, now, hasStone);
            level.setBlockAndUpdate(pos, now);
        }

        private void land() {
            final int R = 5;
            StringBuilder log = new StringBuilder();
            int gx = target.getX(), gz = target.getZ();
            int gy = surfaceY(gx, gz);
            BlockPos c = new BlockPos(gx, gy, gz);

            level.explode(null, gx + 0.5, gy + 0.5, gz + 0.5, 6.0f, Level.ExplosionInteraction.NONE);

            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    double dist = Math.sqrt(dx * dx + dz * dz);
                    if (dist > R + rnd.nextDouble() * 0.8 - 0.4) continue; // ragged edge
                    int x = gx + dx, z = gz + dz;
                    if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
                    int y = surfaceY(x, z);
                    BlockPos top = new BlockPos(x, y - 1, z);
                    BlockState cur = level.getBlockState(top);
                    // the impact melts whatever is on top (ground or a roof) into meteor rock; chests etc. are spared
                    if (!cur.isAir() && cur.getFluidState().isEmpty() && cur.getDestroySpeed(level, top) >= 0
                            && level.getBlockEntity(top) == null) {
                        put(log, top, melt(dist));
                    }
                    // rubble piled around the crater
                    if (dist > 1.5 && rnd.nextInt(100) < 70) {
                        int h = 1 + (dist < 3.5 ? rnd.nextInt(3) : rnd.nextInt(2));
                        for (int i = 0; i < h; i++) put(log, new BlockPos(x, y + i, z), pile());
                        if (rnd.nextInt(100) < 45) put(log, new BlockPos(x, y + h, z), Blocks.FIRE.defaultBlockState());
                    }
                }
            }

            put(log, c, Blocks.MAGMA_BLOCK.defaultBlockState());
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, gx + 0.5, gy + 1.0, gz + 0.5, 3, 2.0, 0.5, 2.0, 0);

            if (hasStone) {
                put(log, c.above(), Blocks.DIAMOND_BLOCK.defaultBlockState());
                level.sendParticles(stone.dust(2.6f), gx + 0.5, gy + 1.3, gz + 0.5,
                        100, 2.3, 0.8, 2.3, 0.08);
                ItemEntity item = new ItemEntity(level, gx + 0.5, gy + 2.6, gz + 0.5, new ItemStack(stone));
                item.setDeltaMovement(Vec3.ZERO);
                item.setGlowingTag(true);
                item.setUnlimitedLifetime();
                level.addFreshEntity(item);
            } else {
                put(log, c.above(), Blocks.FIRE.defaultBlockState());
            }
            MeteorCleanup.save(server, log);
            release();
        }
    }
}
