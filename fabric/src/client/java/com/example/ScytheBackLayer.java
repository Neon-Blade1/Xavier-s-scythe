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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

public class ScytheBackLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Map<Integer, ItemStack> SYNCED_BACK_SCYTHES = new HashMap<>();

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

        if (backScythe.isEmpty() || renderOwner == null) {
            return;
        }

        itemModelResolver.updateForNonLiving(
                this.scytheRenderState,
                backScythe,
                ItemDisplayContext.FIXED,
                renderOwner
        );

        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(BACK_TRANSLATE_X, BACK_TRANSLATE_Y, BACK_TRANSLATE_Z);
        poseStack.mulPose(Axis.YP.rotationDegrees(BACK_ROT_Y));
        poseStack.mulPose(Axis.XP.rotationDegrees(BACK_ROT_X));
        poseStack.mulPose(Axis.ZP.rotationDegrees(BACK_ROT_Z));
        poseStack.scale(BACK_SCALE, BACK_SCALE, BACK_SCALE);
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
