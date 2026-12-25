package com.soulscythe;

import com.soulscythe.entity.ScytheEntity;
import com.soulscythe.item.ScytheItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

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

    @Override
    public void onInitialize() {
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
                .register(entries -> entries.accept(SCYTHE_ITEM));
    }
}
