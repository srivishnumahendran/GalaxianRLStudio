package galaxian.policy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal strict JSON reader, enough for exported policy files (keeps the engine dependency-free). */
final class MiniJson {
    private final String s;
    private int i;

    private MiniJson(String s) {
        this.s = s;
    }

    static Value parse(String text) {
        MiniJson p = new MiniJson(text);
        p.ws();
        Value v = p.value();
        p.ws();
        if (p.i != p.s.length()) {
            throw p.error("trailing characters");
        }
        return v;
    }

    static class Value {
        final Object v;
        Value(Object v) { this.v = v; }
        Obj asObj() {
            if (!(v instanceof Obj)) throw new IllegalArgumentException("expected object");
            return (Obj) v;
        }
        @SuppressWarnings("unchecked")
        List<Value> asArr() {
            if (!(v instanceof List)) throw new IllegalArgumentException("expected array");
            return (List<Value>) v;
        }
        double asNum() {
            if (!(v instanceof Double)) throw new IllegalArgumentException("expected number");
            return (Double) v;
        }
    }

    static final class Obj {
        final Map<String, Value> m = new LinkedHashMap<>();
        Value get(String k) {
            Value v = m.get(k);
            if (v == null) throw new IllegalArgumentException("missing key " + k);
            return v;
        }
        String str(String k) {
            Value v = m.get(k);
            return v == null || v.v == null ? null : String.valueOf(v.v);
        }
        double num(String k) { return get(k).asNum(); }
        List<Value> arr(String k) { return get(k).asArr(); }
        float[] floats(String k) {
            List<Value> a = arr(k);
            float[] out = new float[a.size()];
            for (int j = 0; j < out.length; j++) {
                out[j] = (float) a.get(j).asNum();
            }
            return out;
        }
    }

    private Value value() {
        if (i >= s.length()) throw error("unexpected end");
        char c = s.charAt(i);
        switch (c) {
            case '{': return object();
            case '[': return array();
            case '"': return new Value(string());
            case 't': expect("true"); return new Value(Boolean.TRUE);
            case 'f': expect("false"); return new Value(Boolean.FALSE);
            case 'n': expect("null"); return new Value(null);
            default: return new Value(number());
        }
    }

    private Value object() {
        Obj o = new Obj();
        i++;
        ws();
        if (peek() == '}') { i++; return new Value(o); }
        while (true) {
            ws();
            String k = string();
            ws();
            if (peek() != ':') throw error("expected ':'");
            i++;
            ws();
            o.m.put(k, value());
            ws();
            char c = peek();
            i++;
            if (c == '}') return new Value(o);
            if (c != ',') throw error("expected ',' or '}'");
        }
    }

    private Value array() {
        List<Value> a = new ArrayList<>();
        i++;
        ws();
        if (peek() == ']') { i++; return new Value(a); }
        while (true) {
            ws();
            a.add(value());
            ws();
            char c = peek();
            i++;
            if (c == ']') return new Value(a);
            if (c != ',') throw error("expected ',' or ']'");
        }
    }

    private String string() {
        if (peek() != '"') throw error("expected string");
        i++;
        StringBuilder b = new StringBuilder();
        while (true) {
            if (i >= s.length()) throw error("unterminated string");
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c == '\\') {
                char e = s.charAt(i++);
                switch (e) {
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    case '/': b.append('/'); break;
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                    default: throw error("bad escape");
                }
            } else {
                b.append(c);
            }
        }
    }

    private Double number() {
        int start = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        if (start == i) throw error("unexpected character");
        return Double.parseDouble(s.substring(start, i));
    }

    private void expect(String word) {
        if (!s.startsWith(word, i)) throw error("expected " + word);
        i += word.length();
    }

    private char peek() {
        if (i >= s.length()) throw error("unexpected end");
        return s.charAt(i);
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private IllegalArgumentException error(String msg) {
        return new IllegalArgumentException("JSON " + msg + " at offset " + i);
    }
}
