package com.audix;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;

/** Entrega um arquivo a outro app (instalador, visualizador). Não é exportado: só com permissão concedida. */
public class Provedor extends ContentProvider {
    static Uri uri(File f) {
        return new Uri.Builder().scheme("content").authority("com.audix.arquivos").path(f.getAbsolutePath()).build();
    }
    static String mime(String nome) {
        int p = nome.lastIndexOf('.');
        String e = p < 0 ? "" : nome.substring(p + 1).toLowerCase();
        if (e.equals("apk")) return "application/vnd.android.package-archive";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
        return m == null ? "*/*" : m;
    }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String modo) throws FileNotFoundException {
        return ParcelFileDescriptor.open(new File(u.getPath()), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri u) { return mime(u.getPath()); }
    @Override public Cursor query(Uri u, String[] col, String s, String[] a, String o) {
        File f = new File(u.getPath());
        MatrixCursor c = new MatrixCursor(new String[]{"_display_name", "_size"});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
