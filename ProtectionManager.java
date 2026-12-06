package com.aliahmed.stones;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Persistent cuboid protections stored in the server world's stones_protections.json. */
final class ProtectionManager {
    static final String BREAK = "break";
    static final String PLACE = "place";
    static final String USE = "use";
    static final String INTERACT = "interact";
    static final String ATTACK = "attack";
    static final String ENDER_PEARL = "ender_pearl";
    static final String WIND_CHARGE = "wind_charge";
    static final String PROJECTILE = "projectile";
    static final String DROP = "drop";
    static final String PICKUP = "pickup";
    static final String CONTAINER = "container";

    static final List<String> ACTIONS = List.of(BREAK, PLACE, USE, INTERACT, ATTACK,
            ENDER_PEARL, WIND_CHARGE, PROJECTILE, DROP, PICKUP, CONTAINER);
    private static final String FILE = "stones_protections.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Region> REGIONS = new ArrayList<>();
    private static MinecraftServer loadedServer;

    private ProtectionManager() { }

    private static void ensureLoaded(MinecraftServer server) {
        if (loadedServer == server) return;
        loadedServer = server;
        REGIONS.clear();
        Path path = file(server);
        if (!Files.exists(path)) return;
        try {
            JsonArray array = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonArray();
            for (var element : array) REGIONS.add(Region.fromJson(element.getAsJsonObject()));
        } catch (Exception e) {
            System.err.println("[stones] could not load protections: " + e);
        }
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(FILE);
    }

    private static void save(MinecraftServer server) {
        try {
            Files.writeString(file(server), GSON.toJson(REGIONS), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[stones] could not save protections: " + e);
        }
    }

    static Region create(MinecraftServer server, ServerPlayer owner, BlockPos a, BlockPos b, String name) {
        ensureLoaded(server);
        Region region = new Region(name, owner.getUUID(), owner.getGameProfile().name(), a, b);
        REGIONS.removeIf(r -> r.name.equalsIgnoreCase(name));
        REGIONS.add(region);
        save(server);
        return region;
    }

    static Region find(MinecraftServer server, String name) {
        ensureLoaded(server);
        return REGIONS.stream().filter(r -> r.name.equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    static boolean addTrust(MinecraftServer server, String regionName, String playerName) {
        Region r = find(server, regionName);
        if (r == null) return false;
        r.trustedNames.add(playerName);
        save(server);
        return true;
    }

    static boolean removeTrust(MinecraftServer server, String regionName, String playerName) {
        Region r = find(server, regionName);
        if (r == null) return false;
        boolean removed = r.trustedNames.removeIf(n -> n.equalsIgnoreCase(playerName));
        if (removed) save(server);
        return removed;
    }

    static boolean setRule(MinecraftServer server, String regionName, String action, boolean allow) {
        Region r = find(server, regionName);
        if (r == null) return false;
        r.rules.put(action.toLowerCase(Locale.ROOT), allow);
        save(server);
        return true;
    }

    static boolean isBlocked(MinecraftServer server, ServerPlayer player, BlockPos pos, String action) {
        ensureLoaded(server);
        for (Region r : REGIONS) {
            if (!r.contains(pos)) continue;
            Boolean explicit = r.rules.get(action.toLowerCase(Locale.ROOT));
            if (explicit != null) {
                if (!explicit) return true;
                continue;
            }
            // A protected cuboid denies building/breaking for everyone except its owner/trusted players.
            if ((BREAK.equals(action) || PLACE.equals(action)) && !r.canBuild(player)) return true;
        }
        return false;
    }

    static boolean isBlocked(MinecraftServer server, ServerPlayer player, BlockPos pos, String action, Item item) {
        String actual = action;
        if (item == Items.ENDER_PEARL) actual = ENDER_PEARL;
        else if (item == Items.WIND_CHARGE) actual = WIND_CHARGE;
        else if (item != null && PROJECTILE.equals(action)) actual = PROJECTILE;
        return isBlocked(server, player, pos, actual) || (!actual.equals(action) && isBlocked(server, player, pos, action));
    }

    static String actionsText() {
        return String.join(", ", ACTIONS);
    }

    static List<String> names(MinecraftServer server) {
        ensureLoaded(server);
        return REGIONS.stream().map(r -> r.name).toList();
    }

    static final class Region {
        final String name;
        final UUID owner;
        final String ownerName;
        final int minX, minY, minZ, maxX, maxY, maxZ;
        final Set<String> trustedNames = new HashSet<>();
        final Map<String, Boolean> rules = new HashMap<>();

        Region(String name, UUID owner, String ownerName, BlockPos a, BlockPos b) {
            this.name = name;
            this.owner = owner;
            this.ownerName = ownerName;
            minX = Math.min(a.getX(), b.getX()); maxX = Math.max(a.getX(), b.getX());
            minY = Math.min(a.getY(), b.getY()); maxY = Math.max(a.getY(), b.getY());
            minZ = Math.min(a.getZ(), b.getZ()); maxZ = Math.max(a.getZ(), b.getZ());
        }

        boolean contains(BlockPos p) {
            return p.getX() >= minX && p.getX() <= maxX && p.getY() >= minY && p.getY() <= maxY
                    && p.getZ() >= minZ && p.getZ() <= maxZ;
        }

        boolean canBuild(ServerPlayer player) {
            return owner.equals(player.getUUID()) || trustedNames.stream()
                    .anyMatch(n -> n.equalsIgnoreCase(player.getGameProfile().name()));
        }

        JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("name", name); o.addProperty("owner", owner.toString()); o.addProperty("ownerName", ownerName);
            o.addProperty("minX", minX); o.addProperty("minY", minY); o.addProperty("minZ", minZ);
            o.addProperty("maxX", maxX); o.addProperty("maxY", maxY); o.addProperty("maxZ", maxZ);
            JsonArray t = new JsonArray(); trustedNames.forEach(t::add); o.add("trusted", t);
            JsonObject rs = new JsonObject(); rules.forEach(rs::addProperty); o.add("rules", rs);
            return o;
        }

        static Region fromJson(JsonObject o) {
            BlockPos a = new BlockPos(o.get("minX").getAsInt(), o.get("minY").getAsInt(), o.get("minZ").getAsInt());
            BlockPos b = new BlockPos(o.get("maxX").getAsInt(), o.get("maxY").getAsInt(), o.get("maxZ").getAsInt());
            Region r = new Region(o.get("name").getAsString(), UUID.fromString(o.get("owner").getAsString()),
                    o.has("ownerName") ? o.get("ownerName").getAsString() : "unknown", a, b);
            if (o.has("trusted")) for (var v : o.getAsJsonArray("trusted")) r.trustedNames.add(v.getAsString());
            if (o.has("rules")) for (var e : o.getAsJsonObject("rules").entrySet()) r.rules.put(e.getKey(), e.getValue().getAsBoolean());
            return r;
        }
    }
}
