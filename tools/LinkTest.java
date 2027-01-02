package com.pcremote.app;

import java.net.URL;
import javax.net.ssl.*;

public final class LinkTest {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            String fixture = "x".repeat(64);
            byte[] data = SecureLink.packet(fixture, 'M', -4, 17, 1);
            for (byte b : data) System.out.printf("%02x", b);
            System.out.println();
            for (int i=0; i<2000; i++) SecureLink.packet(fixture, 'S', i, -i, i);
            long start = System.nanoTime();
            for (int i=0; i<20000; i++) SecureLink.packet(fixture, 'S', i, -i, i);
            System.out.println("JVM UDP seal ns/op: " + (System.nanoTime()-start)/20000);
            return;
        }
        String ip = "127.0.0.1";
        String pin = SecureLink.probe(ip);
        if (pin.length() != 64) throw new AssertionError();
        URL url = new URL("https", ip, SecureLink.PORT, "/api/health");
        for (boolean valid : new boolean[]{true,false}) {
            HttpsURLConnection c = (HttpsURLConnection)url.openConnection();
            c.setReadTimeout(3000);
            c.setConnectTimeout(3000);
            SecureLink.configure(c,ip,valid ? pin : "0".repeat(64));
            try {
                if (c.getResponseCode()!=200 || !valid) throw new AssertionError();
                System.out.println("Pinned health OK " + c.getCipherSuite());
            } catch (SSLException rejected) {
                if (valid) throw rejected;
                System.out.println("Wrong pin rejected");
            } finally { c.disconnect(); }
        }
    }
}
