package sk.sochan.control705.logbook;

/**
 * Just enough JSON for the Wavelog API: flat objects out, a single field
 * read back from the answer. Plain Java (org.json exists only on Android).
 */
final class Json {

    private Json() {
    }

    /** An object from name, value pairs; values are strings or numbers. */
    static String object(Object... namesAndValues) {
        StringBuilder b = new StringBuilder("{");
        for (int i = 0; i + 1 < namesAndValues.length; i += 2) {
            if (i > 0) {
                b.append(',');
            }
            quote(b, String.valueOf(namesAndValues[i]));
            b.append(':');
            Object v = namesAndValues[i + 1];
            if (v instanceof Number) {
                b.append(v);
            } else {
                quote(b, String.valueOf(v));
            }
        }
        return b.append('}').toString();
    }

    /**
     * The value of a top-level string or number field, or null. Good for
     * the short answers Wavelog gives ({"status":"failed","reason":"..."}),
     * not a general parser.
     */
    static String field(String json, String name) {
        String key = "\"" + name + "\"";
        int i = json.indexOf(key);
        if (i < 0) {
            return null;
        }
        i = json.indexOf(':', i + key.length());
        if (i < 0) {
            return null;
        }
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length()) {
            return null;
        }
        if (json.charAt(i) != '"') {
            int end = i;
            while (end < json.length() && ",}] \n\r\t".indexOf(json.charAt(end)) < 0) {
                end++;
            }
            return json.substring(i, end);
        }
        StringBuilder value = new StringBuilder();
        for (i++; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') {
                return value.toString();
            }
            if (c == '\\' && i + 1 < json.length()) {
                c = json.charAt(++i);
                if (c == 'n') {
                    c = '\n';
                } else if (c == 'u' && i + 4 < json.length()) {
                    c = (char) Integer.parseInt(json.substring(i + 1, i + 5), 16);
                    i += 4;
                }
            }
            value.append(c);
        }
        return null;
    }

    private static void quote(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                b.append('\\').append(c);
            } else if (c < 0x20) {
                b.append(String.format("\\u%04x", (int) c));
            } else {
                b.append(c);
            }
        }
        b.append('"');
    }
}
