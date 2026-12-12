package com.deviceagent.app;

import android.content.Context;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import com.deviceagent.daemon.Starter;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.io.FileNotFoundException;

/** A user-requested, one-use USB start. Never stage credentials in shared storage. */
public final class StartScripts extends ContentProvider {
    private static long validUntil;

    public static File file(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) dir = context.getFilesDir();
        return new File(dir, "start.sh");
    }

    public static String oneLiner(Context context) {
        return "adb shell \"content read --uri content://" + context.getPackageName() + ".startup/start | sh\"";
    }

    public static String configJson(Context context, AgentConfig config) {
        return Starter.configJson(
                config.relayUrl,
                config.deviceToken,
                config.localToken,
                config.deviceName,
                BuildInfo.VERSION,
                apkPath(context),
                context.getPackageName(),
                config.daemonPort,
                config.links,
                config.deviceId,
                config.keepUsbDebugging,
                config.allowShell,
                config.allowScreenOff);
    }

    public static String apkPath(Context context) {
        String src = context.getApplicationInfo().sourceDir;
        return src == null ? "" : src;
    }

    /** Remove any temporary external start.sh so credentials do not sit on shared storage. */
    public static synchronized void cleanup(Context context) {
        validUntil = 0;
        try {
            File f = file(context);
            if (f.exists()) f.delete();
        } catch (Exception ignored) {
        }
    }

    public static synchronized void prepare(Context context) {
        cleanup(context);
        validUntil = SystemClock.elapsedRealtime() + 300_000L;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (Binder.getCallingUid() != 2000 || !"r".equals(mode) || !"/start".equals(uri.getPath())) {
            throw new FileNotFoundException("Use the USB start command from Backstage.");
        }
        synchronized (StartScripts.class) {
            if (SystemClock.elapsedRealtime() >= validUntil) {
                throw new FileNotFoundException("Open the USB start option in Backstage again.");
            }
            validUntil = 0;
        }
        long caller = Binder.clearCallingIdentity();
        try {
            Context context = getContext();
            String script = Starter.writeConfigAndStart(apkPath(context), configJson(context, AgentConfig.load(context)));
            return openPipeHelper(uri, "application/octet-stream", null, script, (output, source, type, options, value) -> {
                try (var stream = new ParcelFileDescriptor.AutoCloseOutputStream(output)) {
                    stream.write(value.getBytes(StandardCharsets.UTF_8));
                } catch (java.io.IOException disconnected) {
                    // A disconnected computer must request a new start.
                }
            });
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
    }

    @Override public String getType(Uri uri) { return "application/octet-stream"; }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o) { return null; }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
}
