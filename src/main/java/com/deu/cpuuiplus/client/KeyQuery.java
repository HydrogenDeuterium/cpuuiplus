package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;

import java.util.List;
import java.util.Locale;

/**
 * Shared token matching for the search boxes: space separated AND terms,
 * {@code @modid} filters by mod.
 */
public final class KeyQuery {

    private KeyQuery() {
    }

    public static List<String> parse(String query) {
        String trimmed = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return List.of();
        }
        return List.of(trimmed.split("\\s+"));
    }

    public static boolean matches(AEKey key, List<String> tokens) {
        if (tokens.isEmpty()) {
            return true;
        }
        String displayName = key.getDisplayName().getString().toLowerCase(Locale.ROOT);
        String id = key.getId().toString().toLowerCase(Locale.ROOT);
        String modId = key.getModId().toLowerCase(Locale.ROOT);
        for (String token : tokens) {
            boolean hit;
            if (token.startsWith("@")) {
                String mod = token.substring(1);
                hit = !mod.isEmpty() && (modId.contains(mod) || id.startsWith(mod + ":"));
            } else {
                hit = displayName.contains(token) || id.contains(token);
            }
            if (!hit) {
                return false;
            }
        }
        return true;
    }
}
