package com.aliahmed.stones;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class StoneManager {
    private static final AttributeModifier BLUE_REACH = Compat.reachModifier(3.0);
    private static final DustParticleOptions RED_MARKER = new DustParticleOptions(0xFF0000, 1.6f);

    // mixed colours for the Master's rising dots
    private static final int[] RAINBOW = {0xFF2020, 0xFFD900, 0x20FF40, 0x3380FF, 0x000000, 0xB020FF, 0xFF36D7};
    // The Master Of stones: ONE colour at a time, changing every second (team/name colour + ground hitbox)
    private static final String[] MASTER_TEAM_COLORS = {"red", "yellow", "green", "black", "blue", "light_purple"};
    private static final int[] MASTER_RGB = {0xFF2020, 0xFFD900, 0x20FF40, 0x000000, 0x3380FF, 0xB020FF};
    private static int masterIdx = -1;

    /** Only stones in the main inventory (slots 9-35) count: hands and hotbar do nothing. */
    private static final int INV_FIRST = 9, INV_END = 36;

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 5 != 0) return;
        ServerScoreboard sb = server.getScoreboard();

        int mIdx = (int) ((server.getTickCount() / 20) % MASTER_RGB.length);
        if (mIdx != masterIdx) {
            teamFor(server, ModItems.MASTER);
            masterIdx = mIdx;
            run(server, "team modify stone_" + ModItems.MASTER.id + " color " + MASTER_TEAM_COLORS[mIdx]);
        }

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Set<StoneItem> held = new HashSet<>();
            Inventory inv = p.getInventory();
            for (int i = INV_FIRST; i < INV_END; i++) {
                ItemStack st = inv.getItem(i);
                if (st.getItem() instanceof StoneItem s) held.add(s);
            }

            Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Integer> desired = new HashMap<>();
            for (StoneItem s : ModItems.ALL) {
                if (!held.contains(s)) continue;
                if (s != ModItems.PURPLE) {
                    desired.merge(s.effect, s.amplifier, Math::max);
                }
                if (s == ModItems.MASTER) {
                    desired.merge(net.minecraft.world.effect.MobEffects.REGENERATION, 0, Math::max);
                    desired.merge(net.minecraft.world.effect.MobEffects.STRENGTH, 2, Math::max);
                }
                if (s == ModItems.MASTER) {
                    for (StoneItem other : ModItems.ALL) {
                        if (other != ModItems.MASTER && other != ModItems.PURPLE) {
                            desired.merge(other.effect, other.amplifier, Math::max);
                        }
                    }
                }
            }

            for (Map.Entry<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Integer> e : desired.entrySet()) {
                give(p, e.getKey(), e.getValue());
            }
            Set<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> managed = new HashSet<>();
            for (StoneItem s : ModItems.ALL) managed.add(s.effect);
            managed.add(net.minecraft.world.effect.MobEffects.REGENERATION);
            managed.add(net.minecraft.world.effect.MobEffects.STRENGTH);
            for (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect : managed) {
                if (!desired.containsKey(effect)) removeAnyOurInfinite(p, effect);
            }

            StoneItem active = activeStone(p);
            AttributeInstance reach = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
            if (reach != null) {
                if (held.contains(ModItems.BLUE) || held.contains(ModItems.MASTER)) {
                    reach.addOrUpdateTransientModifier(BLUE_REACH);
                } else {
                    Compat.removeReach(reach);
                }
            }

            Team curTeam = p.getTeam();
            if (active != null) {
                PlayerTeam team = teamFor(server, active);
                if (curTeam != team) sb.addPlayerToTeam(p.getScoreboardName(), team);
                p.setGlowingTag(true); // vanilla outline is visible through blocks and uses the team colour

                if (p.level() instanceof ServerLevel w) {
                    // in the inventory: much fewer particles than on the ground
                    if (active == ModItems.MASTER) {
                        for (int i = 0; i < 3; i++) {
                            int c = RAINBOW[ThreadLocalRandom.current().nextInt(RAINBOW.length)];
                            w.sendParticles(new DustParticleOptions(c, 0.8f), p.getX(), p.getY() + 1.0, p.getZ(), 1, 0.35, 0.7, 0.35, 0.0);
                        }
                    } else {
                        w.sendParticles(active.dust(0.8f), p.getX(), p.getY() + 1.0, p.getZ(), 3, 0.35, 0.7, 0.35, 0.0);
                    }
                    w.sendParticles(RED_MARKER, p.getX(), p.getY() + p.getBbHeight() + 0.7, p.getZ(), 2, 0.05, 0.1, 0.05, 0.0);
                }
            } else {
                p.setGlowingTag(false);
                if (curTeam instanceof PlayerTeam t && t.getName().startsWith("stone_")) {
                    sb.removePlayerFromTeam(p.getScoreboardName(), t);
                }
            }
        }

        for (ServerLevel w : server.getAllLevels()) {
            for (ItemEntity item : w.getEntities(EntityTypeTest.forClass(ItemEntity.class), e -> e.getItem().getItem() instanceof StoneItem && e.onGround())) {
                StoneItem st = (StoneItem) item.getItem().getItem();
                PlayerTeam t = teamFor(server, st);
                if (item.getTeam() != t) sb.addPlayerToTeam(item.getStringUUID(), t); // outline in the stone's colour
                item.setGlowingTag(true);
                groundFx(w, item, st);
            }
        }
    }

    /** Square colour dots rising around the stone + a thin coloured box around its hitbox. */
    private static void groundFx(ServerLevel w, ItemEntity item, StoneItem st) {
        boolean master = st == ModItems.MASTER;
        double x = item.getX(), y = item.getY(), z = item.getZ();

        // dots climb from the floor to ~1.2 blocks, then restart
        double h = 0.1 + ((w.getGameTime() / 5) % 6) * 0.2;
        if (master) {
            for (int c : RAINBOW) w.sendParticles(new DustParticleOptions(c, 0.9f), x, y + h, z, 2, 0.28, 0.12, 0.28, 0.0);
        } else {
            w.sendParticles(st.dust(0.8f), x, y + h, z, 7, 0.28, 0.12, 0.28, 0.0);
            w.sendParticles(st.dust(1.1f), x, y + h + 0.15, z, 4, 0.22, 0.10, 0.22, 0.0);
            w.sendParticles(st.dust(0.6f), x, y + 0.1, z, 4, 0.25, 0.03, 0.25, 0.0);
        }

        // hitbox field: 8 corners + 12 edge midpoints. Master: the whole box changes colour every second.
        double r = 0.3, y0 = y - 0.02, y1 = y + 0.58;
        for (int cx = -1; cx <= 1; cx += 2) for (int cy = 0; cy <= 1; cy++) for (int cz = -1; cz <= 1; cz += 2) {
            field(w, st, master, x + cx * r, cy == 0 ? y0 : y1, z + cz * r);
        }
        for (int a = -1; a <= 1; a += 2) for (int b = 0; b <= 1; b++) {
            double yy = b == 0 ? y0 : y1;
            field(w, st, master, x + a * r, yy, z);
            field(w, st, master, x, yy, z + a * r);
            field(w, st, master, x + a * r, (y0 + y1) / 2, z + (b == 0 ? r : -r));
        }
    }

    private static void field(ServerLevel w, StoneItem st, boolean master, double px, double py, double pz) {
        int c = master ? MASTER_RGB[(int) ((w.getGameTime() / 20) % MASTER_RGB.length)] : st.rgb;
        w.sendParticles(new DustParticleOptions(c, 0.9f), px, py, pz, 1, 0, 0, 0, 0.0);
    }

    // team colours are (re)applied once per server start, so teams saved in old worlds get the new colour too
    private static final Set<String> COLOR_SYNCED = new HashSet<>();
    private static MinecraftServer syncedFor;

    private static PlayerTeam teamFor(MinecraftServer server, StoneItem st) {
        if (syncedFor != server) {
            syncedFor = server;
            COLOR_SYNCED.clear();
            masterIdx = -1;
        }
        ServerScoreboard sb = server.getScoreboard();
        String teamName = "stone_" + st.id;
        PlayerTeam team = sb.getPlayerTeam(teamName);
        if (team == null) team = sb.addPlayerTeam(teamName);
        if (COLOR_SYNCED.add(teamName)) {
            run(server, "team modify " + teamName + " color " + st.color.name().toLowerCase());
            run(server, "team modify " + teamName + " nametagVisibility always");
        }
        return team;
    }

    private static void run(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    /** The stone that decides colour/name/particles: Master first, then the first one in the inventory. */
    static StoneItem activeStone(Player p) {
        StoneItem first = null;
        Inventory inv = p.getInventory();
        for (int i = INV_FIRST; i < INV_END; i++) {
            if (inv.getItem(i).getItem() instanceof StoneItem c) {
                if (c == ModItems.MASTER) return c;
                if (first == null) first = c;
            }
        }
        return first;
    }

    /** True only if the stone sits in the main inventory (not in a hand or the hotbar). */
    public static boolean carries(Player p, StoneItem target) {
        Inventory inv = p.getInventory();
        for (int i = INV_FIRST; i < INV_END; i++) {
            if (inv.getItem(i).getItem() == target) return true;
        }
        return false;
    }

    private static void give(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int amp) {
        MobEffectInstance cur = p.getEffect(effect);
        if (cur == null || !cur.isInfiniteDuration() || cur.getAmplifier() < amp) {
            p.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, amp, true, false, true));
        }
    }

    private static void removeAnyOurInfinite(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        MobEffectInstance cur = p.getEffect(effect);
        if (cur != null && cur.isInfiniteDuration() && cur.isAmbient()) p.removeEffect(effect);
    }
}
