package luvztroy.muse.share;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

// Test-only share-to-side-chat picker state, routing gates and the
// server fetch. Side chat names come from the app's own
// HatchThreadsRepository (GET api/session/list?view=active) through
// reflection on the 21.0.0.30.138 obfuscated names; no snapshot or
// capture of the sidebar list is used. Never logs tokens or titles.
public final class SharePicker {
    private static final String TAG = "SharePicker";
    public static final String PENDING = "__picker_pending__";

    // Row actions, mirrored in the smali click callback.
    public static final int ACTION_NONE = 0;
    public static final int ACTION_MAIN = 1;
    public static final int ACTION_NEW = 2;
    public static final int ACTION_SIDE = 3;
    public static final int ACTION_RETRY = 4;
    public static final int ACTION_DISMISS = 5;

    private static final int STATE_LOADING = 0;
    private static final int STATE_READY = 1;
    private static final int STATE_ERROR = 2;
    private static final int STATE_SIGNED_OUT = 3;

    private static volatile String target;
    private static volatile boolean pending;
    private static volatile int state = STATE_LOADING;
    private static volatile boolean fetching;
    private static volatile String primarySession = "primary_session_id";
    private static volatile Context context;
    // Compose MutableState<Integer> version, created by the smali
    // helper; read in composition, bumped on every UI change.
    private static volatile Object versionState;
    private static int version;
    // Preview of the staged share, resolved once per share.
    private static volatile String previewTitle;
    private static volatile int previewKind;

    private static final List<String> rowTitles = new ArrayList<>();
    private static final List<String> rowSessions = new ArrayList<>();
    private static final List<Integer> rowActions = new ArrayList<>();

    private SharePicker() {
    }

    // ---- composition bridge -------------------------------------------

    public static Object versionState() {
        return versionState;
    }

    public static void setVersionState(Object state) {
        versionState = state;
    }

    public static synchronized void bump() {
        version++;
        Object state = versionState;
        if (state != null) {
            try {
                Method set = state.getClass().getMethod("Ay5", Object.class);
                set.invoke(state, Integer.valueOf(version));
            } catch (Throwable t) {
                Log.w(TAG, "version bump failed", t);
            }
        }
    }

    public static boolean isPending() {
        return pending;
    }

    // Called from the conversation screen composition (primary only
    // shows the sheet). Returns true when the sheet should be emitted.
    public static boolean onCompose(Context ctx, String session) {
        if (ctx != null) context = ctx;
        boolean isPrimary = "primary_session_id".equals(session);
        if (isPrimary) primarySession = session;
        if (!pending || !isPrimary) return false;
        ensureFetch();
        return true;
    }

    // ---- share intercept and consumer gates ---------------------------

    // Replaces the stock LX/1J8.A01() trigger in the share handler:
    // stage stays put, pending flag set, counter NOT bumped, so no
    // conversation consumes until the user picks a destination. Stock
    // SHARE routing to the main tab still runs after this.
    public static void beginPending() {
        previewTitle = null;
        previewKind = 0;
        target = PENDING;
        pending = true;
        state = STATE_LOADING;
        synchronized (rowTitles) {
            rowTitles.clear();
            rowSessions.clear();
            rowActions.clear();
        }
        setStagedPending(true);
        bump();
        Log.i(TAG, "share staged, picker pending");
    }

    public static boolean shouldConsume(boolean isPrimary, String session) {
        String t = target;
        if (t == null) return isPrimary;
        return session != null && session.equals(t);
    }

    public static boolean defer(boolean stock, boolean isPrimary, String session) {
        String t = target;
        if (t == null) return stock;
        return session == null || !session.equals(t);
    }

    public static void clearTarget() {
        if (!PENDING.equals(target)) target = null;
    }

    // ---- preview -------------------------------------------------------

    // 0 none, 1 file, 2 image, 3 text. Title is the shared file name
    // (first attachment, plus a count for multiples) or a text
    // snippet. Resolved from the staged holder, never logged.
    public static String previewTitle() {
        String cached = previewTitle;
        if (cached != null) return cached;
        String title = "";
        int kind = 0;
        try {
            Class<?> holder = holderClass();
            List<?> files = staticList(holder, "A07");
            List<?> images = staticList(holder, "A09");
            int total = files.size() + images.size();
            if (!files.isEmpty()) {
                kind = 1;
                title = displayName(pairFirst(files.get(0)));
            } else if (!images.isEmpty()) {
                kind = 2;
                title = displayName(String.valueOf(images.get(0)));
            }
            if (total > 1 && !title.isEmpty()) {
                title = title + " +" + (total - 1) + " more";
            }
            if (title.isEmpty()) {
                Field textField = holder.getDeclaredField("A03");
                textField.setAccessible(true);
                Object text = textField.get(null);
                if (text instanceof String && !((String) text).trim().isEmpty()) {
                    kind = 3;
                    String snippet = ((String) text).trim()
                            .replaceAll("\\s+", " ");
                    title = snippet.length() > 90
                            ? snippet.substring(0, 90) + "\u2026" : snippet;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "preview resolve failed", t);
            title = "";
            kind = 0;
        }
        previewKind = kind;
        previewTitle = title;
        return title;
    }

    public static int previewKind() {
        previewTitle();
        return previewKind;
    }

    private static List<?> staticList(Class<?> holder, String name) {
        try {
            Field f = holder.getDeclaredField(name);
            f.setAccessible(true);
            Object value = f.get(null);
            if (value instanceof List) return (List<?>) value;
        } catch (Throwable ignored) {
        }
        return Collections.emptyList();
    }

    private static String pairFirst(Object pair) {
        if (pair == null) return null;
        if (pair instanceof String) return (String) pair;
        for (String name : new String[]{"A00", "first"}) {
            try {
                Field f = pair.getClass().getDeclaredField(name);
                f.setAccessible(true);
                Object value = f.get(pair);
                if (value != null) return String.valueOf(value);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String displayName(String uriString) {
        if (uriString == null || uriString.isEmpty()) return "";
        Uri uri = Uri.parse(uriString);
        Context ctx = context;
        if (ctx != null) {
            Cursor cursor = null;
            try {
                cursor = ctx.getContentResolver().query(uri,
                        new String[]{OpenableColumns.DISPLAY_NAME},
                        null, null, null);
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(
                            OpenableColumns.DISPLAY_NAME);
                    if (index >= 0) {
                        String name = cursor.getString(index);
                        if (name != null && !name.trim().isEmpty()) {
                            return name.trim();
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        String segment = uri.getLastPathSegment();
        if (segment == null || segment.isEmpty()) return "Shared file";
        int slash = segment.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < segment.length()) {
            segment = segment.substring(slash + 1);
        }
        return Uri.decode(segment);
    }

    // ---- rows ----------------------------------------------------------

    public static int rowCount() {
        synchronized (rowTitles) {
            return rowTitles.size() + 2;
        }
    }

    // True only when real side chats loaded; the sheet groups those
    // rows in a card. Loading/error/signed-out status rows and the
    // no-side-chats case render no card, only Main/New (+ status).
    public static boolean hasSideChats() {
        synchronized (rowTitles) {
            for (int action : rowActions) {
                if (action == ACTION_SIDE) return true;
            }
            return false;
        }
    }

    public static String rowTitle(int index) {
        if (index == 0) return "Main chat";
        if (index == 1) return "New side chat";
        synchronized (rowTitles) {
            int i = index - 2;
            if (i >= 0 && i < rowTitles.size()) return rowTitles.get(i);
        }
        return "";
    }

    public static int rowAction(int index) {
        if (index == 0) return ACTION_MAIN;
        if (index == 1) return ACTION_NEW;
        synchronized (rowTitles) {
            int i = index - 2;
            if (i >= 0 && i < rowActions.size()) return rowActions.get(i);
        }
        return ACTION_NONE;
    }

    public static String rowSession(int index) {
        synchronized (rowTitles) {
            int i = index - 2;
            if (i >= 0 && i < rowSessions.size()) return rowSessions.get(i);
        }
        return null;
    }

    private static void setStatusRow(String title, int action) {
        synchronized (rowTitles) {
            rowTitles.clear();
            rowSessions.clear();
            rowActions.clear();
            rowTitles.add(title);
            rowSessions.add(null);
            rowActions.add(action);
        }
    }

    // ---- actions -------------------------------------------------------

    public static void onAction(int action, String session) {
        switch (action) {
            case ACTION_MAIN:
                if (!pending) return;
                target = primarySession;
                pending = false;
                bump();
                trigger();
                Log.i(TAG, "share -> main chat");
                break;
            case ACTION_NEW: {
                if (!pending) return;
                String id = UUID.randomUUID().toString();
                target = id;
                pending = false;
                bump();
                trigger();
                launchSide(id, true);
                Log.i(TAG, "share -> new side chat");
                break;
            }
            case ACTION_SIDE:
                if (!pending || session == null) return;
                target = session;
                pending = false;
                bump();
                trigger();
                launchSide(session, false);
                Log.i(TAG, "share -> existing side chat");
                break;
            case ACTION_RETRY:
                if (!pending) return;
                state = STATE_LOADING;
                setStatusRow("Loading side chats...", ACTION_NONE);
                bump();
                ensureFetch();
                break;
            case ACTION_DISMISS:
                if (!pending) return;
                pending = false;
                target = null;
                clearStaged();
                bump();
                Log.i(TAG, "share picker dismissed, staged content cleared");
                break;
            default:
                break;
        }
    }

    private static void launchSide(String session, boolean isNew) {
        Context ctx = context;
        if (ctx == null) {
            Log.w(TAG, "no context for side chat launch");
            return;
        }
        try {
            // Exact stock shape from HatchVoiceInteractionSession
            // Companion A00: same action, class, extras and flags
            // 0x34000000 (NEW_TASK | SINGLE_TOP | CLEAR_TOP), launched
            // through the stock LX/4nN.A0o helper. The captured
            // context is the conversation ViewModel's, not an
            // Activity, so without NEW_TASK startActivity throws and
            // the ASSIST intent never reaches AuraMainActivity
            // onNewIntent, which is where LX/1S0.A01 navigates to
            // ConversationScreenKey(sessionId).
            Intent intent = new Intent("com.facebook.aura.action.ASSIST");
            intent.setClassName(ctx, "com.facebook.aura.main.AuraMainActivity");
            intent.addFlags(0x34000000);
            intent.putExtra("com.facebook.aura.extra.ASSIST_SIDE_CHAT_SESSION_ID", session);
            if (isNew) {
                intent.putExtra("com.facebook.aura.extra.ASSIST_SIDE_CHAT_IS_NEW", true);
            }
            try {
                Method launch = Class.forName("X.4nN").getDeclaredMethod(
                        "A0o", Context.class, Intent.class);
                launch.setAccessible(true);
                launch.invoke(null, ctx, intent);
            } catch (Throwable t) {
                Log.w(TAG, "stock launcher failed, direct start", t);
                ctx.startActivity(intent);
            }
            Log.i(TAG, "side chat launch sent, ctx=" + ctx.getClass().getName());
        } catch (Throwable t) {
            Log.w(TAG, "side chat launch failed", t);
        }
    }

    // ---- staged holder (LX/1J8) via reflection ------------------------

    private static Class<?> holderClass() throws Exception {
        return Class.forName("X.1J8");
    }

    private static void setStatic(Class<?> cls, String name, Object value) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, value);
    }

    private static void setStagedPending(boolean value) {
        try {
            Field f = holderClass().getDeclaredField("A0E");
            f.setAccessible(true);
            f.setBoolean(null, value);
        } catch (Throwable t) {
            Log.w(TAG, "set staged pending failed", t);
        }
    }

    private static void clearStaged() {
        try {
            Class<?> holder = holderClass();
            setStatic(holder, "A03", null);
            setStatic(holder, "A09", Collections.emptyList());
            setStatic(holder, "A07", Collections.emptyList());
            setStatic(holder, "A00", null);
            setStatic(holder, "A06", null);
            setStagedPending(false);
        } catch (Throwable t) {
            Log.w(TAG, "clear staged failed", t);
        }
    }

    private static void trigger() {
        try {
            Method m = holderClass().getDeclaredMethod("A01");
            m.setAccessible(true);
            m.invoke(null);
        } catch (Throwable t) {
            Log.w(TAG, "trigger failed", t);
        }
    }

    // ---- server fetch through the app repository ----------------------

    private static void ensureFetch() {
        if (fetching || state == STATE_READY) return;
        fetching = true;
        if (state != STATE_LOADING) state = STATE_LOADING;
        setStatusRow("Loading side chats...", ACTION_NONE);
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    fetch();
                } finally {
                    fetching = false;
                    bump();
                }
            }
        }, "share-picker-fetch");
        thread.setDaemon(true);
        thread.start();
    }

    private static Object continuation(final CountDownLatch latch,
                                       final Object[] result,
                                       final Throwable[] failure) throws Exception {
        final Class<?> contClass = Class.forName("X.2XT");
        final Class<?> failureClass = Class.forName("X.11W");
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                String name = method.getName();
                if ("getContext".equals(name)) {
                    Class<?> dispatchers = Class.forName("X.2wY");
                    Method io = dispatchers.getDeclaredMethod("A01");
                    io.setAccessible(true);
                    return io.invoke(null);
                }
                if ("resumeWith".equals(name)) {
                    Object value = args != null && args.length > 0 ? args[0] : null;
                    if (value != null && failureClass.isInstance(value)) {
                        Field exception = failureClass.getDeclaredField("exception");
                        exception.setAccessible(true);
                        failure[0] = (Throwable) exception.get(value);
                    } else {
                        result[0] = value;
                    }
                    latch.countDown();
                    return null;
                }
                if ("toString".equals(name)) return "SharePickerContinuation";
                if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                if ("equals".equals(name)) return proxy == (args != null ? args[0] : null);
                return null;
            }
        };
        return Proxy.newProxyInstance(contClass.getClassLoader(),
                new Class<?>[]{contClass}, handler);
    }

    private static void callSuspend(Object repo, String methodName, Object view) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Object[] result = new Object[1];
        Throwable[] failure = new Throwable[1];
        Object cont = continuation(latch, result, failure);
        Method method = repo.getClass().getDeclaredMethod(methodName,
                Class.forName("X.0jf"), Class.forName("X.2XT"));
        method.setAccessible(true);
        Object returned = method.invoke(repo, view, cont);
        if (returned != null && "X.DAx".equals(returned.getClass().getName())) {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("repository call timed out");
            }
        }
        if (failure[0] != null) throw new Exception("repository call failed", failure[0]);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fetch() {
        try {
            Class<?> sessionManager =
                    Class.forName("com.facebook.aura.auth.session.AuraSessionManagerImpl");
            Method scopeMethod = sessionManager.getDeclaredMethod("A03");
            scopeMethod.setAccessible(true);
            Object scope = scopeMethod.invoke(null);
            if (scope == null) {
                state = STATE_SIGNED_OUT;
                setStatusRow("Signed out - tap Main chat", ACTION_MAIN);
                Log.i(TAG, "no session scope");
                return;
            }
            Class<?> repoClass =
                    Class.forName("com.facebook.aura.conversation.repo.HatchThreadsRepository");
            Method factory = null;
            for (Method m : repoClass.getDeclaredMethods()) {
                if ("A00".equals(m.getName()) && m.getParameterTypes().length == 1
                        && m.getReturnType() == repoClass) {
                    factory = m;
                    break;
                }
            }
            if (factory == null) throw new NoSuchMethodException("repository factory");
            factory.setAccessible(true);
            Object repo = factory.invoke(null, scope);
            if (repo == null) throw new IllegalStateException("repository null");

            Class<?> viewClass = Class.forName("X.0jf");
            Object active = Enum.valueOf((Class<Enum>) viewClass, "ACTIVE");

            callSuspend(repo, "A0A", active);
            Field cursorField = repoClass.getDeclaredField("A00");
            cursorField.setAccessible(true);
            for (int page = 0; page < 5; page++) {
                Object cursor = cursorField.get(repo);
                if (cursor == null) break;
                callSuspend(repo, "A09", active);
            }

            Field listField = repoClass.getDeclaredField("A08");
            listField.setAccessible(true);
            Object stateFlow = listField.get(repo);
            Method getValue = stateFlow.getClass().getMethod("getValue");
            Object list = getValue.invoke(stateFlow);
            List<String> titles = new ArrayList<>();
            List<String> sessions = new ArrayList<>();
            List<Integer> actions = new ArrayList<>();
            if (list instanceof List) {
                for (Object item : (List<?>) list) {
                    if (item == null) continue;
                    Class<?> cls = item.getClass();
                    Field primaryField = cls.getDeclaredField("A0D");
                    primaryField.setAccessible(true);
                    if (primaryField.getBoolean(item)) continue;
                    Field sessionField = cls.getDeclaredField("A06");
                    sessionField.setAccessible(true);
                    String session = (String) sessionField.get(item);
                    if (session == null || session.equals(primarySession)) continue;
                    Field titleField = cls.getDeclaredField("A09");
                    titleField.setAccessible(true);
                    String title = (String) titleField.get(item);
                    if (title == null || title.trim().isEmpty()) title = "Untitled side chat";
                    titles.add(title);
                    sessions.add(session);
                    actions.add(ACTION_SIDE);
                }
            }
            synchronized (rowTitles) {
                rowTitles.clear();
                rowSessions.clear();
                rowActions.clear();
                rowTitles.addAll(titles);
                rowSessions.addAll(sessions);
                rowActions.addAll(actions);
                // No side chats: leave rows empty so the sheet shows
                // only Main chat and New side chat, no empty card.
            }
            state = STATE_READY;
            Log.i(TAG, "side chats loaded: " + titles.size());
        } catch (Throwable t) {
            state = STATE_ERROR;
            setStatusRow("Could not load side chats - tap to retry", ACTION_RETRY);
            Log.w(TAG, "side chat fetch failed", t);
        }
    }
}
