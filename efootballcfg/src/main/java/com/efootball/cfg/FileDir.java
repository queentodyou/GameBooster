package com.efootball.cfg;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

final class FileDir implements Dir {
    private final File f;

    FileDir(File f) {
        this.f = f;
    }

    @Override public String name() {
        return f.getName();
    }

    @Override public Dir child(String n, boolean create) {
        File c = new File(f, n);
        if (c.isDirectory() || (create && c.mkdirs())) return new FileDir(c);
        return null;
    }

    @Override public List<Dir> dirs() {
        List<Dir> out = new ArrayList<>();
        File[] a = f.listFiles();
        if (a != null) for (File x : a) if (x.isDirectory()) out.add(new FileDir(x));
        return out;
    }

    @Override public boolean hasFile(String n) {
        return new File(f, n).isFile();
    }

    @Override public String read(String n) throws Exception {
        File c = new File(f, n);
        return c.isFile() ? new String(Files.readAllBytes(c.toPath()), StandardCharsets.UTF_8) : null;
    }

    @Override public void write(String n, String text) throws Exception {
        Files.write(new File(f, n).toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    @Override public boolean delete(String n) {
        return new File(f, n).delete();
    }
}
