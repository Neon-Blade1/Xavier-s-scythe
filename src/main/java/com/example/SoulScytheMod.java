package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SoulScytheMod implements ModInitializer {
    public static final String MOD_ID = "soulscythe";

    public static final ResourceKey<Item> SCYTHE_ITEM_KEY =
            ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, "xaviers_scythe"));

    public static final Item SCYTHE_ITEM = Registry.register(
            BuiltInRegistries.ITEM,
            SCYTHE_ITEM_KEY,
            new ScytheItem(new Item.Properties().setId(SCYTHE_ITEM_KEY))
    );

    public static final ResourceKey<EntityType<?>> SCYTHE_ENTITY_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "xaviers_scythe"));

    public static final EntityType<ScytheEntity> SCYTHE_ENTITY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            SCYTHE_ENTITY_KEY,
            EntityType.Builder.<ScytheEntity>of(ScytheEntity::new, MobCategory.MISC)
                    .sized(0.75F, 0.4F)
                    .build(SCYTHE_ENTITY_KEY)
    );

    private static final Map<UUID, ItemStack> LAST_SENT_BACK_SCYTHE = new HashMap<>();

    public static ItemStack findSheathedScythe(Player player) {
        if (player.getMainHandItem().is(SCYTHE_ITEM)
                || player.getOffhandItem().is(SCYTHE_ITEM)) {
            return ItemStack.EMPTY;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(SCYTHE_ITEM)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(ScytheBackPayload.TYPE, ScytheBackPayload.CODEC);

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
                .register(entries -> entries.accept(SCYTHE_ITEM));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ItemStack current = findSheathedScythe(player);
                ItemStack previous = LAST_SENT_BACK_SCYTHE.getOrDefault(player.getUUID(), ItemStack.EMPTY);
                if (!ItemStack.matches(current, previous)) {
                    ItemStack snapshot = current.copy();
                    LAST_SENT_BACK_SCYTHE.put(player.getUUID(), snapshot);
                    ScytheBackPayload payload = new ScytheBackPayload(player.getId(), snapshot);
                    for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
                        ServerPlayNetworking.send(viewer, payload);
                    }
                    ServerPlayNetworking.send(player, payload);
                }
            }
        });

        EntityTrackingEvents.START_TRACKING.register((trackedEntity, viewer) -> {
            if (trackedEntity instanceof ServerPlayer trackedPlayer) {
                ItemStack current = findSheathedScythe(trackedPlayer).copy();
                ServerPlayNetworking.send(viewer, new ScytheBackPayload(trackedPlayer.getId(), current));
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                LAST_SENT_BACK_SCYTHE.remove(handler.getPlayer().getUUID())
        );
    }
}
