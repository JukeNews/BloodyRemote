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
    private static final String ROOT = "https://github.com/JukeNews/BloodyRemote/releases/";
    private static final String MODULUS = "c4445f8a49ed25922f9321351af118c46bd4cb8e96146824b6071534b5c5f6afcf38c29bfa3b4e3bc680b9e9731c09fb78f34512affcbdea3d9800fd588c4e015fc5eb997b25a6d7516b82d00991a1d53b3979f0396bd58b4ab6ff1a47485a74ef48fb3b3cda63bd047d9289e1ace5d4179bf54192162cca288d6d773878cc6ff80394cb84d3e6ec11c66469feacb880f9374c312f1ba5f1ae94be937d28785724990d75380122622b4c50834a5bb2bfa899ffc83682c02b79db798378a9ad1a4c82718be3bfaae05e57bef77bb82ce4de8c83b147b5ce5d0c8d489d683b250182c0c7097850166c7c62d1e6461ca15cc0a1cff3c2e37d5439c2fcc23eaabe4be623252d2f4b12a104f0c1e4ae5bca2d90a867d82cb6daa742b48b2c1c86498dfedbea7dc80d2b120f1c18cb73a50d0b811ea4de30d7aed33e09edc2987b2d6c7c5d472f9b10094f2f4d7faf8a04366dab7fece0c65259b6dbf57e9e1f12e3585d14db09e8871abef58df0e66698e784e7d175063a090c073bb93da15711a18d";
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
        return parse(fetch(ROOT + "latest/download/updates.txt", 2048));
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
        return url != null && (url.startsWith("https://github.com/") ||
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
