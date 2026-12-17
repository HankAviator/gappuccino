package io.github.hankaviator.phoset;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.MediaStore;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;

import io.github.hankaviator.gappuccino.runtime.HookRuntime;
import io.github.hankaviator.gappuccino.runtime.Reflection;

/** Fallback for backed-up originals that Photos 8.4 leaves out of its review queue. */
final class RemoteTrash {
    private static final long DAY = 86_400_000L;
    private static final String MATCH = """
            SELECT l.content_uri,l.dedup_key,l.size_bytes,r.trash_timestamp
            FROM local_media l JOIN remote_media r USING(dedup_key)
            WHERE l.state=0 AND l.desired_state=0 AND l.is_backup_processed=1
              AND l.is_pending=0 AND coalesce(l.is_edited,0)=0
              AND r.state=2 AND r.trash_timestamp BETWEEN ? AND ?
              AND l.first_backup_timestamp > 0 AND l.first_backup_timestamp < r.trash_timestamp
              AND l.added_timestamp < r.trash_timestamp AND l.filename=r.filename
              AND NOT EXISTS (SELECT 1 FROM remote_media a WHERE a.dedup_key=l.dedup_key AND a.state=0)
              AND NOT EXISTS (SELECT 1 FROM local_media b WHERE b.dedup_key=l.dedup_key AND b._id<>l._id)
            """;

    static synchronized void check(Context context, ClassLoader loader, int account) {
        try {
            var open = loader.loadClass("cdsv").getDeclaredMethod("a", Context.class, int.class);
            open.setAccessible(true);
            Object wrapper = open.invoke(null, context, account);
            SQLiteDatabase db = (SQLiteDatabase) Reflection.getObjectField(wrapper, "g");
            var prefs = context.getSharedPreferences("gappuccino_trash", Context.MODE_PRIVATE);
            String key = "through_" + account;
            long now = System.currentTimeMillis();
            long since = Math.max(now - DAY, prefs.getLong(key, 0) + 1);
            var items = new ArrayList<Uri>();
            long through = 0;
            try (var rows = db.rawQuery(MATCH, new String[]{Long.toString(since), Long.toString(now)})) {
                while (rows.moveToNext()) {
                    Uri uri = Uri.parse(rows.getString(0));
                    if (!uri.toString().matches("content://media/external/(images|video)/media/[0-9]+")) continue;
                    long time = rows.getLong(3);
                    if (!matches(context, uri, rows.getString(1), rows.getLong(2), time)) continue;
                    items.add(uri);
                    through = Math.max(through, time);
                }
            }
            if (items.isEmpty() || !FeatureFlags.isEnabled(FeatureFlags.RECONCILE_CHANGES)) return;
            var request = MediaStore.createTrashRequest(context.getContentResolver(), items, true);
            request.send();
            prefs.edit().putLong(key, through).apply();
            OutOfSyncUiReconciler.log("requested device trash for " + items.size() + " verified originals");
        } catch (Exception error) {
            HookRuntime.log(error);
        }
    }

    private static boolean matches(Context context, Uri uri, String key, long size, long time)
            throws Exception {
        var resolver = context.getContentResolver();
        try (var row = resolver.query(uri, new String[]{"_size","date_modified","is_trashed","is_pending"},
                null, null, null)) {
            if (row == null || !row.moveToFirst() || size <= 0 || row.getLong(0) != size
                    || row.getLong(1) * 1000 >= time || row.getInt(2) != 0 || row.getInt(3) != 0) return false;
        }
        // Photos dedup keys are URL-safe, unpadded SHA-1 of the original file.
        var digest = MessageDigest.getInstance("SHA-1");
        try (var stream = resolver.openInputStream(uri)) {
            if (stream == null) return false;
            byte[] buffer = new byte[65536];
            for (int n; (n = stream.read(buffer)) != -1;) digest.update(buffer, 0, n);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest()).equals(key);
    }
}
