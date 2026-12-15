package com.efootball.cfg;

import java.util.List;

final class Finder {
    /** Mencari (dan membuat bila perlu) folder Saved/Config/Android milik game. */
    static Dir findConfig(Dir root, String pkg) throws Exception {
        Dir r = root;
        if (r.child("files", false) == null) {
            Dir p = r.child(pkg, false);
            if (p != null) r = p;
        }
        Dir files = r.child("files", false);
        if (files == null) files = r;
        Dir ue = files.child("UE4Game", false);
        if (ue == null) {
            throw new Exception("Folder UE4Game tidak ditemukan. Buka game sekali sampai masuk menu, lalu coba lagi.");
        }
        Dir project = null;
        List<Dir> all = ue.dirs();
        for (Dir d : all) {
            if (d.name().equals("Engine")) continue;
            if (project == null) project = d;
            if (d.child(d.name(), false) != null || d.child("Saved", false) != null) {
                project = d;
                break;
            }
        }
        if (project == null) throw new Exception("Folder proyek di dalam UE4Game tidak ditemukan.");
        Dir inner = project.child(project.name(), false);
        if (inner == null) {
            for (Dir d : project.dirs()) {
                if (d.child("Saved", false) != null) { inner = d; break; }
            }
        }
        if (inner == null) inner = project.child(project.name(), true);
        if (inner == null) throw new Exception("Tidak bisa membuka folder proyek " + project.name() + ".");
        Dir saved = inner.child("Saved", true);
        Dir config = saved == null ? null : saved.child("Config", true);
        Dir android = config == null ? null : config.child("Android", true);
        if (android == null) throw new Exception("Tidak bisa membuat folder Saved/Config/Android.");
        return android;
    }
}
