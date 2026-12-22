/**
 * A model of the control flow of Android's org.json.JSONTokener (platform/libcore, json/src/main/java/org/json),
 * written to measure what the real parser does and the guard must predict: how deep its recursion goes.
 * It builds no values. A recursion deeper than the limit stops with Deep (the real parser would go on).
 */
final class AospTokenizerModel {
    static final class Fail extends Exception {}

    static final class Deep extends RuntimeException {
        Deep() {
            super(null, null, false, false);
        }
    }

    static final class Result {
        boolean success;
        boolean deep;
        int maxDepth;
    }

    private final String in;
    private int pos;
    private int depth, maxDepth, limit;

    private AospTokenizerModel(String s, int limit) {
        if (s.startsWith("\ufeff")) s = s.substring(1);
        this.in = s;
        this.limit = limit;
    }

    static Result run(String s, int limit) {
        AospTokenizerModel m = new AospTokenizerModel(s, limit);
        Result r = new Result();
        try {
            m.nextValue();
            r.success = true;
        } catch (Fail e) {
            // the real parser throws JSONException
        } catch (Deep e) {
            r.deep = true;
        }
        r.maxDepth = m.maxDepth;
        return r;
    }

    private void enter() {
        if (++depth > maxDepth) maxDepth = depth;
        if (depth > limit) throw new Deep();
    }

    private Object nextValue() throws Fail {
        int c = nextClean();
        switch (c) {
            case -1:
                throw new Fail();
            case '{':
                return readObject();
            case '[':
                return readArray();
            case '\'':
            case '"':
                return nextString((char) c);
            default:
                pos--;
                return readLiteral();
        }
    }

    private int nextClean() throws Fail {
        final int n = in.length();
        while (pos < n) {
            int c = in.charAt(pos++);
            switch (c) {
                case '\t':
                case ' ':
                case '\n':
                case '\r':
                    continue;
                case '/':
                    if (pos == n) return c;
                    char peek = in.charAt(pos);
                    switch (peek) {
                        case '*':
                            pos++;
                            int end = in.indexOf("*/", pos);
                            if (end == -1) throw new Fail();
                            pos = end + 2;
                            continue;
                        case '/':
                            pos++;
                            skipToEndOfLine();
                            continue;
                        default:
                            return c;
                    }
                case '#':
                    skipToEndOfLine();
                    continue;
                default:
                    return c;
            }
        }
        return -1;
    }

    private void skipToEndOfLine() {
        for (; pos < in.length(); pos++) {
            char c = in.charAt(pos);
            if (c == '\r' || c == '\n') {
                pos++;
                break;
            }
        }
    }

    private String nextString(char quote) throws Fail {
        final int n = in.length();
        while (pos < n) {
            int c = in.charAt(pos++);
            if (c == quote) return "";
            if (c == '\\') {
                if (pos == n) throw new Fail();
                readEscape();
            }
        }
        throw new Fail();
    }

    private void readEscape() throws Fail {
        char escaped = in.charAt(pos++);
        if (escaped == 'u') {
            if (pos + 4 > in.length()) throw new Fail();
            String hex = in.substring(pos, pos + 4);
            pos += 4;
            try {
                Integer.parseInt(hex, 16);
            } catch (NumberFormatException e) {
                throw new Fail();
            }
        }
    }

    private Object readLiteral() throws Fail {
        final String excluded = "{}[]/\\:,=;# \t\f";
        int start = pos;
        for (; pos < in.length(); pos++) {
            char c = in.charAt(pos);
            if (c == '\r' || c == '\n' || excluded.indexOf(c) != -1) break;
        }
        String literal = in.substring(start, pos);
        if (literal.length() == 0) throw new Fail();
        if ("null".equalsIgnoreCase(literal) || "true".equalsIgnoreCase(literal) || "false".equalsIgnoreCase(literal)) {
            return Boolean.TRUE;
        }
        if (literal.indexOf('.') == -1) {
            int base = 10;
            String number = literal;
            if (number.startsWith("0x") || number.startsWith("0X")) {
                number = number.substring(2);
                base = 16;
            } else if (number.startsWith("0") && number.length() > 1) {
                number = number.substring(1);
                base = 8;
            }
            try {
                return Long.valueOf(Long.parseLong(number, base));
            } catch (NumberFormatException e) {
                // falls through
            }
        }
        try {
            return Double.valueOf(literal);
        } catch (NumberFormatException ignored) {
        }
        return literal; // an unquoted string
    }

    private Object readObject() throws Fail {
        enter();
        try {
            int first = nextClean();
            if (first == '}') return new Object();
            if (first != -1) pos--;
            while (true) {
                Object name = nextValue();
                if (!(name instanceof String)) throw new Fail();
                int separator = nextClean();
                if (separator != ':' && separator != '=') throw new Fail();
                if (pos < in.length() && in.charAt(pos) == '>') pos++;
                nextValue();
                switch (nextClean()) {
                    case '}':
                        return new Object();
                    case ';':
                    case ',':
                        continue;
                    default:
                        throw new Fail();
                }
            }
        } finally {
            depth--;
        }
    }

    private Object readArray() throws Fail {
        enter();
        try {
            while (true) {
                switch (nextClean()) {
                    case -1:
                        throw new Fail();
                    case ']':
                        return new Object();
                    case ',':
                    case ';':
                        continue;
                    default:
                        pos--;
                }
                nextValue();
                switch (nextClean()) {
                    case ']':
                        return new Object();
                    case ',':
                    case ';':
                        continue;
                    default:
                        throw new Fail();
                }
            }
        } finally {
            depth--;
        }
    }
}
