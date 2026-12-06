package com.aliahmed.stones;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;

public class StoneItem extends Item {
    public final String id;
    public final String displayName;
    public final Holder<MobEffect> effect;
    public final int amplifier;
    public final ChatFormatting color;
    public final int rgb;

    public StoneItem(Item.Properties props, String id, String displayName, Holder<MobEffect> effect,
                     int amplifier, ChatFormatting color, int rgb) {
        super(props.fireResistant());
        this.id = id;
        this.displayName = displayName;
        this.effect = effect;
        this.amplifier = amplifier;
        this.color = color;
        this.rgb = rgb;
    }

    public DustParticleOptions dust(float size) {
        return new DustParticleOptions(rgb, size);
    }
}
