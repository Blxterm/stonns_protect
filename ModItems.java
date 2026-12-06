package com.aliahmed.stones;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import java.util.ArrayList;
import java.util.List;

public class ModItems {
    public static final List<StoneItem> ALL = new ArrayList<>();

    public static final StoneItem RED = make("red_stone", "Red Stone", MobEffects.REGENERATION, 0, ChatFormatting.RED, 0xFF2020);
    public static final StoneItem YELLOW = make("yellow_stone", "Yellow Stone", MobEffects.STRENGTH, 2, ChatFormatting.YELLOW, 0xFFD900);
    public static final StoneItem GREEN = make("green_stone", "Green Stone", MobEffects.SATURATION, 0, ChatFormatting.GREEN, 0x20FF40);
    public static final StoneItem BLACK = make("black_stone", "Black Stone", MobEffects.RESISTANCE, 0, ChatFormatting.BLACK, 0x000000);
    public static final StoneItem BLUE = make("blue_stone", "Blue Stone", MobEffects.SPEED, 1, ChatFormatting.BLUE, 0x3380FF);
    public static final StoneItem PURPLE = make("purple_stone", "Purple Stone", MobEffects.RESISTANCE, 0, ChatFormatting.LIGHT_PURPLE, 0xB020FF);
    public static final StoneItem MASTER = make("master_stone", "The Master Of stones", MobEffects.REGENERATION, 0, ChatFormatting.LIGHT_PURPLE, 0xFF36D7);

    private static StoneItem make(String id, String name, Holder<MobEffect> effect, int amp, ChatFormatting color, int rgb) {
        ResourceKey<Item> key = Compat.itemKey(id);
        Item.Properties props = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .fireResistant()
                .rarity(Rarity.EPIC)
                .component(DataComponents.ITEM_NAME, Component.literal(name).withStyle(color));
        StoneItem item = new StoneItem(props, id, name, effect, amp, color, rgb);
        Registry.register(BuiltInRegistries.ITEM, key, item);
        ALL.add(item);
        return item;
    }

    public static void init() { }

    public static StoneItem find(String input) {
        String k = input.toLowerCase().replace("stone", "").replace("_", "").replace("-", "").trim();
        for (StoneItem s : ALL) {
            if (s.id.replace("_stone", "").equals(k) || s.displayName.toLowerCase().replace(" ", "").equals(k)) return s;
        }
        return null;
    }
}
