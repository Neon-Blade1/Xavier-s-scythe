public class ScytheClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (var sp = ctx.worldBuilder().create()) {
            sp.getConnection().waitForChunksRender();
            ctx.takeScreenshot("scythe-view");
        }
    }
}
