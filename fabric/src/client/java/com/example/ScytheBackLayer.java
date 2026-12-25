package com.example;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

public class ScytheBackLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Map<Integer, ItemStack> SYNCED_BACK_SCYTHES = new HashMap<>();
    private static final Map<Integer, DrawFlight> DRAW_FLIGHTS = new HashMap<>();

    private static final float FLY_SECONDS = 0.18F;

    // Blockbench Display sliders converted from 1/16 block units to blocks
    private static final float BACK_TRANSLATE_X = -0.4375F;   // -7.0 / 16.0
    private static final float BACK_TRANSLATE_Y = 1.328125F;  // 21.25 / 16.0
    private static final float BACK_TRANSLATE_Z = 0.140625F;  // 2.25 / 16.0 (pressed flush against hoodie back)

    private static final float BACK_ROT_X = -110.48F;
    private static final float BACK_ROT_Y = -5.74F;
    private static final float BACK_ROT_Z = 179.97F;

    private static final float BACK_SCALE = 3.53F;

    private final ItemModelResolver itemModelResolver;
    private final ItemStackRenderState scytheRenderState = new ItemStackRenderState();

    private static final class DrawFlight {
        boolean wasOnBack;
        ItemStack lastBackStack = ItemStack.EMPTY;
        float progress = 1.0F;
        long lastNanos;
        boolean toRightSide = true;
    }

    public ScytheBackLayer(
            RenderLayerParent<AvatarRenderState, PlayerModel> renderer,
            ItemModelResolver itemModelResolver
    ) {
        super(renderer);
        this.itemModelResolver = itemModelResolver;
    }

    public static void updateSyncedScythe(int playerEntityId, ItemStack stack) {
        if (stack.isEmpty()) {
            SYNCED_BACK_SCYTHES.remove(playerEntityId);
        } else {
            SYNCED_BACK_SCYTHES.put(playerEntityId, stack.copy());
        }
    }

    public static void clearSyncedScythes() {
        SYNCED_BACK_SCYTHES.clear();
        DRAW_FLIGHTS.clear();
    }

    @Override
    public void submit(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int lightCoords,
            AvatarRenderState state,
            float yRot,
            float xRot
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        ItemStack backScythe;
        Entity renderOwner;
        if (mc.player != null && mc.player.getId() == state.id) {
            backScythe = SoulScytheMod.findSheathedScythe(mc.player);
            renderOwner = mc.player;
        } else {
            backScythe = SYNCED_BACK_SCYTHES.getOrDefault(state.id, ItemStack.EMPTY);
            renderOwner = mc.level.getEntity(state.id);
        }

        if (renderOwner == null) {
            return;
        }

        DrawFlight flight = DRAW_FLIGHTS.computeIfAbsent(state.id, id -> new DrawFlight());
        long now = System.nanoTime();
        float dt = (mc.isPaused() || flight.lastNanos == 0L || now <= flight.lastNanos)
                ? 0.0F : Mth.clamp((now - flight.lastNanos) / 1_000_000_000.0F, 0.0F, 0.1F);
        flight.lastNanos = now;

        boolean onBack = !backScythe.isEmpty();
        ItemStack stackToDraw = ItemStack.EMPTY;
        float flyT = 0.0F;

        if (onBack) {
            flight.wasOnBack = true;
            flight.lastBackStack = backScythe.copy();
            flight.progress = 1.0F;
            stackToDraw = backScythe;
        } else if (renderOwner instanceof Player player) {
            boolean inMain = player.getMainHandItem().is(SoulScytheMod.SCYTHE_ITEM);
            boolean inOff = player.getOffhandItem().is(SoulScytheMod.SCYTHE_ITEM);
            if (inMain || inOff) {
                if (flight.wasOnBack) {
                    boolean mainIsRight = state.mainArm == HumanoidArm.RIGHT;
                    flight.toRightSide = inMain ? mainIsRight : !mainIsRight;
                    flight.progress = 0.0F;
                    flight.wasOnBack = false;
                }
                if (flight.progress < 1.0F) {
                    flight.progress = Math.min(1.0F, flight.progress + dt / FLY_SECONDS);
                    float inv = 1.0F - flight.progress;
                    flyT = 1.0F - (inv * inv);
                    stackToDraw = !flight.lastBackStack.isEmpty()
                            ? flight.lastBackStack
                            : (inMain ? player.getMainHandItem() : player.getOffhandItem());
                }
            } else {
                flight.wasOnBack = false;
                flight.progress = 1.0F;
            }
        } else {
            flight.wasOnBack = false;
            flight.progress = 1.0F;
        }

        if (stackToDraw.isEmpty()) {
            return;
        }

        itemModelResolver.updateForNonLiving(
                this.scytheRenderState,
                stackToDraw,
                ItemDisplayContext.FIXED,
                renderOwner
        );

        float side = flight.toRightSide ? -0.36F : 0.36F;
        float tx = Mth.lerp(flyT, BACK_TRANSLATE_X, side);
        float ty = Mth.lerp(flyT, BACK_TRANSLATE_Y, 0.56F);
        float tz = Mth.lerp(flyT, BACK_TRANSLATE_Z, -0.34F);
        float rx = Mth.lerp(flyT, BACK_ROT_X, -35.0F);
        float ry = Mth.lerp(flyT, BACK_ROT_Y, flight.toRightSide ? 75.0F : -75.0F);
        float rz = Mth.lerp(flyT, BACK_ROT_Z, 180.0F);
        float scale = Mth.lerp(flyT, BACK_SCALE, 1.35F);

        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(tx, ty, tz);
        poseStack.mulPose(Axis.YP.rotationDegrees(ry));
        poseStack.mulPose(Axis.XP.rotationDegrees(rx));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
        poseStack.scale(scale, scale, scale);
        this.scytheRenderState.submit(
                poseStack,
                collector,
                lightCoords,
                OverlayTexture.NO_OVERLAY,
                state.outlineColor
        );
        poseStack.popPose();
    }
}
