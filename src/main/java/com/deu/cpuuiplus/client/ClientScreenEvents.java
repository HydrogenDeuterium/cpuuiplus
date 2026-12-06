package com.deu.cpuuiplus.client;

import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Feeds the screen events into the CPU status UI strip. Registered on the
 * Forge bus; every handler bails out for screens that are not crafting CPU
 * screens.
 */
@Mod.EventBusSubscriber(modid = CpuUiPlus.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientScreenEvents {

    private ClientScreenEvents() {
    }

    private static CpuUiState uiFor(Screen screen) {
        if (!(screen instanceof CpuUiScreenAccess access) || !CpuUiConfig.enabled()) {
            return null;
        }
        CpuTableModel model = access.cpuuiplus$model();
        CpuUiState ui = model.ui();
        if (ui == null) {
            ui = new CpuUiState(model, access);
            model.setUi(ui);
        }
        return ui;
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CpuUiScreenAccess access)) {
            return;
        }
        CpuTableModel model = access.cpuuiplus$model();
        if (!CpuUiConfig.enabled()) {
            model.setUi(null);
            return;
        }
        // Recreate on every init so a window resize picks up the new height.
        model.setUi(new CpuUiState(model, access));
        CpuUiPlus.debug("screen init: {} {}x{}", event.getScreen().getClass().getName(),
                event.getScreen().width, event.getScreen().height);
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        CpuUiState ui = uiFor(event.getScreen());
        if (ui == null) {
            return;
        }
        ui.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(),
                event.getPartialTick());
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        CpuUiState ui = uiFor(event.getScreen());
        if (ui == null) {
            return;
        }
        if (ui.handleClick(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        CpuUiState ui = uiFor(event.getScreen());
        if (ui == null) {
            return;
        }
        if (ui.handleKey(event.getKeyCode(), event.getScanCode(), event.getModifiers())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onCharTyped(ScreenEvent.CharacterTyped.Pre event) {
        CpuUiState ui = uiFor(event.getScreen());
        if (ui == null) {
            return;
        }
        if (ui.handleChar(event.getCodePoint(), event.getModifiers())) {
            event.setCanceled(true);
        }
    }
}
