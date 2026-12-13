package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;

/**
 * One task of the running CPU job that consumes a material.
 *
 * @param target the primary output of the consuming task / recipe
 * @param amount how much of the material that task still needs
 */
public record Consumer(AEKey target, long amount) {
}
