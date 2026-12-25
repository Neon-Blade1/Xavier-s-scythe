package com.example;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public class ScytheGameTest {
    @SuppressWarnings("unchecked")
    private static EntityType<Zombie> zombieType() {
        return (EntityType<Zombie>) BuiltInRegistries.ENTITY_TYPE
                .getValue(Identifier.withDefaultNamespace("zombie"));
    }

    @GameTest
    public void testHeldInfectedBuffs(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack scythe = new ItemStack(SoulScytheMod.SCYTHE_ITEM);

        SoulScytheMod.SCYTHE_ITEM.inventoryTick(scythe, helper.getLevel(), player, EquipmentSlot.MAINHAND);

        helper.assertTrue(player.hasEffect(MobEffects.REGENERATION), "Holding scythe should grant Regeneration");
        helper.assertTrue(player.hasEffect(MobEffects.RESISTANCE), "Holding scythe should grant Resistance");
        helper.assertTrue(player.hasEffect(MobEffects.STRENGTH), "Holding scythe should grant Strength");
        helper.succeed();
    }

    @GameTest
    public void testUndeadStunAndKillHealRules(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setHealth(10.0F);

        Zombie zombie = helper.spawnWithNoFreeWill(zombieType(), new BlockPos(1, 2, 1));
        ScytheItem.applyUndeadStun(zombie);
        helper.assertTrue(zombie.hasEffect(MobEffects.SLOWNESS), "Undead target should receive Slowness stun");

        // Melee kill should NOT heal the player
        zombie.setHealth(1.0F);
        zombie.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 20.0F);
        SoulScytheMod.SCYTHE_ITEM.hurtEnemy(new ItemStack(SoulScytheMod.SCYTHE_ITEM), zombie, player);
        helper.assertTrue(player.getHealth() == 10.0F, "Melee kill should not trigger kill heal");

        // Thrown kill reward heals 2.0F (1 heart)
        ScytheItem.rewardKillHeal(player);
        helper.assertTrue(player.getHealth() == 12.0F, "Thrown kill reward should heal 1 heart (2.0F)");
        helper.succeed();
    }

    @GameTest
    public void testSheathDetection(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack scythe = new ItemStack(SoulScytheMod.SCYTHE_ITEM);

        player.getInventory().setItem(5, scythe);
        helper.assertTrue(!SoulScytheMod.findSheathedScythe(player).isEmpty(), "Inventory scythe should be sheathed");

        player.setItemSlot(EquipmentSlot.MAINHAND, scythe.copy());
        helper.assertTrue(SoulScytheMod.findSheathedScythe(player).isEmpty(), "Held scythe should not be sheathed");
        helper.succeed();
    }

    @GameTest
    public void testThrownScytheBurnStunAndKillHeal(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 ownerPos = helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D));
        player.setPos(ownerPos.x, ownerPos.y, ownerPos.z);
        player.setHealth(10.0F);

        Zombie zombie = helper.spawnWithNoFreeWill(zombieType(), new BlockPos(3, 2, 1));
        zombie.setHealth(4.0F); // Low enough for 6.0F thrown hit to kill

        ItemStack thrownStack = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        ScytheEntity scythe = new ScytheEntity(helper.getLevel(), player, thrownStack, 0);
        Vec3 zombieCenter = zombie.position().add(0.0D, 0.9D, 0.0D);
        scythe.setPos(zombieCenter.x, zombieCenter.y, zombieCenter.z);
        scythe.setDeltaMovement(0.5D, 0.0D, 0.0D);
        helper.getLevel().addFreshEntity(scythe);

        scythe.tick();

        helper.assertTrue(!zombie.isAlive(), "Thrown scythe should kill a 4 HP zombie");
        helper.assertTrue(zombie.getRemainingFireTicks() > 0, "Thrown scythe should ignite hit targets");
        helper.assertTrue(player.getHealth() == 12.0F, "Thrown kill should heal owner by 1 heart (2.0F)");
        helper.succeed();
    }
}
