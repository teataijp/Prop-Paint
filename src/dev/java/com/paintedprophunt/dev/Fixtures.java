package com.paintedprophunt.dev;

/** Calls every module's fixture class. Each module owns one file named (Module)Tests. */
final class Fixtures {
    private Fixtures() {}
    static void registerAll() {
        SmokeTests.register();
        for (String c : new String[]{"Tour", "PerfTests", "HarnessTests", "GameTests", "MapTests", "MapMuseumTests", "MapGrandmaTests", "MapClosingTimeTests", "MapDetentionTests", "MapRideTests", "SceneryTests", "FormTests", "CanvasTests", "RenderTests", "PaintTests", "EditorTests", "SeekerTests", "CameraTests", "UiTests", "LobbyTests", "TauntTests", "RemainsTests", "ViewTests", "ScenarioTests", "ReviewTests", "MatchTests", "StopTests"}) {
            try { Class.forName("com.paintedprophunt.dev." + c).getMethod("register").invoke(null); }
            catch (ClassNotFoundException ignored) {}
            catch (ReflectiveOperationException e) { throw new RuntimeException(c, e); }
        }
    }
}
