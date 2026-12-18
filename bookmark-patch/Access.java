package quick;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Called from the update worker only. Store an IV and authenticated ciphertext. */
final class Access {
    private static final String KEY = "quick.github.ota.v1";
    private static final String STORE = "AndroidKeyStore";
    private final AtomicFile file;

    Access(Context context) {
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), "github.bin"));
    }

    boolean exists() { return file.getBaseFile().exists(); }

    private KeyStore store() throws Exception {
        KeyStore ks = KeyStore.getInstance(STORE);
        ks.load(null);
        return ks;
    }

    void clear() throws Exception {
        file.delete();
        store().deleteEntry(KEY);
    }

    void save(String value) throws Exception {
        SecretKey key = (SecretKey)store().getKey(KEY, null);
        if (key == null) {
            KeyGenerator gen = KeyGenerator.getInstance("AES", STORE);
            gen.init(new KeyGenParameterSpec.Builder(KEY,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
            key = gen.generateKey();
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] ciphertext = cipher.doFinal(value.getBytes(UTF_8));
        if (cipher.getIV().length != 12) throw new IllegalStateException();
        FileOutputStream out = file.startWrite();
        try {
            out.write(cipher.getIV());
            out.write(ciphertext);
            file.finishWrite(out);
        } catch (Exception ex) {
            file.failWrite(out);
            throw ex;
        }
    }

    String read() throws Exception {
        byte[] data = file.readFully();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, store().getKey(KEY, null),
                new GCMParameterSpec(128, data, 0, 12));
        return new String(cipher.doFinal(data, 12, data.length - 12), UTF_8);
    }
}
