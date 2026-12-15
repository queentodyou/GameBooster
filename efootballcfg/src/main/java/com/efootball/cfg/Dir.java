package com.efootball.cfg;

import java.util.List;

/** Folder yang bisa berupa File biasa atau folder lewat Storage Access Framework. */
interface Dir {
    String name();

    Dir child(String name, boolean create);

    List<Dir> dirs();

    boolean hasFile(String name);

    /** Isi file, atau null bila tidak ada. */
    String read(String name) throws Exception;

    void write(String name, String text) throws Exception;

    boolean delete(String name);
}
