package com.aliahmed.stones;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class StonesClient implements ClientModInitializer {
    public static volatile boolean SKY_ON = false;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(SkyPayload.TYPE, (payload, context) -> SKY_ON = payload.on());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SKY_ON = false);
    }
}
