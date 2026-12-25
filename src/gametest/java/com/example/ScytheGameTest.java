package com.example;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class ScytheGameTest {
    @SuppressWarnings("unchecked")
    private static EntityType<Zombie> zombieType() {
        return (EntityType<Zombie>) BuiltInRegistries.ENTITY_TYPE
                .getValue(Identifier.withDefaultNamespace("zombie"));
    }

    @SuppressWarnings("unchecked")
    private static EntityType<? extends Mob> pigType() {
        return (EntityType<? extends Mob>) BuiltInRegistries.ENTITY_TYPE
                .getValue(Identifier.withDefaultNamespace("pig"));
    }

    @GameTest
    public void testHeldBuffsRefreshWithoutResettingTimer(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack scythe = new ItemStack(SoulScytheMod.SCYTHE_ITEM);

        SoulScytheMod.SCYTHE_ITEM.inventoryTick(scythe, helper.getLevel(), player, EquipmentSlot.MAINHAND);
        helper.assertTrue(player.hasEffect(MobEffects.REGENERATION), "Holding scythe should grant Regeneration");
        helper.assertTrue(player.hasEffect(MobEffects.RESISTANCE), "Holding scythe should grant Resistance");
        helper.assertTrue(player.hasEffect(MobEffects.STRENGTH), "Holding scythe should grant Strength");

        player.removeEffect(MobEffects.REGENERATION);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0, true, false, true));
        SoulScytheMod.SCYTHE_ITEM.inventoryTick(scythe, helper.getLevel(), player, EquipmentSlot.OFFHAND);
        int duration = player.getEffect(MobEffects.REGENERATION).getDuration();
        helper.assertTrue(duration == 80, "Regeneration timer should not reset above refresh threshold");
        helper.succeed();
    }

    @GameTest
    public void testUndeadStunAndKillHealRules(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setHealth(10.0F);

        Zombie zombie = helper.spawnWithNoFreeWill(zombieType(), new BlockPos(1, 2, 1));
        ScytheItem.applyUndeadStun(zombie);
        helper.assertTrue(zombie.hasEffect(MobEffects.SLOWNESS), "Undead target should receive Slowness stun");

        zombie.setHealth(1.0F);
        zombie.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 20.0F);
        SoulScytheMod.SCYTHE_ITEM.hurtEnemy(new ItemStack(SoulScytheMod.SCYTHE_ITEM), zombie, player);
        helper.assertTrue(player.getHealth() == 10.0F, "Melee kill should not trigger kill heal");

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
    public void testThrownScytheSurvivorPullAndBurn(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 ownerPos = helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D));
        player.setPos(ownerPos.x, ownerPos.y, ownerPos.z);

        Zombie zombie = helper.spawnWithNoFreeWill(zombieType(), new BlockPos(4, 2, 1));
        zombie.setHealth(20.0F);

        ItemStack thrownStack = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        ScytheEntity scythe = new ScytheEntity(helper.getLevel(), player, thrownStack, 0);
        Vec3 zombieCenter = zombie.position().add(0.0D, 0.9D, 0.0D);
        scythe.setPos(zombieCenter.x, zombieCenter.y, zombieCenter.z);
        scythe.setDeltaMovement(0.5D, 0.0D, 0.0D);
        helper.getLevel().addFreshEntity(scythe);

        scythe.tick();

        helper.assertTrue(zombie.isAlive(), "20 HP zombie should survive a 6.0F thrown hit");
        helper.assertTrue(zombie.getRemainingFireTicks() > 0, "Surviving target should be ignited");
        helper.assertTrue(zombie.hasEffect(MobEffects.SLOWNESS), "Surviving undead target should be stunned");
        helper.succeed();
    }

    @GameTest
    public void testThrownScytheKillHealsOwner(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 ownerPos = helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D));
        player.setPos(ownerPos.x, ownerPos.y, ownerPos.z);
        player.setHealth(10.0F);

        Zombie zombie = helper.spawnWithNoFreeWill(zombieType(), new BlockPos(3, 2, 1));
        zombie.setHealth(4.0F);

        ItemStack thrownStack = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        ScytheEntity scythe = new ScytheEntity(helper.getLevel(), player, thrownStack, 0);
        Vec3 zombieCenter = zombie.position().add(0.0D, 0.9D, 0.0D);
        scythe.setPos(zombieCenter.x, zombieCenter.y, zombieCenter.z);
        scythe.setDeltaMovement(0.5D, 0.0D, 0.0D);
        helper.getLevel().addFreshEntity(scythe);

        scythe.tick();

        helper.assertTrue(!zombie.isAlive(), "Thrown scythe should kill a 4 HP zombie");
        helper.assertTrue(player.getHealth() == 12.0F, "Thrown kill should heal owner by 1 heart (2.0F)");
        helper.succeed();
    }

    @GameTest
    public void testThrownScythePullsTargetTowardOwner(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 ownerPos = helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D));
        player.setPos(ownerPos.x, ownerPos.y, ownerPos.z);

        Mob pig = helper.spawnWithNoFreeWill(pigType(), new BlockPos(5, 2, 1));
        pig.setHealth(20.0F);

        ItemStack thrownStack = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        ScytheEntity scythe = new ScytheEntity(helper.getLevel(), player, thrownStack, 0);
        Vec3 pigCenter = pig.position().add(0.0D, 0.5D, 0.0D);
        scythe.setPos(pigCenter.x, pigCenter.y, pigCenter.z);
        scythe.setDeltaMovement(0.5D, 0.0D, 0.0D);
        helper.getLevel().addFreshEntity(scythe);

        scythe.tick();

        helper.assertTrue(Double.compare(pig.getDeltaMovement().x, 0.0D) == -1, "Living target should be pulled toward owner");
        helper.succeed();
    }

    @GameTest
    public void testThrownScytheReturnsToOffhandSlot(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 ownerPos = helper.absoluteVec(new Vec3(2.0D, 2.0D, 2.0D));
        player.setPos(ownerPos.x, ownerPos.y, ownerPos.z);

        ItemStack thrownStack = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        ScytheEntity scythe = new ScytheEntity(helper.getLevel(), player, thrownStack, 40);
        Vec3 eye = player.getEyePosition();
        scythe.setPos(eye.x, eye.y, eye.z);
        helper.getLevel().addFreshEntity(scythe);

        for (int i = 0; i < 65; i++) {
            if (!scythe.isAlive()) {
                break;
            }
            scythe.tick();
        }

        boolean inOffhand = player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM)
                || player.getInventory().getItem(40).is(SoulScytheMod.SCYTHE_ITEM);
        AABB pickupArea = new AABB(ownerPos, ownerPos).inflate(4.0D);
        boolean droppedAtOwner = !helper.getLevel().getEntitiesOfClass(
                ItemEntity.class,
                pickupArea,
                item -> item.getItem().is(SoulScytheMod.SCYTHE_ITEM)
        ).isEmpty();
        helper.assertTrue(
                !scythe.isAlive() && (inOffhand || droppedAtOwner),
                "Scythe should finish flight and return to off-hand or drop when mock owner is offline"
        );
        helper.succeed();
    }
}
