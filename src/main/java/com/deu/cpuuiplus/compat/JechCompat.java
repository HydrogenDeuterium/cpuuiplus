package com.deu.cpuuiplus.compat;

import com.deu.cpuuiplus.CpuUiPlus;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Soft integration with Just Enough Characters (jecharacters).
 *
 * <p>Pinyin matching is delegated to JECh's own {@code Match.contains}, so the
 * player's JECh settings (fuzzy sounds, pinyin format) are honoured and we do
 * not have to ship a pinyin table. Everything here is reflective on purpose:
 * when JECh is absent, or a future JECh version moves the class, pinyin simply
 * degrades to the plain substring matcher instead of breaking the screen.</p>
 */
public final class JechCompat {

    private static final String MOD_ID = "jecharacters";
    private static final String MATCH_CLASS = "me.towdium.jecharacters.utils.Match";

    private static boolean initialized;
    private static boolean available;
    private static Method contains;

    private JechCompat() {
    }

    private static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!ModList.get().isLoaded(MOD_ID)) {
            return;
        }
        try {
            Class<?> match = Class.forName(MATCH_CLASS);
            contains = match.getMethod("contains", CharSequence.class, CharSequence.class);
            available = true;
            CpuUiPlus.LOGGER.info(
                    "[cpuuiplus] Just Enough Characters detected, pinyin search enabled");
        } catch (Throwable t) {
            CpuUiPlus.LOGGER.warn(
                    "[cpuuiplus] Just Enough Characters is installed but its matcher is not "
                            + "compatible, pinyin search disabled", t);
        }
    }

    public static boolean available() {
        init();
        return available;
    }

    public static boolean contains(String text, String query) {
        init();
        if (!available || text == null || query == null || query.isEmpty()) {
            return false;
        }
        try {
            Object result = contains.invoke(null, text, query);
            return result instanceof Boolean b && b;
        } catch (Throwable t) {
            available = false;
            CpuUiPlus.LOGGER.warn(
                    "[cpuuiplus] pinyin matcher failed, falling back to plain search", t);
            return false;
        }
    }
}
