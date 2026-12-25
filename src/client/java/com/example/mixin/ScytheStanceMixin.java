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
    private static final float DRAW_SECONDS = 0.42F;
    private static final Map<UUID, StanceState> STATES = new HashMap<>();

    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Unique
    private static final class StanceState {
        boolean held;
        boolean throwValid;
        int slot = -1;
        long tick = -1L;
        long nanos;
        float blend;
        float drawProgress = -1.0F;
        float catchStart = -1.0F;
    }

    @Unique
    private void soulscythe$lerp(
            float w,
            float fromYaw, float fromPitch,
            ModelPart mainArm, float fmX, float fmY, float fmZ,
            ModelPart offArm, float foX, float foY, float foZ,
            float toYaw, float toPitch,
            float tmX, float tmY, float tmZ,
            float toX, float toY, float toZ
    ) {
        float nextYaw = Mth.lerp(w, fromYaw, toYaw);
        this.body.yRot = nextYaw;
        this.body.xRot = Mth.lerp(w, fromPitch, toPitch);
        this.head.yRot -= (nextYaw - fromYaw);
        mainArm.xRot = Mth.lerp(w, fmX, tmX);
        mainArm.yRot = Mth.lerp(w, fmY, tmY);
        mainArm.zRot = Mth.lerp(w, fmZ, tmZ);
        offArm.xRot = Mth.lerp(w, foX, toX);
        offArm.yRot = Mth.lerp(w, foY, toY);
        offArm.zRot = Mth.lerp(w, foZ, toZ);
    }

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void soulscythe$updateStance(T renderState, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            STATES.clear();
            return;
        }
        if (!(renderState instanceof AvatarRenderState avatar)
                || !(mc.level.getEntity(avatar.id) instanceof Player player)
                || player.isSwimming()
                || player.isFallFlying()) {
            return;
        }

        StanceState st = STATES.computeIfAbsent(player.getUUID(), id -> new StanceState());
        long now = System.nanoTime();
        float dt = (mc.isPaused() || st.nanos == 0L || now <= st.nanos)
                ? 0.0F : Mth.clamp((now - st.nanos) / 1_000_000_000.0F, 0.0F, 0.1F);
        st.nanos = now;

        int selected = player.getInventory().getSelectedSlot();
        boolean main = player.getMainHandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean off = player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM);
        boolean holding = main || off;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float cdLeft = player.getCooldowns().getCooldownPercent(new ItemStack(SoulScytheMod.SCYTHE_ITEM), pt);
        float elapsed = 1.0F - cdLeft;

        boolean canThrow = holding
                || (st.slot == selected && player.getMainHandItem().isEmpty())
                || (st.slot == 40 && player.getOffhandItem().isEmpty());

        long tick = mc.level.getGameTime();
        if (st.tick != tick) {
            st.tick = tick;
            boolean sameSlot = (main && st.slot == selected) || (off && st.slot == 40);
            if (!st.held && holding && sameSlot && cdLeft > 0.0F && elapsed >= THROW_WINDOW) {
                st.catchStart = elapsed;
                st.drawProgress = -1.0F;
                st.blend = 1.0F;
            } else if (!st.held && holding) {
                st.drawProgress = 0.0F;
                st.blend = 1.0F;
            } else if (!holding) {
                st.catchStart = -1.0F;
                st.drawProgress = -1.0F;
            } else if (cdLeft <= 0.0F) {
                st.catchStart = -1.0F;
            }
            if (main) {
                st.slot = selected;
            } else if (off) {
                st.slot = 40;
            }
            st.held = holding;
            st.throwValid = cdLeft > 0.0F && elapsed < THROW_WINDOW && canThrow;
        }

        boolean left = renderState.mainArm == HumanoidArm.LEFT;
        float s = left ? -1.0F : 1.0F;
        ModelPart mainArm = left ? this.leftArm : this.rightArm;
        ModelPart offArm = left ? this.rightArm : this.leftArm;

        float vYaw = this.body.yRot;
        float vPitch = this.body.xRot;
        float vmX = mainArm.xRot;
        float vmY = mainArm.yRot;
        float vmZ = mainArm.zRot;
        float voX = offArm.xRot;
        float voY = offArm.yRot;
        float voZ = offArm.zRot;

        float move = Mth.clamp(renderState.walkAnimationSpeed, 0.0F, 1.0F);
        float stride = Mth.cos(renderState.walkAnimationPos * 0.6662F) * move;
        float bob = Mth.abs(Mth.sin(renderState.walkAnimationPos * 0.6662F)) * move;
        float air = player.onGround() ? 0.0F : Mth.clamp((float) player.getDeltaMovement().y * 0.35F, -0.18F, 0.18F);

        float idleYaw = (-0.14F + stride * 0.14F) * s;
        float idlePitch = vPitch + move * 0.10F + bob * 0.04F;
        float imX = -0.68F + move * 0.14F + bob * 0.10F - air * 0.35F;
        float imY = (-0.18F - stride * 0.08F) * s;
        float imZ = (0.16F + bob * 0.06F) * s;
        float ioX = 0.14F - stride * 0.70F - air * 0.45F;
        float ioY = 0.08F * s;
        float ioZ = (-0.12F - move * 0.06F) * s;

        if (st.throwValid && cdLeft > 0.0F && elapsed < THROW_WINDOW) {
            float p = Mth.clamp(elapsed / THROW_WINDOW, 0.0F, 1.0F);
            float slash = p < 0.30F ? Mth.lerp(p / 0.30F, 0.0F, -1.0F)
                    : (p < 0.70F ? Mth.lerp((p - 0.30F) / 0.40F, -1.0F, 1.0F) : Mth.lerp((p - 0.70F) / 0.30F, 1.0F, 0.0F));
            soulscythe$lerp(Mth.sin(p * Mth.PI),
                    holding ? idleYaw : vYaw, holding ? idlePitch : vPitch,
                    mainArm, holding ? imX : vmX, holding ? imY : vmY, holding ? imZ : vmZ,
                    offArm, holding ? ioX : voX, holding ? ioY : voY, holding ? ioZ : voZ,
                    slash * 0.48F * s, vPitch + 0.08F + move * 0.06F,
                    -1.15F, slash * 0.75F * s, slash * 0.30F * s,
                    0.26F, -slash * 0.24F * s, -0.18F * s);
            return;
        }

        if (holding && st.drawProgress >= 0.0F) {
            st.drawProgress = Math.min(1.0F, st.drawProgress + dt / DRAW_SECONDS);
            if (st.drawProgress < 1.0F) {
                float reachYaw = -0.34F * s;
                float reachPitch = vPitch - 0.04F + move * 0.06F;
                if (st.drawProgress < 0.45F) {
                    float t = Mth.sin((st.drawProgress / 0.45F) * Mth.HALF_PI);
                    soulscythe$lerp(t, vYaw, vPitch,
                            mainArm, vmX, vmY, vmZ, offArm, voX, voY, voZ,
                            reachYaw, reachPitch,
                            -1.75F, -0.38F * s, 0.42F * s,
                            0.22F, 0.16F * s, -0.22F * s);
                } else {
                    float t = Mth.sin(((st.drawProgress - 0.45F) / 0.55F) * Mth.HALF_PI);
                    soulscythe$lerp(t, reachYaw, reachPitch,
                            mainArm, -1.75F, -0.38F * s, 0.42F * s,
                            offArm, 0.22F, 0.16F * s, -0.22F * s,
                            idleYaw, idlePitch, imX, imY, imZ, ioX, ioY, ioZ);
                }
                return;
            }
            st.drawProgress = -1.0F;
        }

        if (holding && st.catchStart >= 0.0F && (elapsed - st.catchStart) < CATCH_WINDOW) {
            float p = Mth.clamp((elapsed - st.catchStart) / CATCH_WINDOW, 0.0F, 1.0F);
            soulscythe$lerp(Mth.sin(p * Mth.PI),
                    idleYaw, idlePitch, mainArm, imX, imY, imZ, offArm, ioX, ioY, ioZ,
                    0.24F * s, vPitch + 0.05F + move * 0.04F,
                    -1.08F, 0.34F * s, 0.24F * s,
                    0.20F, -0.14F * s, -0.16F * s);
            return;
        }

        st.blend = holding
                ? Math.min(1.0F, st.blend + dt / EQUIP_SECONDS)
                : Math.max(0.0F, st.blend - dt / EQUIP_SECONDS);
        if (st.blend > 0.0F) {
            soulscythe$lerp(st.blend, vYaw, vPitch,
                    mainArm, vmX, vmY, vmZ, offArm, voX, voY, voZ,
                    idleYaw, idlePitch, imX, imY, imZ, ioX, ioY, ioZ);
        }
    }
}
