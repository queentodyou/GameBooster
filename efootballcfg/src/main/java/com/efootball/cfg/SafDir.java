package com.efootball.cfg;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class SafDir implements Dir {
    private static final String DIR = DocumentsContract.Document.MIME_TYPE_DIR;
    private final ContentResolver r;
    private final Uri tree;
    private final String id, nm;

    private SafDir(ContentResolver r, Uri tree, String id, String nm) {
        this.r = r;
        this.tree = tree;
        this.id = id;
        this.nm = nm;
    }

    static SafDir root(ContentResolver r, Uri tree) {
        String id = DocumentsContract.getTreeDocumentId(tree);
        return new SafDir(r, tree, id, id.substring(id.lastIndexOf('/') + 1));
    }

    private Uri uri(String docId) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, docId);
    }

    /** Setiap entri: {id, nama, mime}. */
    private List<String[]> list() {
        List<String[]> out = new ArrayList<>();
        Uri u = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        try (Cursor c = r.query(u, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            while (c != null && c.moveToNext()) out.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
        } catch (Exception ignored) {
            // folder tidak bisa dibaca; dianggap kosong
        }
        return out;
    }

    @Override public String name() {
        return nm;
    }

    @Override public Dir child(String n, boolean create) {
        for (String[] e : list()) if (e[1].equals(n) && DIR.equals(e[2])) return new SafDir(r, tree, e[0], n);
        if (create) {
            try {
                Uri u = DocumentsContract.createDocument(r, uri(id), DIR, n);
                if (u != null) return new SafDir(r, tree, DocumentsContract.getDocumentId(u), n);
            } catch (Exception ignored) {
                // gagal membuat folder
            }
        }
        return null;
    }

    @Override public List<Dir> dirs() {
        List<Dir> out = new ArrayList<>();
        for (String[] e : list()) if (DIR.equals(e[2])) out.add(new SafDir(r, tree, e[0], e[1]));
        return out;
    }

    private String[] file(String n) {
        for (String[] e : list()) if (e[1].equals(n) && !DIR.equals(e[2])) return e;
        return null;
    }

    @Override public boolean hasFile(String n) {
        return file(n) != null;
    }

    @Override public String read(String n) throws Exception {
        String[] e = file(n);
        if (e == null) return null;
        try (InputStream in = r.openInputStream(uri(e[0]))) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int k;
            while (in != null && (k = in.read(buf)) > 0) b.write(buf, 0, k);
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @Override public void write(String n, String text) throws Exception {
        delete(n);
        // octet-stream agar sistem tidak menambahkan ".txt" di belakang nama
        Uri u = DocumentsContract.createDocument(r, uri(id), "application/octet-stream", n);
        if (u == null) throw new Exception("Sistem menolak membuat file " + n);
        try (OutputStream o = r.openOutputStream(u, "wt")) {
            o.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    @Override public boolean delete(String n) {
        String[] e = file(n);
        if (e == null) return false;
        try {
            return DocumentsContract.deleteDocument(r, uri(e[0]));
        } catch (Exception ex) {
            return false;
        }
    }
}
