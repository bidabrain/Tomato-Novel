package com.thl.book.fanqie;

import android.content.Context;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.annotation.RequiresApi;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * 登录信息：用系统密钥库里的密钥加密，存在不参与系统备份的目录。
 * 密钥不能导出，所以文件被复制到别的设备也解不开。
 */
final class AccountStore {

    static final class Account {
        String id = "", name = "", cookie = "";
        boolean expired;
    }

    private static final String ALIAS = "fanqie_account";
    private static final int IV = 12;

    private AccountStore() {}

    /** 密钥库的 AES 要安卓 6 以上。 */
    static boolean supported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M;
    }

    private static File file(Context ctx) {
        return new File(Files.dir(ctx), "account.bin");
    }

    /** 没登录、或密钥已经不在（解不开）时返回 null。 */
    static Account load(Context ctx) {
        if (!supported()) return null;
        try {
            byte[] raw = Files.read(file(ctx));
            if (raw == null || raw.length <= IV) return null;
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, raw, 0, IV));
            String json = new String(c.doFinal(raw, IV, raw.length - IV), StandardCharsets.UTF_8);
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            Account a = new Account();
            a.id = FanqieJson.text(o, "id");
            a.name = FanqieJson.text(o, "name");
            a.cookie = FanqieJson.text(o, "cookie");
            a.expired = "true".equals(FanqieJson.text(o, "expired"));
            return a.id.isEmpty() || a.cookie.isEmpty() ? null : a;
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            return null;
        }
    }

    static void save(Context ctx, Account a) throws IOException {
        if (!supported()) throw new IOException("unsupported");
        JsonObject o = new JsonObject();
        o.addProperty("id", a.id);
        o.addProperty("name", a.name);
        o.addProperty("cookie", a.cookie);
        o.addProperty("expired", a.expired);
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            if (iv.length != IV) throw new IOException("iv");
            byte[] body = c.doFinal(o.toString().getBytes(StandardCharsets.UTF_8));
            byte[] out = Arrays.copyOf(iv, IV + body.length);
            System.arraycopy(body, 0, out, IV, body.length);
            Files.write(file(ctx), out);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IOException("encrypt");
        }
    }

    static void clear(Context ctx) {
        file(ctx).delete();
        if (!supported()) return;
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            ks.deleteEntry(ALIAS);
        } catch (IOException | GeneralSecurityException ignored) {}
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private static SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        java.security.Key old = ks.getKey(ALIAS, null);
        if (old instanceof SecretKey) return (SecretKey) old;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return g.generateKey();
    }
}
