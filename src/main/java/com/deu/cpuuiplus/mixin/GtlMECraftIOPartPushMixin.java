package com.deu.cpuuiplus.mixin;

import appeng.api.crafting.IPatternDetails;
import com.deu.cpuuiplus.server.CpuPushObserver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports the result of GTL's batch push into an ME crafting IO part.
 *
 * <p>GTL calls {@code pushPattern(IPatternDetails, long)} directly around AE2's
 * executeCrafting override, so AE2's own return value is not observable at the
 * CPU call site. The class is optional so the mod still loads without GTL, and
 * {@code require = 0} keeps a changed GTL signature from blocking startup.</p>
 */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEMolecularAssemblerIOPartMachine",
        remap = false)
public abstract class GtlMECraftIOPartPushMixin {

    @Inject(method = "pushPattern(Lappeng/api/crafting/IPatternDetails;J)Z",
            at = @At("RETURN"), require = 0, remap = false)
    private void cpuuiplus$recordPush(IPatternDetails pattern, long remaining,
                                      CallbackInfoReturnable<Boolean> cir) {
        CpuPushObserver.record(pattern, cir.getReturnValueZ());
    }
}
