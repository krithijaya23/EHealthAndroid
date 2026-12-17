package com.aarogyarekha.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;

public class FileUtils {

    public static String getFileName(Context context, Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver()
                    .query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) result = cursor.getString(idx);
                }
            }
        }
        if (result == null) {
            result = uri.getPath();
            int cut = result != null ? result.lastIndexOf('/') : -1;
            if (cut != -1) result = result.substring(cut + 1);
        }
        // Ensure it has a valid extension by appending one from MIME if missing
        if (result != null && !result.contains(".")) {
            String mime = context.getContentResolver().getType(uri);
            if (mime != null) {
                String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                if (ext != null) result = result + "." + ext;
            }
        }
        return result;
    }

    public static File getFileFromUri(Context context, Uri uri) throws IOException {
        String fileName = getFileName(context, uri);
        if (fileName == null) {
            // Fallback: derive extension from MIME
            String mime = context.getContentResolver().getType(uri);
            String ext  = mime != null
                    ? MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) : "bin";
            fileName = "upload_" + System.currentTimeMillis() + "." + ext;
        }

        File tempFile = new File(context.getCacheDir(), fileName);
        ContentResolver resolver = context.getContentResolver();

        try (InputStream is = resolver.openInputStream(uri);
             OutputStream os = new FileOutputStream(tempFile)) {
            if (is == null) return null;
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = is.read(buffer)) != -1) {
                os.write(buffer, 0, bytesRead);
            }
        }
        return tempFile;
    }
}
