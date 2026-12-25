package com.soulscythe.mixin;

import com.soulscythe.SoulScytheMod;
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
    private static final float THROW_WINDOW = 0.10F;
    private static final float CATCH_WINDOW = 0.04F;
    private static final float EQUIP_SECONDS = 0.20F;

    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Unique private static final Map<UUID, Integer> LAST_SLOT = new HashMap<>();
    @Unique private static final Map<UUID, Boolean> WAS_HOLDING = new HashMap<>();
    @Unique private static final Map<UUID, Float> CATCH_START = new HashMap<>();
    @Unique private static final Map<UUID, Boolean> THROW_ACTIVE = new HashMap<>();
    @Unique private static final Map<UUID, Float> EQUIP_BLEND = new HashMap<>();
    @Unique private static final Map<UUID, Long> LAST_NANOS = new HashMap<>();
    @Unique private static final Map<UUID, Long> LAST_TICK = new HashMap<>();

    @Unique
    private void soulscythe$applyPose(
            float blend, float vYaw, float vPitch,
            ModelPart wArm, float vwX, float vwY, float vwZ,
            ModelPart fArm, float vfX, float vfY, float vfZ,
            float tYaw, float tPitch,
            float twX, float twY, float twZ,
            float tfX, float tfY, float tfZ
    ) {
        float bodyYaw = Mth.lerp(blend, vYaw, tYaw);
        this.body.yRot = bodyYaw;
        this.body.xRot = Mth.lerp(blend, vPitch, tPitch);
        this.head.yRot -= (bodyYaw - vYaw);
        wArm.xRot = Mth.lerp(blend, vwX, twX);
        wArm.yRot = Mth.lerp(blend, vwY, twY);
        wArm.zRot = Mth.lerp(blend, vwZ, twZ);
        fArm.xRot = Mth.lerp(blend, vfX, tfX);
        fArm.yRot = Mth.lerp(blend, vfY, tfY);
        fArm.zRot = Mth.lerp(blend, vfZ, tfZ);
    }

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void soulscythe$applyEquipStance(T state, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            LAST_SLOT.clear();
            WAS_HOLDING.clear();
            CATCH_START.clear();
            THROW_ACTIVE.clear();
            EQUIP_BLEND.clear();
            LAST_NANOS.clear();
            LAST_TICK.clear();
            return;
        }
        if (!(state instanceof AvatarRenderState avatarState)
                || !(mc.level.getEntity(avatarState.id) instanceof Player player)
                || player.isSwimming() || player.isFallFlying()) {
            return;
        }

        UUID uuid = player.getUUID();
        long now = System.nanoTime();
        Long prevNanos = LAST_NANOS.put(uuid, now);
        float dt = (mc.isPaused() || prevNanos == null || now <= prevNanos)
                ? 0.0F : Mth.clamp((now - prevNanos) / 1_000_000_000.0F, 0.0F, 0.1F);

        int slot = player.getInventory().getSelectedSlot();
        boolean main = player.getMainHandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean off = player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean holding = main || off;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float cdLeft = player.getCooldowns().getCooldownPercent(new ItemStack(SoulScytheMod.SCYTHE_ITEM), pt);
        float elapsed = 1.0F - cdLeft;

        Integer lastSlot = LAST_SLOT.get(uuid);
        boolean validThrow = holding
                || (lastSlot != null && lastSlot == slot && player.getMainHandItem().isEmpty())
                || (lastSlot != null && lastSlot == 40 && player.getOffhandItem().isEmpty());

        long tick = mc.level.getGameTime();
        Long prevTick = LAST_TICK.put(uuid, tick);
        if (prevTick == null || prevTick != tick) {
            boolean was = Boolean.TRUE.equals(WAS_HOLDING.get(uuid));
            boolean sameSlot = lastSlot != null && ((main && lastSlot == slot) || (off && lastSlot == 40));
            if (!was && holding && sameSlot && cdLeft > 0.0F && elapsed >= THROW_WINDOW) {
                CATCH_START.put(uuid, elapsed);
                EQUIP_BLEND.put(uuid, 1.0F);
            } else if (!holding || cdLeft <= 0.0F) {
                CATCH_START.remove(uuid);
            }
            if (main) LAST_SLOT.put(uuid, slot);
            else if (off) LAST_SLOT.put(uuid, 40);
            WAS_HOLDING.put(uuid, holding);

            if (cdLeft > 0.0F && elapsed < THROW_WINDOW) {
                Boolean active = THROW_ACTIVE.get(uuid);
                THROW_ACTIVE.put(uuid, active == null ? validThrow : (active && validThrow));
            } else {
                THROW_ACTIVE.remove(uuid);
            }
        }

        boolean left = state.mainArm == HumanoidArm.LEFT;
        float m = left ? -1.0F : 1.0F;
        ModelPart wArm = left ? this.leftArm : this.rightArm;
        ModelPart fArm = left ? this.rightArm : this.leftArm;
        float vYaw = this.body.yRot, vPitch = this.body.xRot;
        float vwX = wArm.xRot, vwY = wArm.yRot, vwZ = wArm.zRot;
        float vfX = fArm.xRot, vfY = fArm.yRot, vfZ = fArm.zRot;

        float move = Mth.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        float stride = Mth.cos(state.walkAnimationPos * 0.6662F) * move;
        float bob = Mth.abs(Mth.sin(state.walkAnimationPos * 0.6662F)) * move;
        float air = player.onGround() ? 0.0F : Mth.clamp((float) player.getDeltaMovement().y * 0.45F, -0.22F, 0.22F);

        float wYaw = (-0.22F + stride * 0.22F) * m;
        float wPitch = vPitch + move * 0.20F + bob * 0.08F;
        float wwX = -2.25F + move * 0.24F + bob * 0.22F - air * 0.55F;
        float wwY = (-0.25F - stride * 0.14F) * m;
        float wwZ = (0.35F + bob * 0.14F + Math.abs(air) * 0.25F) * m;
        float wfX = 0.25F - stride * 0.95F - air * 0.75F;
        float wfY = 0.15F * m;
        float wfZ = (-0.32F - move * 0.12F - Math.abs(air) * 0.35F) * m;

        if (Boolean.TRUE.equals(THROW_ACTIVE.get(uuid)) && cdLeft > 0.0F && elapsed < THROW_WINDOW) {
            float p = Mth.clamp(elapsed / THROW_WINDOW, 0.0F, 1.0F);
            float slash = p < 0.30F ? Mth.lerp(p / 0.30F, 0.0F, -1.0F)
                    : (p < 0.70F ? Mth.lerp((p - 0.30F) / 0.40F, -1.0F, 1.0F) : Mth.lerp((p - 0.70F) / 0.30F, 1.0F, 0.0F));
            soulscythe$applyPose(Mth.sin(p * Mth.PI),
                    holding ? wYaw : vYaw, holding ? wPitch : vPitch,
                    wArm, holding ? wwX : vwX, holding ? wwY : vwY, holding ? wwZ : vwZ,
                    fArm, holding ? wfX : vfX, holding ? wfY : vfY, holding ? wfZ : vfZ,
                    slash * 0.70F * m, vPitch + 0.12F + move * 0.10F,
                    -1.48F, slash * 1.12F * m, slash * 0.48F * m,
                    0.42F, -slash * 0.35F * m, -0.35F * m);
            return;
        }

        float eq = EQUIP_BLEND.getOrDefault(uuid, 0.0F);
        eq = holding ? Math.min(1.0F, eq + dt / EQUIP_SECONDS) : Math.max(0.0F, eq - dt / EQUIP_SECONDS);
        if (eq <= 0.0001F && !holding) {
            EQUIP_BLEND.remove(uuid);
            return;
        }
        EQUIP_BLEND.put(uuid, eq);

        float swing = Mth.sin(Mth.sqrt(Mth.clamp(state.attackTime, 0.0F, 1.0F)) * Mth.PI);
        float tYaw = Mth.lerp(swing, wYaw, 0.55F * m);
        float tPitch = Mth.lerp(swing, wPitch, vPitch + 0.08F);
        float twX = Mth.lerp(swing, wwX, -1.35F);
        float twY = Mth.lerp(swing, wwY, 0.85F * m);
        float twZ = Mth.lerp(swing, wwZ, -0.65F * m);
        float tfX = Mth.lerp(swing, wfX, 0.55F);
        float tfY = Mth.lerp(swing, wfY, -0.35F * m);
        float tfZ = Mth.lerp(swing, wfZ, -0.55F * m);

        Float catchStart = CATCH_START.get(uuid);
        if (catchStart != null) {
            float cp = (elapsed - catchStart) / CATCH_WINDOW;
            if (cp >= 0.0F && cp < 1.0F) {
                float dip = Mth.sin(cp * Mth.PI) * 0.28F;
                soulscythe$applyPose(Mth.sin(cp * Mth.HALF_PI),
                        vYaw, vPitch, wArm, vwX, vwY, vwZ, fArm, vfX, vfY, vfZ,
                        tYaw, tPitch + dip * 0.25F, twX + dip, twY, twZ, tfX, tfY, tfZ);
                return;
            }
            CATCH_START.remove(uuid);
        }

        soulscythe$applyPose(Mth.sin(eq * Mth.HALF_PI),
                vYaw, vPitch, wArm, vwX, vwY, vwZ, fArm, vfX, vfY, vfZ,
                tYaw, tPitch, twX, twY, twZ, tfX, tfY, tfZ);
    }
}
