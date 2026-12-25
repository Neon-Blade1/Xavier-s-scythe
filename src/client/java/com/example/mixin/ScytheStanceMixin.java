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
    private static final float THROW_WINDOW_FRACTION = 0.10F; // First 10 ticks (0.5s) of the 100-tick cooldown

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

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void soulscythe$applyEquipStance(T state, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SOULSCYTHE_LAST_SLOT.clear();
            return;
        }
        if (!(state instanceof AvatarRenderState avatarState)) {
            return;
        }
        if (!(mc.level.getEntity(avatarState.id) instanceof Player player)) {
            return;
        }

        int selectedSlot = player.getInventory().getSelectedSlot();
        boolean mainHandScythe = player.getMainHandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean offHandScythe = player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean holdingScythe = mainHandScythe || offHandScythe;

        UUID uuid = player.getUUID();
        if (mainHandScythe) {
            SOULSCYTHE_LAST_SLOT.put(uuid, selectedSlot);
        } else if (offHandScythe) {
            SOULSCYTHE_LAST_SLOT.put(uuid, 40);
        }

        boolean leftHanded = state.mainArm == HumanoidArm.LEFT;
        float mirror = leftHanded ? -1.0F : 1.0F;
        ModelPart weaponArm = leftHanded ? this.leftArm : this.rightArm;
        ModelPart freeArm = leftHanded ? this.rightArm : this.leftArm;

        float move = Mth.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        float stride = Mth.cos(state.walkAnimationPos * 0.6662F) * move;
        float bob = Mth.abs(Mth.sin(state.walkAnimationPos * 0.6662F)) * move;

        float walkBodyYaw = (-0.22F + stride * 0.22F) * mirror;
        float walkBodyPitch = move * 0.20F + bob * 0.08F;

        float walkWeaponX = -2.25F + move * 0.24F + bob * 0.22F;
        float walkWeaponY = (-0.25F - stride * 0.14F) * mirror;
        float walkWeaponZ = (0.35F + bob * 0.14F) * mirror;

        float walkFreeX = 0.25F - stride * 0.95F;
        float walkFreeY = 0.15F * mirror;
        float walkFreeZ = (-0.32F - move * 0.12F) * mirror;

        ItemStack scytheRef = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float cooldownRemaining = player.getCooldowns().getCooldownPercent(scytheRef, partialTick);
        float elapsedFraction = 1.0F - cooldownRemaining;

        Integer lastSlot = SOULSCYTHE_LAST_SLOT.get(uuid);
        boolean inMainThrownSlot = lastSlot != null && lastSlot == selectedSlot && player.getMainHandItem().isEmpty();
        boolean inOffThrownSlot = lastSlot != null && lastSlot == 40 && player.getOffhandItem().isEmpty();

        if ((holdingScythe || inMainThrownSlot || inOffThrownSlot)
                && cooldownRemaining > 0.0F
                && elapsedFraction < THROW_WINDOW_FRACTION) {
            float p = Mth.clamp(elapsedFraction / THROW_WINDOW_FRACTION, 0.0F, 1.0F);
            float slash = p < 0.30F
                    ? Mth.lerp(p / 0.30F, 0.0F, -1.0F)
                    : (p < 0.70F
                        ? Mth.lerp((p - 0.30F) / 0.40F, -1.0F, 1.0F)
                        : Mth.lerp((p - 0.70F) / 0.30F, 1.0F, 0.0F));
            float active = Mth.sin(p * Mth.PI);

            float baseBodyYaw = holdingScythe ? walkBodyYaw : this.body.yRot;
            float baseBodyPitch = holdingScythe ? walkBodyPitch : this.body.xRot;
            float baseWeaponX = holdingScythe ? walkWeaponX : weaponArm.xRot;
            float baseWeaponY = holdingScythe ? walkWeaponY : weaponArm.yRot;
            float baseWeaponZ = holdingScythe ? walkWeaponZ : weaponArm.zRot;
            float baseFreeX = holdingScythe ? walkFreeX : freeArm.xRot;
            float baseFreeY = holdingScythe ? walkFreeY : freeArm.yRot;
            float baseFreeZ = holdingScythe ? walkFreeZ : freeArm.zRot;

            float bodyYaw = Mth.lerp(active, baseBodyYaw, slash * 0.70F * mirror);
            this.body.yRot = bodyYaw;
            this.body.xRot = Mth.lerp(active, baseBodyPitch, 0.12F + move * 0.10F);
            this.head.yRot -= bodyYaw;

            weaponArm.xRot = Mth.lerp(active, baseWeaponX, -1.48F);
            weaponArm.yRot = Mth.lerp(active, baseWeaponY, slash * 1.12F * mirror);
            weaponArm.zRot = Mth.lerp(active, baseWeaponZ, slash * 0.48F * mirror);

            freeArm.xRot = Mth.lerp(active, baseFreeX, 0.42F);
            freeArm.yRot = Mth.lerp(active, baseFreeY, -slash * 0.35F * mirror);
            freeArm.zRot = Mth.lerp(active, baseFreeZ, -0.35F * mirror);
            return;
        }

        if (!holdingScythe) {
            return;
        }

        float t = Mth.clamp(state.attackTime, 0.0F, 1.0F);
        float swing = Mth.sin(Mth.sqrt(t) * Mth.PI);

        float bodyYaw = Mth.lerp(swing, walkBodyYaw, 0.55F * mirror);
        this.body.yRot = bodyYaw;
        this.body.xRot = Mth.lerp(swing, walkBodyPitch, 0.08F);
        this.head.yRot -= bodyYaw;

        weaponArm.xRot = Mth.lerp(swing, walkWeaponX, -1.35F);
        weaponArm.yRot = Mth.lerp(swing, walkWeaponY, 0.85F * mirror);
        weaponArm.zRot = Mth.lerp(swing, walkWeaponZ, -0.65F * mirror);

        freeArm.xRot = Mth.lerp(swing, walkFreeX, 0.55F);
        freeArm.yRot = Mth.lerp(swing, walkFreeY, -0.35F * mirror);
        freeArm.zRot = Mth.lerp(swing, walkFreeZ, -0.55F * mirror);
    }
}
