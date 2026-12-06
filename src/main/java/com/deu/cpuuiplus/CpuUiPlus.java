package com.deu.cpuuiplus;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

import com.deu.cpuuiplus.client.SortMode;

/**
 * Entry point of the mod. Everything this mod does is client-side UI work,
 * so the only thing registered here is the client config.
 */
@Mod(CpuUiPlus.MOD_ID)
public final class CpuUiPlus {

    public static final String MOD_ID = "cpuuiplus";

    public CpuUiPlus() {
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.CLIENT, CpuUiConfig.SPEC, "cpuuiplus-client.toml");
    }

    public static final class CpuUiConfig {

        public static final ForgeConfigSpec SPEC;
        private static final ForgeConfigSpec.BooleanValue ENABLED;
        private static final ForgeConfigSpec.EnumValue<SortMode> DEFAULT_SORT;
        private static final ForgeConfigSpec.BooleanValue SHOW_CHIPS;
        private static final ForgeConfigSpec.BooleanValue SEARCH;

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
    }
}
