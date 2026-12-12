package com.deviceagent.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;
import com.deviceagent.rpc.SimpleHttp;
import com.deviceagent.tools.Json;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Android Share sheet target: accepts links, text, photos, screenshots, or PDFs
 * from any app and hands them to the local Backstage inbox + event push.
 */
public final class ShareToAgentActivity extends Activity {
    private static final long MAX_FILE_BYTES = 25L * 1024 * 1024;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        if (intent == null) {
            finish();
            return;
        }
        final String action = intent.getAction();
        final String mime = intent.getType() == null ? "text/plain" : intent.getType();
        final String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        final String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        final String referrer = getReferrer() == null ? "" : getReferrer().getHost();
        final List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) uris.add(stream);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }

        new Thread(() -> {
            List<Map<String,Object>> files = new ArrayList<>();
            String message = AppCopy.SHARE_FAILED_TOAST;
            try {
                if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
                if ((text == null || text.isBlank()) && (subject == null || subject.isBlank()) && uris.isEmpty()) return;
                AgentConfig cfg = AgentConfig.load(this);
                if (cfg.localToken.isBlank() || ConnectionRecovery.verifiedHealth(cfg.daemonPort, cfg.localToken, 2500) == null) return;
                for (Uri uri : uris) files.add(stage(uri, mime));
                Map<String,Object> body = new LinkedHashMap<>();
                body.put("mimeType", mime);
                if (text != null && !text.isBlank()) body.put("text", text);
                if (subject != null && !subject.isBlank()) body.put("subject", subject);
                if (referrer != null && !referrer.isBlank()) body.put("sourceApp", referrer);
                if (!files.isEmpty()) body.put("files", files);
                String payload = Json.stringify(body);
                String auth = com.deviceagent.crypto.LocalAuth.requestHeader(cfg.localToken,"POST","/inbox",payload);
                String raw = SimpleHttp.requestOnceWithHeaders("POST","http://127.0.0.1:" + cfg.daemonPort + "/inbox",
                        payload,5000,Map.of("X-Backstage-Auth",auth));
                if (!Boolean.TRUE.equals(Json.object(raw).get("ok"))) throw new java.io.IOException();
                message = AppCopy.SHARED_TOAST;
            } catch (Exception e) {
                for (var file : files) new File(getCacheDir(), "inbox/" + Uri.parse((String)file.get("path")).getPathSegments().get(1)).delete();
                if (e instanceof java.io.EOFException) message = AppCopy.SHARE_TOO_LARGE;
            } finally {
                // The sender grants URI access only while the activity remains alive.
                String feedback = message;
                runOnUiThread(() -> {
                    Toast.makeText(this, feedback, Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        }, "backstage-share-inbox").start();
    }

    private Map<String,Object> stage(Uri uri, String fallbackMime) throws java.io.IOException {
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null) throw new java.io.IOException();
        String authority = uri.getAuthority().substring(uri.getAuthority().lastIndexOf('@')+1);
        if (authority.equals(getPackageName()) || authority.startsWith(getPackageName()+".")) throw new java.io.IOException();
        File dir = new File(getCacheDir(), "inbox");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException();
        File[] existing = dir.listFiles();
        if (existing != null) for (File old : existing) {
            if (old.isFile() && old.lastModified() < System.currentTimeMillis()-86_400_000L) old.delete();
        }
        String name = displayName(this,uri);
        String mime = getContentResolver().getType(uri);
        String id = UUID.randomUUID().toString().replace("-","");
        File dest = new File(dir,id);
        long total = 0;
        try (InputStream in=getContentResolver().openInputStream(uri); FileOutputStream out=new FileOutputStream(dest)) {
            if (in == null) throw new java.io.IOException();
            byte[] buffer = new byte[16*1024];
            int n;
            while ((n=in.read(buffer)) != -1) {
                total += n;
                if (total > MAX_FILE_BYTES) throw new java.io.EOFException();
                out.write(buffer,0,n);
            }
        } catch (Exception e) {
            dest.delete();
            throw e;
        }
        String safeName=name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeName.equals(".") || safeName.equals("..")) safeName="shared-file";
        String path="content://"+getPackageName()+".shares/inbox/"+id+"/"+safeName;
        return Json.mapOf("name",name,"mimeType",mime==null?fallbackMime:mime,"path",path,"size",total);
    }

    private static String displayName(android.content.Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isBlank()) return n;
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return last == null || last.isBlank() ? "shared-file" : last;
    }
}
