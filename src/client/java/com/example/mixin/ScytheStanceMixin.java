package com.example.mixin;

import com.example.SoulScytheMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mixin(HumanoidModel.class)
public abstract class ScytheStanceMixin<T extends HumanoidRenderState> {
    private static final float THROW_WINDOW_FRACTION = 0.10F;
    private static final float CATCH_WINDOW_FRACTION = 0.04F;
    private static final float EQUIP_BLEND_SECONDS = 0.20F;

    @Shadow
    @Final
    public ModelPart head;

    @Shadow
    @Final
    public ModelPart body;

    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart leftArm;

    @Unique
    private static final Map<UUID, Integer> SOULSCYTHE_LAST_SLOT = new HashMap<>();

    @Unique
    private static final Map<UUID, Boolean> SOULSCYTHE_WAS_HOLDING = new HashMap<>();

    @Unique
    private static final Map<UUID, Float> SOULSCYTHE_CATCH_START_ELAPSED = new HashMap<>();

    @Unique
    private static final Map<UUID, Boolean> SOULSCYTHE_THROW_ACTIVE = new HashMap<>();

    @Unique
    private static final Map<UUID, Float> SOULSCYTHE_EQUIP_BLEND = new HashMap<>();

    @Unique
    private static final Map<UUID, Long> SOULSCYTHE_LAST_NANOS = new HashMap<>();

    @Unique
    private static final Map<UUID, Long> SOULSCYTHE_LAST_TICK = new HashMap<>();

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void soulscythe$applyEquipStance(T state, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SOULSCYTHE_LAST_SLOT.clear();
            SOULSCYTHE_WAS_HOLDING.clear();
            SOULSCYTHE_CATCH_START_ELAPSED.clear();
            SOULSCYTHE_THROW_ACTIVE.clear();
            SOULSCYTHE_EQUIP_BLEND.clear();
            SOULSCYTHE_LAST_NANOS.clear();
            SOULSCYTHE_LAST_TICK.clear();
            return;
        }
        if (!(state instanceof AvatarRenderState avatarState)) {
            return;
        }
        if (!(mc.level.getEntity(avatarState.id) instanceof Player player)) {
            return;
        }
        if (player.isSwimming() || player.isFallFlying()) {
            return;
        }

        UUID uuid = player.getUUID();
        long now = System.nanoTime();
        Long prevNanos = SOULSCYTHE_LAST_NANOS.put(uuid, now);
        float dt = (mc.isPaused() || prevNanos == null || now <= prevNanos)
                ? 0.0F
                : Mth.clamp((now - prevNanos) / 1_000_000_000.0F, 0.0F, 0.1F);

        int selectedSlot = player.getInventory().getSelectedSlot();
        boolean mainHandScythe = player.getMainHandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean offHandScythe = player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean holdingScythe = mainHandScythe || offHandScythe;

        ItemStack scytheRef = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float cooldownRemaining = player.getCooldowns().getCooldownPercent(scytheRef, partialTick);
        float elapsedFraction = 1.0F - cooldownRemaining;

        Integer lastSlot = SOULSCYTHE_LAST_SLOT.get(uuid);
        boolean inMainThrownSlot = lastSlot != null && lastSlot == selectedSlot && player.getMainHandItem().isEmpty();
        boolean inOffThrownSlot = lastSlot != null && lastSlot == 40 && player.getOffhandItem().isEmpty();
        boolean inValidThrowSlot = holdingScythe || inMainThrownSlot || inOffThrownSlot;

        long gameTime = mc.level.getGameTime();
        Long prevTick = SOULSCYTHE_LAST_TICK.put(uuid, gameTime);
        if (prevTick == null || prevTick != gameTime) {
            boolean wasHolding = Boolean.TRUE.equals(SOULSCYTHE_WAS_HOLDING.get(uuid));
            boolean returnedToSameSlot = lastSlot != null
                    && ((mainHandScythe && lastSlot == selectedSlot) || (offHandScythe && lastSlot == 40));

            if (!wasHolding && holdingScythe && returnedToSameSlot
                    && cooldownRemaining > 0.0F && elapsedFraction >= THROW_WINDOW_FRACTION) {
                SOULSCYTHE_CATCH_START_ELAPSED.put(uuid, elapsedFraction);
                SOULSCYTHE_EQUIP_BLEND.put(uuid, 1.0F);
            } else if (!holdingScythe || cooldownRemaining <= 0.0F) {
                SOULSCYTHE_CATCH_START_ELAPSED.remove(uuid);
            }

            if (mainHandScythe) {
                SOULSCYTHE_LAST_SLOT.put(uuid, selectedSlot);
            } else if (offHandScythe) {
                SOULSCYTHE_LAST_SLOT.put(uuid, 40);
            }
            SOULSCYTHE_WAS_HOLDING.put(uuid, holdingScythe);

            if (cooldownRemaining > 0.0F && elapsedFraction < THROW_WINDOW_FRACTION) {
                Boolean throwActive = SOULSCYTHE_THROW_ACTIVE.get(uuid);
                if (throwActive == null) {
                    throwActive = inValidThrowSlot;
                } else if (throwActive && !inValidThrowSlot) {
                    throwActive = false;
                }
                SOULSCYTHE_THROW_ACTIVE.put(uuid, throwActive);
            } else {
                SOULSCYTHE_THROW_ACTIVE.remove(uuid);
            }
        }

        boolean leftHanded = state.mainArm == HumanoidArm.LEFT;
        float mirror = leftHanded ? -1.0F : 1.0F;
        ModelPart weaponArm = leftHanded ? this.leftArm : this.rightArm;
        ModelPart freeArm = leftHanded ? this.rightArm : this.leftArm;

        float vanillaBodyYaw = this.body.yRot;
        float vanillaBodyPitch = this.body.xRot;
        float vanillaWeaponX = weaponArm.xRot;
        float vanillaWeaponY = weaponArm.yRot;
        float vanillaWeaponZ = weaponArm.zRot;
        float vanillaFreeX = freeArm.xRot;
        float vanillaFreeY = freeArm.yRot;
        float vanillaFreeZ = freeArm.zRot;

        float move = Mth.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        float stride = Mth.cos(state.walkAnimationPos * 0.6662F) * move;
        float bob = Mth.abs(Mth.sin(state.walkAnimationPos * 0.6662F)) * move;
        float airLift = player.onGround() ? 0.0F : Mth.clamp((float) player.getDeltaMovement().y * 0.45F, -0.22F, 0.22F);

        float walkBodyYaw = (-0.22F + stride * 0.22F) * mirror;
        float walkBodyPitch = vanillaBodyPitch + move * 0.20F + bob * 0.08F;

        float walkWeaponX = -2.25F + move * 0.24F + bob * 0.22F - airLift * 0.55F;
        float walkWeaponY = (-0.25F - stride * 0.14F) * mirror;
        float walkWeaponZ = (0.35F + bob * 0.14F + Math.abs(airLift) * 0.25F) * mirror;

        float walkFreeX = 0.25F - stride * 0.95F - airLift * 0.75F;
        float walkFreeY = 0.15F * mirror;
        float walkFreeZ = (-0.32F - move * 0.12F - Math.abs(airLift) * 0.35F) * mirror;

        if (Boolean.TRUE.equals(SOULSCYTHE_THROW_ACTIVE.get(uuid))
                && cooldownRemaining > 0.0F
                && elapsedFraction < THROW_WINDOW_FRACTION) {
            float p = Mth.clamp(elapsedFraction / THROW_WINDOW_FRACTION, 0.0F, 1.0F);
            float slash = p < 0.30F
                    ? Mth.lerp(p / 0.30F, 0.0F, -1.0F)
                    : (p < 0.70F
                        ? Mth.lerp((p - 0.30F) / 0.40F, -1.0F, 1.0F)
                        : Mth.lerp((p - 0.70F) / 0.30F, 1.0F, 0.0F));
            float active = Mth.sin(p * Mth.PI);

            float baseBodyYaw = holdingScythe ? walkBodyYaw : vanillaBodyYaw;
            float baseBodyPitch = holdingScythe ? walkBodyPitch : vanillaBodyPitch;
            float baseWeaponX = holdingScythe ? walkWeaponX : vanillaWeaponX;
            float baseWeaponY = holdingScythe ? walkWeaponY : vanillaWeaponY;
            float baseWeaponZ = holdingScythe ? walkWeaponZ : vanillaWeaponZ;
            float baseFreeX = holdingScythe ? walkFreeX : vanillaFreeX;
            float baseFreeY = holdingScythe ? walkFreeY : vanillaFreeY;
            float baseFreeZ = holdingScythe ? walkFreeZ : vanillaFreeZ;

            float bodyYaw = Mth.lerp(active, baseBodyYaw, slash * 0.70F * mirror);
            this.body.yRot = bodyYaw;
            this.body.xRot = Mth.lerp(active, baseBodyPitch, vanillaBodyPitch + 0.12F + move * 0.10F);
            this.head.yRot -= (bodyYaw - vanillaBodyYaw);

            weaponArm.xRot = Mth.lerp(active, baseWeaponX, -1.48F);
            weaponArm.yRot = Mth.lerp(active, baseWeaponY, slash * 1.12F * mirror);
            weaponArm.zRot = Mth.lerp(active, baseWeaponZ, slash * 0.48F * mirror);

            freeArm.xRot = Mth.lerp(active, baseFreeX, 0.42F);
            freeArm.yRot = Mth.lerp(active, baseFreeY, -slash * 0.35F * mirror);
            freeArm.zRot = Mth.lerp(active, baseFreeZ, -0.35F * mirror);
            return;
        }

        float equipBlend = SOULSCYTHE_EQUIP_BLEND.getOrDefault(uuid, 0.0F);
        float step = dt / EQUIP_BLEND_SECONDS;
        equipBlend = holdingScythe
                ? Math.min(1.0F, equipBlend + step)
                : Math.max(0.0F, equipBlend - step);
        if (equipBlend <= 0.0001F && !holdingScythe) {
            SOULSCYTHE_EQUIP_BLEND.remove(uuid);
            return;
        }
        SOULSCYTHE_EQUIP_BLEND.put(uuid, equipBlend);

        float t = Mth.clamp(state.attackTime, 0.0F, 1.0F);
