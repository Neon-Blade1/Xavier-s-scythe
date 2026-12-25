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
    private static final float THROW_WINDOW = 0.22F;
    private static final float CATCH_WINDOW = 0.14F;
    private static final float EQUIP_SECONDS = 0.28F;
    private static final float BACK_DRAW_SECONDS = 0.42F;

    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Unique private static final Map<UUID, Integer> LAST_SLOT = new HashMap<>();
    @Unique private static final Map<UUID, Boolean> WAS_HOLDING = new HashMap<>();
    @Unique private static final Map<UUID, Float> CATCH_START = new HashMap<>();
    @Unique private static final Map<UUID, Boolean> THROW_ACTIVE = new HashMap<>();
    @Unique private static final Map<UUID, Float> EQUIP_BLEND = new HashMap<>();
    @Unique private static final Map<UUID, Float> BACK_DRAW_PROGRESS = new HashMap<>();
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
            BACK_DRAW_PROGRESS.clear();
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
            boolean isCatch = !was && holding && sameSlot && cdLeft > 0.0F && elapsed >= THROW_WINDOW;
            if (isCatch) {
                CATCH_START.put(uuid, elapsed);
                EQUIP_BLEND.put(uuid, 1.0F);
                BACK_DRAW_PROGRESS.remove(uuid);
            } else if (!was && holding) {
                BACK_DRAW_PROGRESS.put(uuid, 0.0F);
                EQUIP_BLEND.put(uuid, 1.0F);
            } else if (!holding) {
                CATCH_START.remove(uuid);
                BACK_DRAW_PROGRESS.remove(uuid);
            } else if (cdLeft <= 0.0F) {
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
        float air = player.onGround() ? 0.0F : Mth.clamp((float) player.getDeltaMovement().y * 0.35F, -0.18F, 0.18F);

        // Relaxed shoulder-ready stance that works with Blockbench's display pose
        float wYaw = (-0.14F + stride * 0.14F) * m;
        float wPitch = vPitch + move * 0.10F + bob * 0.04F;
        float wwX = -0.68F + move * 0.14F + bob * 0.10F - air * 0.35F;
        float wwY = (-0.18F - stride * 0.08F) * m;
        float wwZ = (0.16F + bob * 0.06F) * m;
        float wfX = 0.14F - stride * 0.70F - air * 0.45F;
        float wfY = 0.08F * m;
        float wfZ = (-0.12F - move * 0.06F) * m;

        if (Boolean.TRUE.equals(THROW_ACTIVE.get(uuid)) && cdLeft > 0.0F && elapsed < THROW_WINDOW) {
            float p = Mth.clamp(elapsed / THROW_WINDOW, 0.0F, 1.0F);
            float slash = p < 0.30F ? Mth.lerp(p / 0.30F, 0.0F, -1.0F)
                    : (p < 0.70F ? Mth.lerp((p - 0.30F) / 0.40F, -1.0F, 1.0F) : Mth.lerp((p - 0.70F) / 0.30F, 1.0F, 0.0F));
            soulscythe$applyPose(Mth.sin(p * Mth.PI),
                    holding ? wYaw : vYaw, holding ? wPitch : vPitch,
                    wArm, holding ? wwX : vwX, holding ? wwY : vwY, holding ? wwZ : vwZ,
                    fArm, holding ? wfX : vfX, holding ? wfY : vfY, holding ? wfZ : vfZ,
                    slash * 0.48F * m, vPitch + 0.08F + move * 0.06F,
                    -1.15F, slash * 0.75F * m, slash * 0.30F * m,
                    0.26F, -slash * 0.24F * m, -0.18F * m);
            return;
        }

        Float drawProgress = BACK_DRAW_PROGRESS.get(uuid);
        if (holding && drawProgress != null) {
            float next = Math.min(1.0F, drawProgress + dt / BACK_DRAW_SECONDS);
            if (next < 1.0F) {
                BACK_DRAW_PROGRESS.put(uuid, next);
                // Phase 1 (0.0 -> 0.45): reach back over the shoulder without flipping past the head
                // Phase 2 (0.45 -> 1.0): bring smoothly forward into the relaxed rest stance
                float reachYaw = -0.34F * m;
                float reachPitch = vPitch - 0.04F + move * 0.06F;
                float reachWX = -1.75F;
                float reachWY = -0.38F * m;
                float reachWZ = 0.42F * m;
                float reachFX = 0.22F;
                float reachFY = 0.16F * m;
                float reachFZ = -0.22F * m;

                if (next < 0.45F) {
                    float t = Mth.sin((next / 0.45F) * Mth.HALF_PI);
                    soulscythe$applyPose(t,
                            vYaw, vPitch, wArm, vwX, vwY, vwZ, fArm, vfX, vfY, vfZ,
                            reachYaw, reachPitch,
                            reachWX, reachWY, reachWZ,
                            reachFX, reachFY, reachFZ);
                } else {
                    float t = Mth.sin(((next - 0.45F) / 0.55F) * Mth.HALF_PI);
                    soulscythe$applyPose(t,
                            reachYaw, reachPitch,
                            wArm, reachWX, reachWY, reachWZ,
                            fArm, reachFX, reachFY, reachFZ,
                            wYaw, wPitch,
                            wwX, wwY, wwZ,
                            wfX, wfY, wfZ);
                }
                return;
            }
