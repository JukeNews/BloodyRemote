package com.pcremote.app;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

// Access serialized by PcApi. Bind the ciphertext to the host and transport.
final class PairingStore {
    private static final String ALIAS = "br.pairing.v1";
    private static String saved, binding, value;

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator gen = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }

    static String seal(String token, String host) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        c.updateAAD(host.getBytes(StandardCharsets.UTF_8));
        byte[] body = c.doFinal(token.getBytes(StandardCharsets.UTF_8));
        if (c.getIV().length != 12) throw new java.security.GeneralSecurityException();
        byte[] payload = ByteBuffer.allocate(12 + body.length).put(c.getIV()).put(body).array();
        return "v1." + Base64.encodeToString(payload, Base64.NO_WRAP);
    }

    static String read(String data, String host) throws Exception {
        if (data.equals(saved) && host.equals(binding)) return value;
        byte[] payload = Base64.decode(data.substring(3), Base64.NO_WRAP);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, payload, 0, 12));
        c.updateAAD(host.getBytes(StandardCharsets.UTF_8));
        value = new String(c.doFinal(payload, 12, payload.length - 12), StandardCharsets.UTF_8);
        binding = host;
        saved = data;
        return value;
    }
}
