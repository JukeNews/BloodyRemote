package com.pcremote.app;

import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Locale;
import javax.crypto.*;
import javax.crypto.spec.*;
import javax.net.ssl.*;

final class SecureLink {
    static final int PORT = 9523;
    private static String cachedPin, cachedIp;
    private static HostnameVerifier verifier;
    private static SSLSocketFactory cachedFactory;

    private static final class Pin implements X509TrustManager {
        final String expected;
        String seen;
        Pin(String expected) { this.expected = expected; }
        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        public void checkClientTrusted(X509Certificate[] chain, String type) throws CertificateException {
            throw new CertificateException();
        }
        public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
            if (chain == null || chain.length == 0) throw new CertificateException();
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
                StringBuilder hex = new StringBuilder();
                for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02X", b));
                seen = hex.toString();
            } catch (Exception e) { throw new CertificateException(e); }
            if (!seen.equals(expected)) throw new CertificateException("Check PC fingerprint");
        }
        SSLSocketFactory factory() throws Exception {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{this}, null);
            return context.getSocketFactory();
        }
    }

    // Probe rejects every chain. No HTTP request or pairing data is sent.
    static String probe(String ip) throws Exception {
        Pin probe = new Pin(null);
        try (SSLSocket socket = (SSLSocket) probe.factory().createSocket()) {
            socket.connect(new InetSocketAddress(ip, PORT), 1500);
            socket.setSoTimeout(2500);
            try { socket.startHandshake(); } catch (SSLException rejected) {
                if (probe.seen != null) return probe.seen;
                throw rejected;
            }
            throw new SSLException("Missing certificate");
        }
    }

    static synchronized void configure(HttpsURLConnection connection, String ip, String pin) throws Exception {
        if (!pin.equals(cachedPin) || !ip.equals(cachedIp)) {
            cachedFactory = new Pin(pin).factory();
            cachedPin = pin;
            cachedIp = ip;
            verifier = (host, session) -> ip.equalsIgnoreCase(host);
        }
        connection.setSSLSocketFactory(cachedFactory);
        // The exact certificate is authenticated by Pin, independent of DHCP or DNS.
        connection.setHostnameVerifier(verifier);
    }

    // Confined to the single UDP executor.
    private static String previous;
    private static SecretKeySpec key;
    private static final java.security.SecureRandom random = new java.security.SecureRandom();
    private static long last;
    static byte[] packet(String token, char kind, int a, int b, long nanos) throws Exception {
        if (!token.equals(previous)) {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(token.getBytes(StandardCharsets.US_ASCII), "HmacSHA256"));
            key = new SecretKeySpec(mac.doFinal("BloodyRemote UDP v1".getBytes(StandardCharsets.US_ASCII)), "AES");
            previous = token;
        }
        last = Math.max(last + 1, nanos);
        byte[] out = new byte[37];
        ByteBuffer.wrap(out).putInt(random.nextInt()).putLong(last);
        byte[] plain = ByteBuffer.allocate(9).put((byte)kind).putInt(a).putInt(b).array();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, out, 0, 12));
        cipher.doFinal(plain, 0, 9, out, 12);
        return out;
    }
}
