package quick;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.WeakHashMap;

/** Installed only at the Bookmarks grid's onMovieClicked call site. */
public final class Shelf implements C5.k {
    private static WeakReference<Activity> host = new WeakReference<>(null);
    private static final WeakHashMap<T8.s, State> states = new WeakHashMap<>();
    private final C5.k open;
    final T8.s vm;
    final d8.a folder;
    final State state;

    static final class State {
        boolean busy;
        boolean confirming;
        boolean hinted;
        boolean repeated;
        long start;
        long pressedAt;
        int pressedMovie;
        int pressedKey;
        int lastMovie;
        String lastFolder;
        long lastClick;
    }

    public static void attach(Activity activity) {
        host = new WeakReference<>(activity);
        Ota.attach(activity);
    }

    public Shelf(C5.k open, d8.a folder, T8.s vm) {
        this.open = open;
        this.folder = folder;
        this.vm = vm;
        State found = states.get(vm);
        if (found == null) states.put(vm, found = new State());
        this.state = found;
    }

    @Override public Object b(Object item) {
        return open.b(item);
    }

    public static h0.p keys(h0.p modifier, C5.k click, d8.n movie) {
        if (!(click instanceof Shelf)) return modifier;
        Shelf shelf = (Shelf)click;
        if (!shelf.state.hinted) {
            shelf.state.hinted = true;
            message(ru() ? "Чтобы убрать фильм из папки, удерживайте ОК на постере"
                         : "Hold OK on a poster to remove it from this folder");
        }
        return androidx.compose.ui.input.key.a.b(modifier, new Keys(shelf, movie));
    }

    private static final class Keys implements C5.k {
        final Shelf shelf;
        final d8.n movie;
        Keys(Shelf shelf, d8.n movie) { this.shelf = shelf; this.movie = movie; }

        @Override public Object b(Object event) {
            KeyEvent key = ((y0.b)event).a;
            int code = key.getKeyCode();
            boolean menu = code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_DEL
                    || code == KeyEvent.KEYCODE_FORWARD_DEL;
            boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A;
            if (!menu && !ok) return Boolean.FALSE;
            State s = shelf.state;
            if (key.getAction() == KeyEvent.ACTION_DOWN) {
                if (key.getRepeatCount() == 0) {
                    s.pressedMovie = movie.k;
                    s.pressedKey = code;
                    s.start = key.getDownTime();
                    s.pressedAt = SystemClock.uptimeMillis();
                    s.repeated = false;
                }
                if (key.isLongPress() || key.getRepeatCount() > 0) s.repeated = true;
                return Boolean.TRUE;
            }
            if (key.getAction() != KeyEvent.ACTION_UP || code != s.pressedKey) return Boolean.TRUE;
            s.pressedKey = 0;
            if (key.isCanceled() || movie.k != s.pressedMovie) return Boolean.TRUE;
            long duration = Math.max(key.getEventTime() - s.start, SystemClock.uptimeMillis() - s.pressedAt);
            if (menu || s.repeated || duration >= ViewConfiguration.getLongPressTimeout()) {
                shelf.confirm(movie);
            } else {
                shelf.open.b(movie);
            }
            return Boolean.TRUE;
        }
    }

    static boolean ru() { return !"en".equals(Locale.getDefault().getLanguage()); }
    static void message(String text) {
        Activity a = host.get();
        if (a != null && !a.isFinishing() && !a.isDestroyed())
            Toast.makeText(a, text, Toast.LENGTH_SHORT).show();
    }

    boolean current() {
        Object selected = vm.f.getValue();
        return folder != null && folder.b != null && !folder.b.trim().isEmpty()
            && selected instanceof d8.a && folder.b.equals(((d8.a)selected).b);
    }

    private void confirm(d8.n movie) {
        Activity a = host.get();
        if (a == null || a.isFinishing() || a.isDestroyed() || state.confirming) return;
        if (state.busy) {
            message(ru() ? "Список обновляется…" : "Updating bookmarks…");
            return;
        }
        if (movie.k <= 0 || !current()) {
            message(ru() ? "Выберите папку закладок заново" : "Select the folder again");
            return;
        }
        if (movie.k == state.lastMovie && folder.b.equals(state.lastFolder)
                && SystemClock.elapsedRealtime() - state.lastClick < 5000) return;
        state.confirming = true;
        String title = ru() ? "Убрать из закладок?" : "Remove bookmark?";
        String detail = ru() ? "«" + movie.n + "»\nТолько из папки «" + folder.c + "»"
                            : movie.n + "\nOnly from “" + folder.c + "”";
        AlertDialog dialog = new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title).setMessage(detail)
            .setNegativeButton(ru() ? "Отмена" : "Cancel", null)
            .setPositiveButton(ru() ? "Убрать" : "Remove", (d, which) -> {
                if (state.busy || !current() || a != host.get()) return;
                state.busy = true;
                Change.start(this, movie.k);
            }).create();
        dialog.setOnDismissListener(d -> state.confirming = false);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).requestFocus();
    }

    void finish(int id, boolean changed) {
        state.busy = false;
        if (changed) {
            state.lastMovie = id;
            state.lastFolder = folder.b;
            state.lastClick = SystemClock.elapsedRealtime();
            message(ru() ? "Удалено из папки «" + folder.c + "»" : "Removed from “" + folder.c + "”");
        } else {
            message(ru() ? "Не удалось подтвердить удаление. Обновите список."
                         : "Removal could not be confirmed. Refresh the list.");
        }
    }
}
