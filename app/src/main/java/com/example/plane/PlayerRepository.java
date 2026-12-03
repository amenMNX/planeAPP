package com.example.plane;

import android.content.Context;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * PlayerRepository — single source of truth for player.json
 *
 * Schema:
 * {
 *   "totalXp": 150,
 *   "planesFlown": 3
 * }
 *
 * Ranks (XP thresholds):
 *   0    → Cadet
 *   100  → Co-pilot
 *   300  → Pilot
 *   600  → Senior Pilot
 *   1000 → Ace
 *
 * All disk I/O is synchronous — always call from a background thread.
 */
public class PlayerRepository {

    private static final String TAG         = "PlayerRepository";
    private static final String PLAYER_FILE = "player.json";
    private static final String KEY_XP      = "totalXp";
    private static final String KEY_PLANES  = "planesFlown";

    // ── Rank ladder ───────────────────────────────────────────────────────
    public static final int[]    RANK_THRESHOLDS = { 0, 100, 300, 600, 1000 };
    public static final String[] RANK_NAMES      = {
            "Cadet", "Co-pilot", "Pilot", "Senior Pilot", "Ace"
    };

    // ── Singleton ─────────────────────────────────────────────────────────
    private static PlayerRepository instance;

    public static synchronized PlayerRepository get(Context ctx) {
        if (instance == null) instance = new PlayerRepository(ctx.getApplicationContext());
        return instance;
    }

    private final File playerFile;

    private PlayerRepository(Context ctx) {
        playerFile = new File(ctx.getFilesDir(), PLAYER_FILE);
    }

    // ── Public API (call from background thread) ──────────────────────────

    /** Read the current snapshot. Never returns null. */
    public PlayerSnapshot read() {
        if (!playerFile.exists()) return new PlayerSnapshot(0, 0);
        try {
            byte[]     bytes   = Files.readAllBytes(playerFile.toPath());
            String     content = new String(bytes, StandardCharsets.UTF_8);
            JSONObject obj     = new JSONObject(content);
            int xp     = obj.optInt(KEY_XP,    0);
            int planes = obj.optInt(KEY_PLANES, 0);
            return new PlayerSnapshot(xp, planes);
        } catch (IOException | JSONException e) {
            Log.e(TAG, "Could not read player.json", e);
            return new PlayerSnapshot(0, 0);
        }
    }

    /** Add XP and persist. Returns the updated snapshot. */
    public PlayerSnapshot addXp(int amount) {
        PlayerSnapshot current = read();
        return write(current.totalXp + amount, current.planesFlown);
    }

    /** Increment planes-flown counter and persist. Returns updated snapshot. */
    public PlayerSnapshot incrementPlanesFlown() {
        PlayerSnapshot current = read();
        return write(current.totalXp, current.planesFlown + 1);
    }

    /** Add XP and increment planes-flown in one atomic write. */
    public PlayerSnapshot recordFirstFlight(int xp) {
        PlayerSnapshot current = read();
        return write(current.totalXp + xp, current.planesFlown + 1);
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private PlayerSnapshot write(int xp, int planesFlown) {
        try {
            JSONObject obj = new JSONObject();
            obj.put(KEY_XP,    xp);
            obj.put(KEY_PLANES, planesFlown);
            byte[] bytes = obj.toString().getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(playerFile)) {
                fos.write(bytes);
            }
        } catch (IOException | JSONException e) {
            Log.e(TAG, "Could not write player.json", e);
        }
        return new PlayerSnapshot(xp, planesFlown);
    }

    // ── Rank utilities (safe to call on any thread) ───────────────────────

    public static int rankIndexFor(int xp) {
        int rank = 0;
        for (int i = 0; i < RANK_THRESHOLDS.length; i++) {
            if (xp >= RANK_THRESHOLDS[i]) rank = i;
        }
        return rank;
    }

    public static String rankNameFor(int xp) {
        return RANK_NAMES[rankIndexFor(xp)];
    }

    /** XP needed to reach the NEXT rank, or -1 if already at max. */
    public static int xpToNextRank(int xp) {
        int idx = rankIndexFor(xp);
        if (idx >= RANK_THRESHOLDS.length - 1) return -1;      // already Ace
        return RANK_THRESHOLDS[idx + 1] - xp;
    }

    /** 0–100 progress % within the current rank band. */
    public static int rankProgress(int xp) {
        int idx = rankIndexFor(xp);
        if (idx >= RANK_THRESHOLDS.length - 1) return 100;     // Ace = full
        int bandStart = RANK_THRESHOLDS[idx];
        int bandEnd   = RANK_THRESHOLDS[idx + 1];
        return (int) (((float)(xp - bandStart) / (bandEnd - bandStart)) * 100);
    }

    // ── Data class ────────────────────────────────────────────────────────

    public static class PlayerSnapshot {
        public final int totalXp;
        public final int planesFlown;

        public PlayerSnapshot(int totalXp, int planesFlown) {
            this.totalXp     = totalXp;
            this.planesFlown = planesFlown;
        }

        public String rankName()     { return rankNameFor(totalXp); }
        public int    rankProgress() { return PlayerRepository.rankProgress(totalXp); }
        public int    xpToNext()     { return xpToNextRank(totalXp); }
    }
}
