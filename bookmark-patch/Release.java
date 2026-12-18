package quick;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Release {
    private static final String API = "https://api.github.com/repos/nefedovnd/hdrezka-tv/releases/";
    private static final Pattern NAME = Pattern.compile("HDrezkaTV-([0-9]+\\.[0-9]+\\.[0-9]+)-([1-9][0-9]{0,8})\\.apk");
    private static final String CERT = "48e42f68ecdd932c9aa1f008d2ec97492913068646c79cc0e5d42465dd20db76";
    final String version, digest;
    final int code;
    final long id, size;

    static class Problem extends IOException {
        Problem(String message) { super(message); }
    }

    private Release(JSONObject asset, Matcher match) throws Exception {
        version = match.group(1);
        code = Integer.parseInt(match.group(2));
        digest = asset.getString("digest");
        size = asset.getLong("size");
        id = asset.getLong("id");
        if (id <= 0 || size <= 0 || size > 100 * 1024 * 1024 ||
                !digest.matches("sha256:[0-9a-f]{64}")) throw new Problem("Неверные данные APK в выпуске.");
    }

    static Release latest(String token) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        fetch(token, "latest", body, 1024 * 1024, false);
        JSONObject release = new JSONObject(new String(body.toByteArray(), UTF_8));
        JSONArray files = release.getJSONArray("assets");
        for (int i = 0; i < files.length(); i++) {
            JSONObject asset = files.getJSONObject(i);
            Matcher match = NAME.matcher(asset.getString("name"));
            if (match.matches() && ("v" + match.group(1)).equals(release.getString("tag_name"))
                    && "uploaded".equals(asset.getString("state"))) return new Release(asset, match);
        }
        throw new Problem("В последнем выпуске GitHub нет подходящего APK.");
    }

    private static void fetch(String token, String path, OutputStream out, long limit, boolean binary)
            throws Exception {
        URL url = new URL(API + path);
        for (int hop = 0; hop < 4; hop++) {
            if (hop > 0 && (!binary || !url.getProtocol().equals("https")
                    || !url.getHost().endsWith(".githubusercontent.com") || url.getUserInfo() != null
                    || (url.getPort() != -1 && url.getPort() != 443))) {
                throw new Problem("Неизвестный адрес загрузки. Установка отменена.");
            }
            HttpsURLConnection http = (HttpsURLConnection)url.openConnection();
            try {
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(12000);
                http.setReadTimeout(25000);
                http.setUseCaches(false);
                http.setRequestProperty("User-Agent", "HDrezkaTV-Quick");
                if (hop == 0) {
                    http.setRequestProperty("Authorization", "Bearer " + token);
                    http.setRequestProperty("Accept", binary ? "application/octet-stream" : "application/vnd.github+json");
                }
                int status = http.getResponseCode();
                if (status == 302 || status == 307) {
                    url = new URL(url, http.getHeaderField("Location"));
                    continue;
                }
                if (status == 401 || status == 403 || status == 404)
                    throw new Problem("GitHub (" + status + "). Проверьте срок токена, доступ к hdrezka-tv и право чтения Contents.");
                if (status != 200) throw new Problem("GitHub (" + status + "). Повторите проверку позже.");
                try (InputStream input = http.getInputStream()) {
                    byte[] data = new byte[32768];
                    long count = 0;
                    for (int n; (n = input.read(data)) != -1;) {
                        count += n;
                        if (count > limit) throw new Problem("Превышен размер файла.");
                        out.write(data, 0, n);
                    }
                }
                return;
            } finally { http.disconnect(); }
        }
        throw new Problem("Слишком много перенаправлений.");
    }

    private static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes) s.append(Integer.toHexString((b & 255) + 256).substring(1));
        return s.toString();
    }

    static long build(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    void download(Context context, String token) throws Exception {
        File folder = new File(context.getCacheDir(), "updates");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException();
        File apk = new File(folder, "tv.apk");
        File tmp = new File(folder, "download.part");
        try {
            try (FileOutputStream stream = new FileOutputStream(tmp)) {
                fetch(token, "assets/" + id, stream, size, true);
            }
            verify(context, tmp);
            if (!tmp.renameTo(apk)) throw new IOException();
        } finally { tmp.delete(); }
    }

    void verify(Context context, File apk) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (FileInputStream stream = new FileInputStream(apk)) {
            byte[] data = new byte[32768];
            for (int n; (n = stream.read(data)) != -1;) sha.update(data, 0, n);
        }
        if (apk.length() != size || !digest.equals("sha256:" + hex(sha.digest())))
            throw new Problem("Контрольная сумма APK не совпала. Установка отменена.");
        PackageManager pm = context.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
        if (info == null || !context.getPackageName().equals(info.packageName)
                || !version.equals(info.versionName) || build(info) != code
                || code <= build(pm.getPackageInfo(context.getPackageName(), 0))
                || info.signatures == null || info.signatures.length != 1
                || !CERT.equals(hex(sha.digest(info.signatures[0].toByteArray()))))
            throw new Problem("Не совпали пакет, версия или подпись APK. Установка отменена.");
    }
}
