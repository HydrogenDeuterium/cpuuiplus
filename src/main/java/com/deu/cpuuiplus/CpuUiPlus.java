package com.deu.cpuuiplus;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

import com.deu.cpuuiplus.client.SortMode;

/**
 * Entry point of the mod. Everything this mod does is client-side UI work,
 * so the only thing registered here is the client config.
 */
@Mod(CpuUiPlus.MOD_ID)
public final class CpuUiPlus {

    public static final String MOD_ID = "cpuuiplus";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CpuUiPlus() {
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.CLIENT, CpuUiConfig.SPEC, "cpuuiplus-client.toml");
        LOGGER.info("[cpuuiplus] loaded, all enhancements are client-side only");
    }

    public static final class CpuUiConfig {

        public static final ForgeConfigSpec SPEC;
        private static final ForgeConfigSpec.BooleanValue ENABLED;
        private static final ForgeConfigSpec.EnumValue<SortMode> DEFAULT_SORT;
        private static final ForgeConfigSpec.BooleanValue SHOW_CHIPS;
        private static final ForgeConfigSpec.BooleanValue SEARCH;
        private static final ForgeConfigSpec.BooleanValue DEBUG_LOG;

        static {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
            builder.push("general");
            ENABLED = builder
                    .comment("Master switch for all crafting CPU UI enhancements.")
                    .define("enabled", true);
            DEFAULT_SORT = builder
                    .comment("Default sort mode: SMART (status first) or VANILLA.")
                    .defineEnum("defaultSortMode", SortMode.SMART);
            SHOW_CHIPS = builder
                    .comment("Show the per-row status chip (crafting / waiting / stored).")
                    .define("showStatusChips", true);
            SEARCH = builder
                    .comment("Enable the search box below the crafting status table.")
                    .define("searchEnabled", true);
            DEBUG_LOG = builder
                    .comment("Write verbose cpuuiplus diagnostics to logs/latest.log. " +
                            "Turn on while reporting a bug.")
                    .define("debugLogging", false);
            builder.pop();
            SPEC = builder.build();
        }

        private CpuUiConfig() {
        }

        public static boolean enabled() {
            return ENABLED.get();
        }

        public static SortMode defaultSortMode() {
            return DEFAULT_SORT.get();
        }

        public static boolean showStatusChips() {
            return SHOW_CHIPS.get();
        }

        public static boolean searchEnabled() {
            return SEARCH.get();
        }

        public static boolean debugLogging() {
            return DEBUG_LOG.get();
        }
    }

    /**
     * Opt-in diagnostics; logging at INFO so the lines show up with the default
     * log4j level once {@code debugLogging} is enabled in the config.
     */
    public static void debug(String message, Object... args) {
        if (CpuUiConfig.debugLogging()) {
            LOGGER.info("[cpuuiplus] " + message, args);
        }
    }
}
