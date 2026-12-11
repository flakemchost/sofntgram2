package com.sofnt.messenger.bubbles;

import java.util.Map;

/** Маленький вычислитель CSS-выражений: числа с единицами, + - * /, скобки, round, clamp, min, max, abs. */
public final class CssCalc {
    public static final class Val {
        public final double v; public final String u;
        Val(double v, String u) { this.v = v; this.u = u; }
        public String format() {
            double x = Math.abs(v) < 1e-9 ? 0 : v;
            String s = (x == Math.rint(x)) ? String.valueOf((long) x) : String.format(java.util.Locale.ROOT, "%.6f", x).replaceAll("0+$", "").replaceAll("\\.$", "");
            return s + u;
        }
    }

    private final String s; private int p; private final Map<String, Double> vars;

    private CssCalc(String s, Map<String, Double> vars) { this.s = s; this.vars = vars; }

    public static Val eval(String expr, Map<String, Double> vars) {
        CssCalc c = new CssCalc(expr, vars);
        Val v = c.expr();
        c.ws();
        if (c.p != c.s.length()) throw new IllegalArgumentException("calc: лишний хвост в «" + expr + "»");
        return v;
    }

    private void ws() { while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++; }
    private static String unit(Val a, Val b) { return !a.u.isEmpty() ? a.u : b.u; }

    private Val expr() {
        Val a = term();
        while (true) {
            ws();
            if (p < s.length() && (s.charAt(p) == '+' || s.charAt(p) == '-')) {
                char o = s.charAt(p++);
                Val b = term();
                a = new Val(o == '+' ? a.v + b.v : a.v - b.v, unit(a, b));
            } else return a;
        }
    }

    private Val term() {
        Val a = factor();
        while (true) {
            ws();
            if (p < s.length() && (s.charAt(p) == '*' || s.charAt(p) == '/')) {
                char o = s.charAt(p++);
                Val b = factor();
                a = new Val(o == '*' ? a.v * b.v : a.v / b.v, unit(a, b));
            } else return a;
        }
    }

    private Val factor() {
        ws();
        char c = s.charAt(p);
        if (c == '-') { p++; Val a = factor(); return new Val(-a.v, a.u); }
        if (c == '+') { p++; return factor(); }
        if (c == '(') { p++; Val a = expr(); ws(); p++; return a; }
        if (Character.isDigit(c) || c == '.') {
            int st = p;
            while (p < s.length() && (Character.isDigit(s.charAt(p)) || s.charAt(p) == '.')) p++;
            double v = Double.parseDouble(s.substring(st, p));
            int us = p;
            while (p < s.length() && (Character.isLetter(s.charAt(p)) || s.charAt(p) == '%')) p++;
            return new Val(v, s.substring(us, p));
        }
        int st = p;
        while (p < s.length() && (Character.isLetterOrDigit(s.charAt(p)) || s.charAt(p) == '-' || s.charAt(p) == '_')) p++;
        String id = s.substring(st, p);
        ws();
        if (p < s.length() && s.charAt(p) == '(') {
            p++;
            java.util.ArrayList<Val> args = new java.util.ArrayList<>();
            ws();
            if (s.charAt(p) != ')') {
                while (true) {
                    args.add(expr()); ws();
                    if (s.charAt(p) == ',') { p++; continue; }
                    break;
                }
            }
            p++; // )
            return call(id, args);
        }
        Double v = vars.get(id);
        if (v == null) throw new IllegalArgumentException("calc: неизвестная переменная «" + id + "»");
        return new Val(v, "");
    }

    private static Val call(String f, java.util.List<Val> a) {
        switch (f) {
            case "calc": return a.get(0);
            case "abs": return new Val(Math.abs(a.get(0).v), a.get(0).u);
            case "min": { Val m = a.get(0); for (Val x : a) if (x.v < m.v) m = x; return m; }
            case "max": { Val m = a.get(0); for (Val x : a) if (x.v > m.v) m = x; return m; }
            case "clamp": return new Val(Math.max(a.get(0).v, Math.min(a.get(2).v, a.get(1).v)), unit(a.get(1), a.get(0)));
            case "round": { // round(value, step), стратегия nearest, половинка вверх
                double step = a.get(1).v;
                return new Val(Math.floor(a.get(0).v / step + .5) * step, a.get(0).u);
            }
        }
        throw new IllegalArgumentException("calc: неизвестная функция " + f);
    }
}
