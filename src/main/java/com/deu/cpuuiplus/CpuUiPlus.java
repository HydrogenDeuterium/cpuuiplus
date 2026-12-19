package com.deu.cpuuiplus;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

import com.deu.cpuuiplus.client.SortMode;

/**
 * Entry point of the mod. UI settings live in the client config; diagnosis and
 * debug logging live in the common config so they also work on a dedicated
 * server, where the client config is never loaded.
 */
@Mod(CpuUiPlus.MOD_ID)
public final class CpuUiPlus {

    public static final String MOD_ID = "cpuuiplus";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CpuUiPlus() {
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.CLIENT, CpuUiConfig.SPEC, "cpuuiplus-client.toml");
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.COMMON, CpuServerConfig.SPEC, "cpuuiplus-common.toml");
        LOGGER.info("[cpuuiplus] loaded, UI enhancements are client-side, " +
                "row diagnosis is computed on the server");
    }

    public static final class CpuUiConfig {

        public static final ForgeConfigSpec SPEC;
        private static final ForgeConfigSpec.BooleanValue ENABLED;
        private static final ForgeConfigSpec.EnumValue<SortMode> DEFAULT_SORT;
        private static final ForgeConfigSpec.BooleanValue SHOW_CHIPS;
        private static final ForgeConfigSpec.BooleanValue SEARCH;
        private static final ForgeConfigSpec.BooleanValue PLAN_SEARCH;
        private static final ForgeConfigSpec.BooleanValue JECH_PINYIN;

        static {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
            builder.push("general");
            ENABLED = builder
                    .comment("Master switch for all crafting CPU UI enhancements.")
                    .define("enabled", true);
            DEFAULT_SORT = builder
                    .comment("Default sort mode: SMART (status first), LAYER (final product first) or VANILLA.")
                    .defineEnum("defaultSortMode", SortMode.SMART);
            SHOW_CHIPS = builder
                    .comment("Show the per-row status chip (crafting / waiting).")
                    .define("showStatusChips", true);
            SEARCH = builder
                    .comment("Enable the search box below the crafting status table.")
                    .define("searchEnabled", true);
            PLAN_SEARCH = builder
                    .comment("Enable the search box and the 'missing only' filter on the " +
                            "crafting plan preview.")
                    .define("planSearchEnabled", true);
            JECH_PINYIN = builder
                    .comment("Use Just Enough Characters for pinyin search when it is installed. " +
                            "Pinyin is unavailable without that mod.")
                    .define("jecharactersPinyin", true);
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

        public static boolean planSearchEnabled() {
            return PLAN_SEARCH.get();
        }

        public static boolean jecharactersPinyin() {
            return JECH_PINYIN.get();
        }

    }

    /**
     * Server/common settings. Registered as a COMMON config so the diagnosis
     * also works on a dedicated server, where the client config is not loaded.
     */
    public static final class CpuServerConfig {

        public static final ForgeConfigSpec SPEC;
        private static final ForgeConfigSpec.BooleanValue SERVER_DIAGNOSIS;
        private static final ForgeConfigSpec.IntValue SCAN_INTERVAL;
        private static final ForgeConfigSpec.BooleanValue DEBUG_LOG;

        static {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
            builder.push("diagnosis");
            SERVER_DIAGNOSIS = builder
                    .comment("Compute why crafting tasks cannot be dispatched and sync the " +
                            "reason to the crafting CPU screen.")
                    .define("serverDiagnosis", true);
            SCAN_INTERVAL = builder
                    .comment("Minimum ticks between two diagnosis scans of the same CPU.")
                    .defineInRange("diagnosisIntervalTicks", 5, 1, 40);
            builder.pop();
            builder.push("logging");
            DEBUG_LOG = builder
                    .comment("Write verbose cpuuiplus diagnostics to logs/latest.log. " +
                            "Works on dedicated servers; turn on while reporting a bug.")
                    .define("debugLogging", false);
            builder.pop();
            SPEC = builder.build();
        }

        private CpuServerConfig() {
        }

        public static boolean serverDiagnosis() {
            return SERVER_DIAGNOSIS.get();
        }

        public static int scanIntervalTicks() {
            return SCAN_INTERVAL.get();
        }

        public static boolean debugLogging() {
            return DEBUG_LOG.get();
        }
    }

    /**
     * Opt-in diagnostics; logging at INFO so the lines show up with the default
     * log4j level once {@code debugLogging} is enabled in the common config.
     * The common config is loaded on both sides, including a dedicated server.
     */
    public static void debug(String message, Object... args) {
        if (CpuServerConfig.SPEC.isLoaded() && CpuServerConfig.debugLogging()) {
            LOGGER.info("[cpuuiplus] " + message, args);
        }
    }
}
