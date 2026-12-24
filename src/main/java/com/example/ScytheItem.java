package com.example;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

public class ScytheItem extends Item {
    private static final int COOLDOWN_TICKS = 100; // 5 seconds (20 ticks = 1 second)

    public ScytheItem(Properties properties) {
        super(properties.stacksTo(1).durability(2031).attributes(createAttributes()));
    }

    private static ItemAttributeModifiers createAttributes() {
        return ItemAttributeModifiers.builder()
                .add(
                        Attributes.ATTACK_DAMAGE,
                        // Player base (1.0) + 10.0 = 11.0 normal damage
                        new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.0D, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .add(
                        Attributes.ATTACK_SPEED,
                        // Player base (4.0) - 3.0 = 1.0 hits per second
                        new AttributeModifier(BASE_ATTACK_SPEED_ID, -3.0D, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .build();
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.hurtEnemy(stack, target, attacker);
        // Vanilla crit turns 11.0 into 16.5; add +1.5 on falling jump-crits to reach 18.0
        if (attacker instanceof Player player
                && player.level() instanceof ServerLevel serverLevel
                && player.fallDistance > 0.0F
                && !player.onGround()
                && !player.onClimbable()
                && !player.isInWater()
                && !player.isPassenger()
                && !player.isSprinting()) {
            target.hurtServer(serverLevel, player.damageSources().playerAttack(player), 1.5F);
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            int originalSlot = hand == InteractionHand.OFF_HAND ? 40 : player.getInventory().getSelectedSlot();
            ItemStack thrownCopy = stack.copy();
            stack.shrink(1);

            ScytheEntity thrown = new ScytheEntity(level, player, thrownCopy, originalSlot);
            thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.35F, 0.0F);
            level.addFreshEntity(thrown);
            player.getCooldowns().addCooldown(thrownCopy, COOLDOWN_TICKS);
        }
        return InteractionResult.SUCCESS;
    }
}
