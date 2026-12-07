package com.crb.tv;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
<<<<<<< HEAD
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * ContentProvider internal untuk menyajikan file APK hasil download update
 * ke installer sistem Android (lengkap dengan metadata DISPLAY_NAME & SIZE).
 */
public final class ApkUpdateProvider extends ContentProvider {

    public static final String AUTHORITY = "com.crb.tv.apkprovider";

    @Override
    public boolean onCreate() {
        return true;
    }

    private File getUpdateApkFile() {
        if (getContext() == null) return null;
        File updateDir = new File(getContext().getCacheDir(), "updates");
        return new File(updateDir, "CrbLauncher-update.apk");
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File apkFile = getUpdateApkFile();
        if (apkFile == null || !apkFile.exists() || !apkFile.isFile()) {
            throw new FileNotFoundException("Update APK not found");
        }
        return ParcelFileDescriptor.open(apkFile, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File apkFile = getUpdateApkFile();
        String[] cols = (projection != null && projection.length > 0)
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};

        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = "CrbLauncher-update.apk";
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = (apkFile != null && apkFile.exists()) ? apkFile.length() : 0L;
            } else {
                row[i] = null;
            }
        }
        cursor.addRow(row);
        return cursor;
=======
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * ContentProvider internal untuk menyajikan file APK hasil download update
 * ke installer sistem Android (tanpa ketergantungan FileProvider eksternal).
 */
public final class ApkUpdateProvider extends ContentProvider {

    public static final String AUTHORITY = "com.crb.tv.apkprovider";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (getContext() == null) {
            throw new FileNotFoundException("Context unavailable");
        }
        File updateDir = new File(getContext().getCacheDir(), "updates");
        File apkFile = new File(updateDir, "CrbLauncher-update.apk");
        if (!apkFile.exists() || !apkFile.isFile()) {
            throw new FileNotFoundException("Update APK not found: " + apkFile.getAbsolutePath());
        }
        return ParcelFileDescriptor.open(apkFile, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
>>>>>>> branch 'main' of https://github.com/marid4/MiTV4a-Launcher.git
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
