package com.example;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public record ScytheBackPayload(int playerEntityId, ItemStack stack) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ScytheBackPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(SoulScytheMod.MOD_ID, "scythe_back"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ScytheBackPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    ScytheBackPayload::playerEntityId,
                    ItemStack.OPTIONAL_STREAM_CODEC,
                    ScytheBackPayload::stack,
                    ScytheBackPayload::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
