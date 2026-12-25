package com.example.mixin;

import com.example.SoulScytheMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
    private int soulscythe$lastScytheSlot = -1;

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void soulscythe$applyEquipStance(T state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatarState)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(avatarState.id) instanceof Player player)) {
            return;
        }

        int selectedSlot = player.getInventory().getSelectedSlot();
        boolean holdingScythe = player.getMainHandItem().is(SoulScytheMod.SCYTHE_ITEM)
                || player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM);
        if (holdingScythe) {
            this.soulscythe$lastScytheSlot = selectedSlot;
        }

        ItemStack scytheRef = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
        float cooldownRemaining = player.getCooldowns().getCooldownPercent(scytheRef, state.partialTick);
        float elapsedFraction = 1.0F - cooldownRemaining;
        boolean inThrownSlot = selectedSlot == this.soulscythe$lastScytheSlot
                && player.getMainHandItem().isEmpty();

        if ((holdingScythe || inThrownSlot)
                && cooldownRemaining > 0.0F
                && elapsedFraction < THROW_WINDOW_FRACTION) {
            float p = Mth.clamp(elapsedFraction / THROW_WINDOW_FRACTION, 0.0F, 1.0F);
            // Smooth -1 (cocked wide right) -> +1 (sliced flat across left) curve
            float slash = p < 0.30F
                    ? Mth.lerp(p / 0.30F, 0.0F, -1.0F)
                    : (p < 0.70F
                        ? Mth.lerp((p - 0.30F) / 0.40F, -1.0F, 1.0F)
                        : Mth.lerp((p - 0.70F) / 0.30F, 1.0F, 0.0F));
            float active = Mth.sin(p * Mth.PI);

            float bodyYaw = slash * 0.70F;
            this.body.yRot = bodyYaw;
            this.body.xRot = active * 0.12F;
            this.head.yRot -= bodyYaw;

            this.rightArm.xRot = Mth.lerp(active, 0.0F, -1.48F);
            this.rightArm.yRot = slash * 1.12F;
            this.rightArm.zRot = slash * 0.48F;

            this.leftArm.xRot = Mth.lerp(active, 0.0F, 0.42F);
            this.leftArm.yRot = -slash * 0.35F;
            this.leftArm.zRot = -0.35F * active;
            return;
        }

        if (!holdingScythe) {
            return;
        }

        // Over-the-shoulder rest (swing = 0) blended into horizontal reaping slash (swing = 1)
        float t = Mth.clamp(state.attackTime, 0.0F, 1.0F);
        float swing = Mth.sin(Mth.sqrt(t) * Mth.PI);

        float bodyYaw = Mth.lerp(swing, -0.22F, 0.55F);
        this.body.yRot = bodyYaw;
        this.head.yRot -= bodyYaw;

        this.rightArm.xRot = Mth.lerp(swing, -2.25F, -1.35F);
        this.rightArm.yRot = Mth.lerp(swing, -0.25F, 0.85F);
        this.rightArm.zRot = Mth.lerp(swing, 0.35F, -0.65F);

        this.leftArm.xRot = Mth.lerp(swing, 0.25F, 0.55F);
        this.leftArm.yRot = Mth.lerp(swing, 0.15F, -0.35F);
        this.leftArm.zRot = Mth.lerp(swing, -0.32F, -0.55F);
    }
}
