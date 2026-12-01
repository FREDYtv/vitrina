package app.vitrina;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

/** Отдаёт системному установщику скачанный APK по content://-ссылке (режим установщика «Intent»). */
public class ApkProvider extends ContentProvider {
    static final String AUTH = "app.vitrina.apk";

    static Uri uriFor(String pkg, File f) {
        return new Uri.Builder().scheme("content").authority(AUTH).appendPath(pkg).appendPath(f.getName()).build();
    }

    private File resolve(Uri u) {
        List<String> seg = u.getPathSegments();
        if (seg.size() != 2 || getContext() == null) return null;
        try {
            File root = new File(getContext().getCacheDir(), "packages").getCanonicalFile();
            File f = new File(new File(root, seg.get(0)), seg.get(1)).getCanonicalFile();
            return f.getPath().startsWith(root.getPath() + File.separator) && f.isFile() ? f : null;
        } catch (IOException e) { return null; }
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) { return "application/vnd.android.package-archive"; }

    @Override public Cursor query(Uri uri, String[] projection, String sel, String[] args, String order) {
        File f = resolve(uri);
        if (f == null) return null;
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{uri.getPathSegments().get(0) + ".apk", f.length()});
        return c;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolve(uri);
        if (f == null) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
