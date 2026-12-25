package com.soulscythe.client;

import com.soulscythe.SoulScytheMod;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class SoulScytheClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRenderers.register(SoulScytheMod.SCYTHE_ENTITY, ScytheEntityRenderer::new);
    }
}
