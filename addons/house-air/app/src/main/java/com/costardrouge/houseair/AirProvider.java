package com.costardrouge.houseair;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/**
 * Hands the last message to the launcher: call("read") answers a Bundle with "json", the feed's message as it came.
 * Only for apps signed with this app's key. It holds measures, never the broker's address or password.
 */
public final class AirProvider extends ContentProvider {
    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        int caller = Binder.getCallingUid();
        if (caller != Process.myUid() && getContext().getPackageManager().checkSignatures(caller, Process.myUid())
                != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Not signed with this app's key");
        }
        if (!"read".equals(method)) return null;
        long identity = Binder.clearCallingIdentity();
        try {
            Bundle answer = new Bundle();
            answer.putString("json", Feed.get(getContext(), false).json);
            return answer;
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
