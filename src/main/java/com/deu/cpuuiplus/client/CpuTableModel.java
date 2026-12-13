package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.diag.DiagEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Holds the full status received from the server, the current filter/sort
 * settings and the resulting view that is actually displayed.
 */
public final class CpuTableModel {

    /**
     * Status-first ordering. Every comparison step is monotonic, so the
     * comparator stays transitive (unlike the hysteresis-based approach).
     */
    private static final Comparator<CraftingStatusEntry> SMART_ORDER = (a, b) -> {
        int cmp = Integer.compare(rank(a), rank(b));
        if (cmp != 0) {
            return cmp;
        }
        cmp = Long.compare(b.getActiveAmount(), a.getActiveAmount());
        if (cmp != 0) {
            return cmp;
        }
        cmp = Long.compare(b.getPendingAmount(), a.getPendingAmount());
        if (cmp != 0) {
            return cmp;
        }
        cmp = Long.compare(b.getStoredAmount(), a.getStoredAmount());
        if (cmp != 0) {
            return cmp;
        }
        return Long.compare(a.getSerial(), b.getSerial());
    };

    /**
     * Dependency order: the final product first, then its ingredients, then the
     * ingredients of those (layer 0, 1, 2, ...). Rows without a server diagnosis
     * have no known layer and sort after every known one; the smart order breaks
     * ties so the comparator stays total and transitive.
     */
    private static final Comparator<CraftingStatusEntry> LAYER_ORDER = (a, b) -> {
        int cmp = Integer.compare(layerOf(a), layerOf(b));
        return cmp != 0 ? cmp : SMART_ORDER.compare(a, b);
    };

    private final List<CraftingStatusEntry> base = new ArrayList<>();
    private List<CraftingStatusEntry> view = List.of();

    private long elapsedTime;
    private long remainingItemCount;
    private long startItemCount;
    private boolean hasData;

    private SortMode mode;
    private String query = "";
    private List<String> tokens = List.of();
    private CpuUiState ui;
    private int loggedSize = -1;
    private boolean loggedFull;

    public CpuTableModel(SortMode initialMode) {
        this.mode = initialMode;
    }

    private static int rank(CraftingStatusEntry entry) {
        if (entry.getActiveAmount() > 0) {
            return 0;
        }
        if (entry.getPendingAmount() > 0) {
            return 1;
        }
        return 2;
    }

    private static int layerOf(CraftingStatusEntry entry) {
        DiagEntry diagnosis = CpuDiagnosisClient.get(entry.getWhat());
        return diagnosis == null ? Integer.MAX_VALUE : diagnosis.layer();
    }

    /**
     * Takes a full status as merged by the AE2 screen itself.
     */
    public void accept(CraftingStatus status) {
        base.clear();
        base.addAll(status.getEntries());
        elapsedTime = status.getElapsedTime();
        remainingItemCount = status.getRemainingItemCount();
        startItemCount = status.getStartItemCount();
        hasData = true;
        rebuildView();
        // Server pushes the status every tick; only log when something changed.
        if (base.size() != loggedSize || status.isFullStatus() != loggedFull) {
            loggedSize = base.size();
            loggedFull = status.isFullStatus();
            CpuUiPlus.debug("status accepted: entries={} full={} view={}",
                    base.size(), status.isFullStatus(), view.size());
        }
    }

    public CraftingStatus applied() {
        return new CraftingStatus(true, elapsedTime, remainingItemCount, startItemCount, view);
    }

    /**
     * Whether the current settings change the visible order/content compared
     * to what AE2 produced.
     */
    public boolean needsTransform() {
        return mode != SortMode.VANILLA || !query.isEmpty();
    }

    /**
     * Rebuilds the view and pushes it to the screen. Used after the player
     * changes the sort mode or the search query.
     */
    public void refresh(CpuUiScreenAccess screen) {
        rebuildView();
        if (hasData) {
            screen.cpuuiplus$applyStatus(applied());
        }
        CpuUiPlus.debug("view refreshed: mode={} query='{}' visible={}/{}",
                mode, query, view.size(), base.size());
    }

    private void rebuildView() {
        List<CraftingStatusEntry> out;
        if (tokens.isEmpty()) {
            out = new ArrayList<>(base);
        } else {
            out = new ArrayList<>(base.size());
            for (CraftingStatusEntry entry : base) {
                if (matches(entry)) {
                    out.add(entry);
                }
            }
        }
        switch (mode) {
            case SMART -> out.sort(SMART_ORDER);
            case LAYER -> out.sort(LAYER_ORDER);
            default -> {
                // VANILLA: keep AE2's order
            }
        }
        view = List.copyOf(out);
    }

    private boolean matches(CraftingStatusEntry entry) {
        AEKey key = entry.getWhat();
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

    public void setQuery(String query) {
        this.query = query;
        String trimmed = query.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            tokens = List.of();
        } else {
            tokens = List.of(trimmed.split("\\s+"));
        }
    }

    public void setMode(SortMode mode) {
        this.mode = mode;
    }

    public SortMode mode() {
        return mode;
    }

    public String query() {
        return query;
    }

    public int visibleCount() {
        return view.size();
    }

    public int totalCount() {
        return base.size();
    }

    public CpuUiState ui() {
        return ui;
    }

    public void setUi(CpuUiState ui) {
        this.ui = ui;
    }
}
