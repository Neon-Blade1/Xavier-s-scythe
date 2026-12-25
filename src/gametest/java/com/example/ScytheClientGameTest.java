package com.example;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;

@SuppressWarnings("UnstableApiUsage")
public class ScytheClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            singleplayer.getConnection().waitForChunksRender();

            // Set clear daytime weather so the blade, redstone wrap, and back sheath read clearly
            singleplayer.getServer().runCommand("time set noon");
            singleplayer.getServer().runCommand("weather clear");

            // Give Xavier's Scythe directly into hotbar slot 0 (selected main hand)
            singleplayer.getServer().runCommand("item replace entity @p hotbar.0 with soulscythe:xaviers_scythe 1");
            context.waitTicks(12);

            // 1. First-person held view (verifies firstperson display transform and held buff HUD icons)
            context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
            context.waitTicks(4);
            context.takeScreenshot("01-scythe-first-person");

            // 2. Third-person back view while held (verifies thirdperson transform and relaxed shoulder stance)
            context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            context.waitTicks(6);
            context.takeScreenshot("02-scythe-held-back");

            // 3. Third-person front view while held (verifies torso yaw, arm pose, and blade silhouette)
            context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(6);
            context.takeScreenshot("03-scythe-held-front");

            // 4. Move scythe from hotbar.0 to hotbar.1 so ScytheBackPayload syncs it onto the player's back
            singleplayer.getServer().runCommand("item replace entity @p hotbar.1 with soulscythe:xaviers_scythe 1");
            singleplayer.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:air");
            context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            context.waitTicks(8);
            context.takeScreenshot("04-scythe-sheathed-back");

            // 5. Equip again, trigger right-click boomerang throw, and capture spinning entity mid-flight
            singleplayer.getServer().runCommand("item replace entity @p hotbar.0 with soulscythe:xaviers_scythe 1");
            singleplayer.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:air");
            context.waitTicks(6);
            context.getInput().holdKeyFor(client -> client.options.keyUse, 2);
            context.waitTicks(4);
            context.takeScreenshot("05-scythe-thrown-midflight");
        }
    }
}
