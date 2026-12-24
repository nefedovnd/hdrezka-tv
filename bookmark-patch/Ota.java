package quick;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.AtomicFile;
import java.io.File;
import java.security.KeyStore;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class Ota {
    private static WeakReference<Activity> host = new WeakReference<>(null);
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static boolean busy;
    private static long lastCheck;
    private final Activity tv;
    private volatile boolean cancelled;

    static void attach(Activity activity) {
        host = new WeakReference<>(activity);
        // Retire only the obsolete updater credential from TV+ 1.4.1.
        File legacy = new File(activity.getNoBackupFilesDir(), "github.bin");
        worker.execute(() -> {
            new AtomicFile(legacy).delete();
            try {
                KeyStore store = KeyStore.getInstance("AndroidKeyStore");
                store.load(null);
                String alias = "quick.github.ota.v1";
                if (store.containsAlias(alias)) store.deleteEntry(alias);
            } catch (Exception ignored) {
                // Older TVs may have no working keystore. Retry at the next launch.
            }
        });
    }

    private Ota(Activity activity) {
        tv = activity;
    }

    // Called by the original coroutine only when automatic checks are enabled.
    public static void auto() {
        ui.postDelayed(() -> {
            Activity activity = host.get();
            if (activity == null || busy) return;
            Ota ota = new Ota(activity);
            if (ota.live() &&
                    (lastCheck == 0 || SystemClock.elapsedRealtime() - lastCheck > 21600000L))
                ota.check(true);
        }, 4500);
    }

    public static void show() {
        Activity activity = host.get();
        if (activity != null) new Ota(activity).menu();
    }

    private boolean live() {
        return tv == host.get() && !tv.isDestroyed() && !tv.isFinishing();
    }

    private AlertDialog.Builder box() {
        return new AlertDialog.Builder(tv, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Обновления HDrezka TV+");
    }

    private void menu() {
        if (!live()) return;
        if (busy) {
            Toast.makeText(tv, "Проверка или загрузка ещё идёт", Toast.LENGTH_SHORT).show();
            return;
        }
        check(false);
    }

    private interface Job { Runnable work() throws Exception; }

    private void run(String label, boolean silent, Job job) {
        if (busy || !live()) return;
        busy = true;
        AlertDialog progress = silent ? null : box().setMessage(label)
                .setNegativeButton("Отмена", null).show();
        cancelled = false;
        if (progress != null) {
            progress.setOnCancelListener(d -> cancelled = true);
            progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> progress.cancel());
        }
        worker.execute(() -> {
            Runnable result;
            try {
                result = job.work();
            } catch (Release.Problem e) {
                result = () -> message(e.getMessage());
            } catch (Exception e) {
                result = () -> message("Не удалось выполнить операцию. Проверьте сеть, свободное место и доступ GitHub.");
            }
            Runnable done = result;
            ui.post(() -> {
                busy = false;
                if (progress != null && !tv.isDestroyed()) progress.dismiss();
                if (!cancelled && live() && done != null && (!silent || tv.hasWindowFocus())) done.run();
            });
        });
    }

    private void message(String text) {
        box().setMessage(text).setPositiveButton("ОК", null).show();
    }

    private void check(boolean automatic) {
        lastCheck = SystemClock.elapsedRealtime();
        run("Проверяем GitHub…", automatic, () -> {
            Release release;
            try {
                release = Release.latest();
            } catch (Exception e) {
                if (automatic) return null;
                throw e;
            }
            if (cancelled) return null;
            PackageInfo app = tv.getPackageManager().getPackageInfo(tv.getPackageName(), 0);
            if (release.code <= Release.build(app)) {
                if (automatic) return null;
                return () -> message("Установлена версия " + app.versionName + ". Новых выпусков нет.");
            }
            return () -> offer(release);
        });
    }

    private void offer(Release release) {
        box().setMessage("Доступна версия " + release.version + ". Скачать обновление из GitHub? Установку подтвердите на ТВ.")
                .setNegativeButton("Позже", null)
                .setPositiveButton("Скачать", (x, y) -> download(release)).show();
    }

    private void download(Release release) {
        if (Build.VERSION.SDK_INT >= 26 && !tv.getPackageManager().canRequestPackageInstalls()) {
            box().setMessage("Разрешите установку из HDrezka TV+, вернитесь и нажмите «Скачать».")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Настройки", (d, i) -> {
                        try {
                            tv.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + tv.getPackageName())));
                            offer(release);
                        } catch (RuntimeException e) {
                            message("Разрешите установку для HDrezka TV+ в настройках безопасности телевизора.");
                        }
                    }).show();
            return;
        }
        run("Загружаем APK и проверяем подпись…", false, () -> {
            release.download(tv);
            return () -> {
                Uri uri = Uri.parse("content://" + tv.getPackageName() + ".provider/updates/tv.apk");
                try {
                    tv.startActivity(new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                } catch (RuntimeException e) {
                    message("Не удалось открыть установщик Android. Проверьте разрешение на установку приложений.");
                }
            };
        });
    }
}
