package com.example;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public class SoulScytheClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRenderers.register(SoulScytheMod.SCYTHE_ENTITY, ScytheEntityRenderer::new);

        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
                        registrationHelper.register(
                                new ScytheBackLayer(avatarRenderer, context.getItemModelResolver())
                        );
                    }
                }
        );

        ClientPlayNetworking.registerGlobalReceiver(ScytheBackPayload.TYPE, (payload, context) ->
                context.client().execute(() ->
                        ScytheBackLayer.updateSyncedScythe(payload.playerEntityId(), payload.stack())
                )
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                ScytheBackLayer.clearSyncedScythes()
        );
    }
}
