package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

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

    public static final ResourceKey<CreativeModeTab> SOUL_SCYTHE_TAB_KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(MOD_ID, "soul_scythe"));

    public static final CreativeModeTab SOUL_SCYTHE_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            SOUL_SCYTHE_TAB_KEY,
            FabricCreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.soulscythe.soul_scythe"))
                    .icon(() -> new ItemStack(SCYTHE_ITEM))
                    .displayItems((params, output) -> output.accept(SCYTHE_ITEM))
                    .build()
    );

    @Override
    public void onInitialize() {
    }
}
