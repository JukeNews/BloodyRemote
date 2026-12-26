package com.pcremote.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public final class UpdateTest {
    public static void main(String[] args) throws Exception {
        byte[] record = Files.readAllBytes(Path.of("updates-v2.txt"));
        UpdateFeed feed = UpdateFeed.parse(record);
        if (feed.build != Integer.parseInt(args[0]) || UpdateFeed.trusted("http://github.com/") ||
                UpdateFeed.trusted("https://github.com.attacker.invalid/")) throw new AssertionError();
        for (int i : new int[]{0, 15, record.length - 5, record.length - 1}) {
            byte[] changed = record.clone();
            changed[i] ^= 1;
            try {
                UpdateFeed.parse(changed);
                throw new AssertionError("Accepted modified record");
            } catch (SecurityException expected) { }
        }
        byte[] apk = Files.readAllBytes(Path.of("bloody-remote-android-v" + feed.version + ".apk"));
        feed.verify(apk);
        if (args.length > 1 && !Arrays.equals(apk, UpdateFeed.latest().download())) throw new AssertionError();
        apk[100] ^= 1;
        try {
            feed.verify(apk);
            throw new AssertionError("Accepted modified APK");
        } catch (SecurityException expected) { }
        System.out.println("Android feed, APK, host policy and tamper rejection verified.");
    }
}
