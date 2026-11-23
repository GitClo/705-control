package sk.sochan.control705.lan;

import java.nio.charset.StandardCharsets;

/** The radio's obfuscation of user names and passwords (docs/PROTOCOL.md 1.8). */
final class Credentials {

    static final int MAX_LENGTH = 16;

    /** Substitution for printable ASCII; index = character code + its position. */
    private static final String TABLE =
            "G]LBf #FNWE=gv`Ab9Y-h~|e}I)rsx!nZ^J>q,*T<:cOCu'y[5pHkVo42l0am{/Kd8+.P@?U37%w$&tj(SMi\"\\D16X;zQ_R";
    private static final int TABLE_START = 32;

    private Credentials() {
    }

    static byte[] encode(String text) {
        byte[] ascii = text.getBytes(StandardCharsets.US_ASCII);
        int n = Math.min(ascii.length, MAX_LENGTH);
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            int p = (ascii[i] & 0xff) + i;
            if (p > 126) {
                p = 32 + p % 127;
            }
            int index = p - TABLE_START;
            out[i] = index >= 0 && index < TABLE.length() ? (byte) TABLE.charAt(index) : 0;
        }
        return out;
    }
}
