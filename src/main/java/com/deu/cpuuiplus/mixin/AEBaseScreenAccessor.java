package com.deu.cpuuiplus.mixin;

import appeng.client.gui.AEBaseScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Calls AE2's protected {@code setTextContent} from client mixins that are not
 * subclasses of {@code AEBaseScreen}.
 */
@Mixin(AEBaseScreen.class)
public interface AEBaseScreenAccessor {

    @Invoker("setTextContent")
    void cpuuiplus$setTextContent(String id, Component text);
}
