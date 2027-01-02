package luvztroy.muse.sticky;

import android.content.Context;
import android.content.SharedPreferences;

public final class StickySections {
    private static final String PREFS = "muse_sticky_sections";
    private static final String[] KEYS = {
            "tabs_collapsed", "more_collapsed", "side_chats_collapsed"
    };
    private static final boolean[] VALUES = new boolean[KEYS.length];
    private static final boolean[] PRESENT = new boolean[KEYS.length];
    private static SharedPreferences prefs;

    private StickySections() {
    }

    public static void install(Context context) {
        if (context == null || prefs != null) return;
        try {
            Context app = context.getApplicationContext();
            if (app == null) app = context;
            SharedPreferences stored = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            synchronized (StickySections.class) {
                if (prefs != null) return;
                for (int i = 0; i < KEYS.length; i++) {
                    PRESENT[i] = stored.contains(KEYS[i]);
                    VALUES[i] = stored.getBoolean(KEYS[i], false);
                }
                prefs = stored;
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean restore(int index, boolean fallback) {
        synchronized (StickySections.class) {
            return PRESENT[index] ? VALUES[index] : fallback;
        }
    }

    private static void save(int index, boolean collapsed) {
        synchronized (StickySections.class) {
            if (PRESENT[index] && VALUES[index] == collapsed) return;
            VALUES[index] = collapsed;
            PRESENT[index] = true;
            SharedPreferences stored = prefs;
            if (stored != null) {
                try {
                    stored.edit().putBoolean(KEYS[index], collapsed).apply();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static boolean restoreTabs(boolean fallback) {
        return restore(0, fallback);
    }

    public static boolean restoreMore(boolean fallback) {
        return restore(1, fallback);
    }

    public static boolean restoreSideChats(boolean fallback) {
        return restore(2, fallback);
    }

    public static void saveTabs(boolean collapsed) {
        save(0, collapsed);
    }

    public static void saveMore(boolean collapsed) {
        save(1, collapsed);
    }

    public static void saveSideChats(boolean collapsed) {
        save(2, collapsed);
    }
}
