package com.deu.cpuuiplus.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogic;
import com.deu.cpuuiplus.server.CpuPushObserver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports the result of AE2's standard pattern provider dispatch without
 * changing it.
 */
@Mixin(value = PatternProviderLogic.class, remap = false)
public abstract class PatternProviderPushMixin {

    @Inject(method = "pushPattern", at = @At("RETURN"), remap = false)
    private void cpuuiplus$recordPush(IPatternDetails pattern, KeyCounter[] inputs,
                                      CallbackInfoReturnable<Boolean> cir) {
        CpuPushObserver.record(pattern, cir.getReturnValueZ());
    }
}
