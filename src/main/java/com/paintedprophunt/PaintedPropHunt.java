package com.paintedprophunt;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/** Common entry point. Each module registers its own content, payloads and event listeners. */
@Mod(PaintedPropHunt.MODID)
public final class PaintedPropHunt {
    public static final String MODID = "paintedprophunt";
    public static final Logger LOG = LogUtils.getLogger();

    public PaintedPropHunt(IEventBus modBus, ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, com.paintedprophunt.api.Config.SPEC, com.paintedprophunt.api.Config.FILE);
        com.paintedprophunt.map.MapModule.init(modBus);
        com.paintedprophunt.scenery.SceneryModule.init(modBus);
        com.paintedprophunt.game.GameModule.init(modBus);
        com.paintedprophunt.form.FormModule.init(modBus);
        com.paintedprophunt.paint.PaintModule.init(modBus);
        com.paintedprophunt.render.RenderModule.init(modBus);
        com.paintedprophunt.editor.EditorModule.init(modBus);
        com.paintedprophunt.seeker.SeekerModule.init(modBus);
        com.paintedprophunt.camera.CameraModule.init(modBus);
        com.paintedprophunt.ui.UiModule.init(modBus);
        com.paintedprophunt.lobby.LobbyModule.init(modBus);
        com.paintedprophunt.taunt.TauntModule.init(modBus);
        com.paintedprophunt.remains.RemainsModule.init(modBus);
        com.paintedprophunt.view.ViewModule.init(modBus);
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) com.paintedprophunt.client.Wiring.init();
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MODID, path); }
}
