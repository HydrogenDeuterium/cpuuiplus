package com.deu.cpuuiplus.client;

import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Feeds the screen events into the CPU status and crafting plan overlays.
 * Registered on the Forge bus; every handler bails out for other screens.
 */
@Mod.EventBusSubscriber(modid = CpuUiPlus.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientScreenEvents {

    private ClientScreenEvents() {
    }

    private static CpuUiState cpuUiFor(Screen screen) {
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

    private static PlanUiState planUiFor(Screen screen) {
        if (!(screen instanceof PlanScreenAccess access) || !CpuUiConfig.enabled()) {
            return null;
        }
        PlanUiState ui = access.cpuuiplus$ui();
        if (ui == null) {
            ui = new PlanUiState(access);
            access.cpuuiplus$setUi(ui);
        }
        return ui;
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof CpuUiScreenAccess access) {
            CpuTableModel model = access.cpuuiplus$model();
            if (!CpuUiConfig.enabled()) {
                model.setUi(null);
                return;
            }
            // Recreate on every init so a window resize picks up the new height.
            model.setUi(new CpuUiState(model, access));
        } else if (screen instanceof PlanScreenAccess access) {
            access.cpuuiplus$setUi(CpuUiConfig.enabled() ? new PlanUiState(access) : null);
        } else {
            return;
        }
        CpuUiPlus.debug("screen init: {} {}x{}", screen.getClass().getName(),
                screen.width, screen.height);
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        CpuUiState cpu = cpuUiFor(screen);
        if (cpu != null) {
            cpu.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(),
                    event.getPartialTick());
            return;
        }
        PlanUiState plan = planUiFor(screen);
        if (plan != null) {
            plan.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(),
                    event.getPartialTick());
        }
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen screen = event.getScreen();
        CpuUiState cpu = cpuUiFor(screen);
        if (cpu != null && cpu.handleClick(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
            return;
        }
        PlanUiState plan = planUiFor(screen);
        if (plan != null && plan.handleClick(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        Screen screen = event.getScreen();
        CpuUiState cpu = cpuUiFor(screen);
        if (cpu != null && cpu.handleKey(event.getKeyCode(), event.getScanCode(), event.getModifiers())) {
            event.setCanceled(true);
            return;
        }
        PlanUiState plan = planUiFor(screen);
        if (plan != null && plan.handleKey(event.getKeyCode(), event.getScanCode(), event.getModifiers())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onCharTyped(ScreenEvent.CharacterTyped.Pre event) {
        Screen screen = event.getScreen();
        CpuUiState cpu = cpuUiFor(screen);
        if (cpu != null && cpu.handleChar(event.getCodePoint(), event.getModifiers())) {
            event.setCanceled(true);
            return;
        }
        PlanUiState plan = planUiFor(screen);
        if (plan != null && plan.handleChar(event.getCodePoint(), event.getModifiers())) {
            event.setCanceled(true);
        }
    }
}
