package com.deu.cpuuiplus.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import com.deu.cpuuiplus.server.CpuPushObserver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports the result of GTL's ME pattern buffer push without changing it.
 * {@code require = 0} degrades observation instead of blocking startup when
 * GTL changes this signature.
 */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine",
        remap = false)
public abstract class GtlMEPatternBufferPushMixin {

    @Inject(method = "pushPattern(Lappeng/api/crafting/IPatternDetails;[Lappeng/api/stacks/KeyCounter;)Z",
            at = @At("RETURN"), require = 0, remap = false)
    private void cpuuiplus$recordPush(IPatternDetails pattern, KeyCounter[] inputs,
                                      CallbackInfoReturnable<Boolean> cir) {
        CpuPushObserver.record(pattern, cir.getReturnValueZ());
    }
}
