package com.pcremote.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import javax.net.ssl.HttpsURLConnection;

/** Same bounded, signed release record as the two Windows hosts. */
final class UpdateFeed {
    private static final String FEED = "https://raw.githubusercontent.com/JukeNews/BloodyRemote/main/updates-v2.txt";
    private static final String ROOT = "https://github.com/JukeNews/BloodyRemote/releases/";
    private static final String MODULUS = "d68189f1ca47c84542db381875cd1c666377bcc4f17f40834b5aa57d476177d6d3593ab2931bad802b6bcbdf111a0addf23fde1a3db86e72dc6d5770c71880b6fd0959cb1cbd1b3b46cc6091f4cbede1ae6bbf819418ba592ec514ae0e719d54c8e0891e091b4c70c0c02170d2044539fdbe0c8b34feddabe6f618d5d0e412e099b2b112e9fc04cfff7ca07476f80f1eeffe254ff606845a3052ffea7110e239708ec21141d009d7a3ea74939de4b255b9eee15d7b3977b3fefaa89fbdb99d9253567f7acf0995fb569ea337ac16d56ffb8c667782c18eb4dca6a9e22b5cdd7f6449016fb872b66f69bbbd2c9c2cb73ed5b747f1bb2a592f0112fb5bc5cceef1c1720a4ac6aef9eaa0066f6898818e668ecc9ba39f6936603ad465e6010f024bc525d72b16a9b91aa64d6752ba837e7087f46e0c448f57df0bb679b2595cfe35a4576e4ad81d455558b924597c063ce582ce0de2dabdca3bf2635cc4f672a1b88e81b99a2e535004dc799bf58cd00dad0defc4d6e767429d980c09a932f66219";
    final int build;
    final String version;
    private final byte[] digest;

    private UpdateFeed(String[] fields) {
        build = Integer.parseInt(fields[1]);
        version = fields[2];
        digest = unhex(fields[5]);
    }

    private static byte[] unhex(String hex) {
        byte[] result = new byte[hex.length()/2];
        for (int i = 0; i < result.length; ++i)
            result[i] = (byte)Integer.parseInt(hex.substring(2*i, 2*i+2), 16);
        return result;
    }

    static UpdateFeed parse(byte[] bytes) throws Exception {
        if (bytes.length > 2048) throw new SecurityException();
        String[] parts = new String(bytes, StandardCharsets.US_ASCII).split("\n", -1);
        if (parts.length != 3 || !parts[2].isEmpty() || !parts[1].matches("[0-9a-f]{768}"))
            throw new SecurityException();
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(KeyFactory.getInstance("RSA").generatePublic(
            new RSAPublicKeySpec(new BigInteger(MODULUS, 16), BigInteger.valueOf(65537))));
        verifier.update(parts[0].getBytes(StandardCharsets.US_ASCII));
        if (!verifier.verify(unhex(parts[1])) || !parts[0].matches(
                "BloodyRemote/1 [1-9][0-9]{0,8} [0-9]{1,9}(\\.[0-9]{1,9}){2}( [0-9a-f]{64}){3}"))
            throw new SecurityException();
        return new UpdateFeed(parts[0].split(" "));
    }

    static UpdateFeed latest() throws Exception {
        return parse(fetch(FEED, 2048));
    }

    byte[] download() throws Exception {
        byte[] apk = fetch(ROOT + "download/v" + version + "/bloody-remote-android-v" + version + ".apk",
                32 * 1024 * 1024);
        verify(apk);
        return apk;
    }

    void verify(byte[] apk) throws Exception {
        if (!MessageDigest.isEqual(digest, MessageDigest.getInstance("SHA-256").digest(apk)))
            throw new SecurityException();
    }

    static boolean trusted(String url) {
        return url != null && (FEED.equals(url) || url.startsWith("https://github.com/") ||
                url.startsWith("https://release-assets.githubusercontent.com/") ||
                url.startsWith("https://objects.githubusercontent.com/"));
    }

    private static byte[] fetch(String url, int limit) throws IOException {
        long start = System.nanoTime();
        for (int hop = 0; hop < 5 && trusted(url); ++hop) {
            HttpsURLConnection c = (HttpsURLConnection)new URL(url).openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "BloodyRemote-Updater");
                int status = c.getResponseCode();
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    url = c.getHeaderField("Location");
                    continue;
                }
                if (status != 200 || c.getContentLengthLong() > limit) throw new IOException();
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream data = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int n; (n = in.read(buf)) != -1;) {
                        if (data.size() + n > limit || System.nanoTime() - start > 90_000_000_000L)
                            throw new IOException();
                        data.write(buf, 0, n);
                    }
                    return data.toByteArray();
                }
            } finally {
                c.disconnect();
            }
        }
        throw new IOException();
    }
}
