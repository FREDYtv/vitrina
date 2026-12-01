package app.vitrina;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/** xxHash64 (seed 0) — тем же хешем RuStore подписывает файлы для скачивания. */
public final class Hash {
    private static final long P1 = 0x9E3779B185EBCA87L, P2 = 0xC2B2AE3D27D4EB4FL, P3 = 0x165667B19E3779F9L,
            P4 = 0x85EBCA77C2B2AE63L, P5 = 0x27D4EB2F165667C5L;

    private static long round(long acc, long in) { return Long.rotateLeft(acc + in * P2, 31) * P1; }
    private static long merge(long acc, long v) { return (acc ^ round(0, v)) * P1 + P4; }

    private static long le64(byte[] b, int o) {
        return (b[o] & 0xFFL) | (b[o + 1] & 0xFFL) << 8 | (b[o + 2] & 0xFFL) << 16 | (b[o + 3] & 0xFFL) << 24
                | (b[o + 4] & 0xFFL) << 32 | (b[o + 5] & 0xFFL) << 40 | (b[o + 6] & 0xFFL) << 48 | (b[o + 7] & 0xFFL) << 56;
    }

    private static long le32(byte[] b, int o) {
        return (b[o] & 0xFFL) | (b[o + 1] & 0xFFL) << 8 | (b[o + 2] & 0xFFL) << 16 | (b[o + 3] & 0xFFL) << 24;
    }

    static long xxh64(InputStream in) throws IOException {
        long v1 = P1 + P2, v2 = P2, v3 = 0, v4 = -P1, total = 0;
        byte[] buf = new byte[32768];
        byte[] tail = new byte[32];
        int tailLen = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            int pos = 0;
            if (tailLen > 0) {
                int take = Math.min(32 - tailLen, n);
                System.arraycopy(buf, 0, tail, tailLen, take);
                tailLen += take;
                pos = take;
                if (tailLen == 32) {
                    v1 = round(v1, le64(tail, 0)); v2 = round(v2, le64(tail, 8));
                    v3 = round(v3, le64(tail, 16)); v4 = round(v4, le64(tail, 24));
                    tailLen = 0;
                }
            }
            while (n - pos >= 32) {
                v1 = round(v1, le64(buf, pos)); v2 = round(v2, le64(buf, pos + 8));
                v3 = round(v3, le64(buf, pos + 16)); v4 = round(v4, le64(buf, pos + 24));
                pos += 32;
            }
            if (pos < n) { System.arraycopy(buf, pos, tail, tailLen, n - pos); tailLen += n - pos; }
        }
        long h;
        if (total >= 32) {
            h = Long.rotateLeft(v1, 1) + Long.rotateLeft(v2, 7) + Long.rotateLeft(v3, 12) + Long.rotateLeft(v4, 18);
            h = merge(h, v1); h = merge(h, v2); h = merge(h, v3); h = merge(h, v4);
        } else {
            h = P5;
        }
        h += total;
        int p = 0;
        while (tailLen - p >= 8) { h ^= round(0, le64(tail, p)); h = Long.rotateLeft(h, 27) * P1 + P4; p += 8; }
        if (tailLen - p >= 4) { h ^= le32(tail, p) * P1; h = Long.rotateLeft(h, 23) * P2 + P3; p += 4; }
        while (p < tailLen) { h ^= (tail[p] & 0xFFL) * P5; h = Long.rotateLeft(h, 11) * P1; p++; }
        h ^= h >>> 33; h *= P2; h ^= h >>> 29; h *= P3; h ^= h >>> 32;
        return h;
    }

    /** Сверка файла с хешем из ответа API (hex или base64, 8 байт). Нераспознанный формат не блокирует установку. */
    static boolean verify(File f, String expected) throws IOException {
        if (expected == null) return true;
        expected = expected.trim();
        if (expected.isEmpty()) return true;
        byte[] want = decode(expected);
        if (want == null || want.length != 8) return true;
        long h;
        try (InputStream in = new FileInputStream(f)) { h = xxh64(in); }
        for (int i = 0; i < 8; i++) if (want[i] != (byte) (h >>> (56 - 8 * i))) return false;
        return true;
    }

    private static byte[] decode(String s) {
        try {
            if (s.matches("^[0-9A-Fa-f]+$")) {
                byte[] out = new byte[s.length() / 2];
                for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
                return out;
            }
            return android.util.Base64.decode(s, android.util.Base64.DEFAULT);
        } catch (Exception e) { return null; }
    }
}
