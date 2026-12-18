package com.truedetector.sharelab;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class NoteInput {
    static final int CAP = 2 * 1024 * 1024;

    static boolean accepts(String mime) {
        return mime == null || mime.startsWith("audio/") ||
            mime.equals("application/ogg") || mime.equals("application/octet-stream");
    }

    static byte[] read(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("No se pudo abrir la nota.");
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) != -1;) {
                if (n == 0) {
                    int one = in.read();
                    if (one < 0) break;
                    if (out.size() == CAP) throw new IOException("La nota supera 2 MB.");
                    out.write(one);
                    continue;
                }
                if (n > CAP - out.size()) throw new IOException("La nota supera 2 MB.");
                out.write(buf, 0, n);
            }
            byte[] b = out.toByteArray();
            if (b.length < 47 || b[0] != 'O' || b[1] != 'g' || b[2] != 'g' || b[3] != 'S')
                throw new IOException("El archivo compartido no es Ogg/Opus.");
            return b;
        }
    }
}
