package com.example;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class ScytheItem extends Item {
    private static final int COOLDOWN_TICKS = 100; // 5 seconds (20 ticks = 1 second)
    private static final int UNDEAD_STUN_TICKS = 30; // 1.5 seconds
    private static final int HELD_BUFF_TICKS = 40; // 2 seconds, refreshed while held
    private static final float KILL_HEAL_AMOUNT = 2.0F; // 1 heart

    public ScytheItem(Properties properties) {
        super(properties.stacksTo(1).durability(2031).enchantable(15).attributes(createAttributes()));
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
                        // Player base (4.0) - 2.7 = 1.3 hits per second
                        new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.7D, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .build();
    }

    public static void applyUndeadStun(LivingEntity target) {
        if (target.isAlive() && target.getType().builtInRegistryHolder().is(EntityTypeTags.SENSITIVE_TO_SMITE)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, UNDEAD_STUN_TICKS, 6, false, true, true));
            target.setDeltaMovement(0.0D, target.getDeltaMovement().y, 0.0D);
            target.hurtMarked = true;
        }
    }

    public static void rewardKillHeal(LivingEntity attacker) {
        if (attacker.isAlive()) {
            attacker.heal(KILL_HEAL_AMOUNT);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        if (entity instanceof LivingEntity holder
                && (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)) {
            // 25% infected awakening: regeneration, pain tolerance, and elevated strength
            holder.addEffect(new MobEffectInstance(MobEffects.REGENERATION, HELD_BUFF_TICKS, 0, true, false, true));
            holder.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, HELD_BUFF_TICKS, 0, true, false, true));
            holder.addEffect(new MobEffectInstance(MobEffects.STRENGTH, HELD_BUFF_TICKS, 0, true, false, true));
        }
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.hurtEnemy(stack, target, attacker);
        // Vanilla crit turns 11.0 into 16.5; clear invulnerableTime briefly so +1.5F isn't ignored
        if (attacker instanceof Player player
                && player.level() instanceof ServerLevel serverLevel
                && target.isAlive()
                && player.fallDistance > 0.0F
                && !player.onGround()
                && !player.onClimbable()
                && !player.isInWater()
                && !player.isPassenger()
                && !player.isSprinting()) {
            int savedInvuln = target.invulnerableTime;
            target.invulnerableTime = 0;
            target.hurtServer(serverLevel, player.damageSources().playerAttack(player), 1.5F);
            target.invulnerableTime = savedInvuln;
        }

        if (target.isAlive()) {
            applyUndeadStun(target);
        }
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.postHurtEnemy(stack, target, attacker);
        stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay tooltipDisplay,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag
    ) {
        tooltipAdder.accept(
                Component.translatable("tooltip.soulscythe.xaviers_scythe")
                        .withStyle(ChatFormatting.AQUA)
        );
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            int originalSlot = hand == InteractionHand.OFF_HAND ? 40 : player.getInventory().getSelectedSlot();
            ItemStack thrownCopy = stack.copy();
            stack.shrink(1);

            EquipmentSlot equipSlot = hand == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
            thrownCopy.hurtAndBreak(1, player, equipSlot);
            if (thrownCopy.isEmpty()) {
                return InteractionResult.SUCCESS;
            }

            ScytheEntity thrown = new ScytheEntity(level, player, thrownCopy, originalSlot);
            thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.35F, 0.0F);
            level.addFreshEntity(thrown);
            level.playSound(
                    null,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.TRIDENT_THROW.value(),
                    SoundSource.PLAYERS,
                    0.9F,
                    0.9F
            );
            player.getCooldowns().addCooldown(thrownCopy, COOLDOWN_TICKS);
        }
        return InteractionResult.SUCCESS;
    }
}
