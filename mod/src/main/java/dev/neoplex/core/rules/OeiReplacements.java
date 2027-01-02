package dev.neoplex.core.rules;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java parser for OneEnoughItem replacement rules ({@code data/<ns>/oei/replacements/*.json}).
 * Uses no Minecraft or Gson classes so it can be unit tested directly on the JUnit classpath.
 */
public final class OeiReplacements {

    /** Returns every replaced source item id in {@code json} (excluding tags and the replacement target itself). */
    public static Set<String> parse(String json) {
        Set<String> out = new HashSet<>();
        if (json == null || json.isBlank()) return out;
        collect(new Parser(json).parseValue(), out);
        return out;
    }

    /** Parses OEI replacement rules from {@code reader} and appends replaced source item ids into {@code out}. */
    public static void collect(Reader reader, Set<String> out) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = reader.read(buf)) >= 0) sb.append(buf, 0, n);
        String json = sb.toString();
        if (!json.isBlank()) collect(new Parser(json).parseValue(), out);
    }

    private static void collect(Object root, Set<String> out) {
        if (root instanceof List<?> list) {
            for (Object el : list) collect(el, out);
            return;
        }
        if (!(root instanceof Map<?, ?> obj)) return;
        String target = obj.get("resultItems") instanceof String s ? s.trim() : "";
        Object match = obj.get("matchItems");
        if (match instanceof List<?> list) {
            for (Object e : list) addIfSource(e, target, out);
        } else {
            addIfSource(match, target, out);
        }
    }

    private static void addIfSource(Object e, String target, Set<String> out) {
        if (!(e instanceof String raw)) return;
        String id = raw.trim();
        if (!id.isEmpty() && !id.startsWith("#") && id.contains(":") && !id.equals(target)) out.add(id);
    }

    /** Minimal RFC 8259 JSON parser (objects, arrays, strings, literals, numbers). */
    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) { this.s = s; }

        Object parseValue() {
            skipWs();
            if (pos >= s.length()) throw new IllegalArgumentException("Unexpected end of JSON");
            return switch (s.charAt(pos)) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> consume("true", Boolean.TRUE);
                case 'f' -> consume("false", Boolean.FALSE);
                case 'n' -> consume("null", null);
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseObject() {
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek('}')) { pos++; return map; }
            while (true) {
                skipWs();
                if (!peek('"')) throw new IllegalArgumentException("Expected string key at " + pos);
                String key = parseString();
                skipWs();
                expect(':');
                Object val = parseValue();
                map.put(key, val);
                skipWs();
                if (peek(',')) { pos++; continue; }
                expect('}');
                return map;
            }
        }

        private List<Object> parseArray() {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) { pos++; return list; }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (peek(',')) { pos++; continue; }
                expect(']');
                return list;
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) throw new IllegalArgumentException("Unterminated escape");
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > s.length()) throw new IllegalArgumentException("Invalid unicode escape");
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Invalid escape \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private Object consume(String literal, Object value) {
            if (!s.startsWith(literal, pos)) throw new IllegalArgumentException("Expected " + literal + " at " + pos);
            pos += literal.length();
            return value;
        }

        private Double parseNumber() {
            int start = pos;
            if (pos < s.length() && s.charAt(pos) == '-') pos++;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') pos++;
                else break;
            }
            if (pos == start) throw new IllegalArgumentException("Unexpected character at " + pos);
            return Double.valueOf(s.substring(start, pos));
        }

        private void skipWs() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') pos++;
                else break;
            }
        }

        private boolean peek(char c) { return pos < s.length() && s.charAt(pos) == c; }

        private void expect(char c) {
            if (!peek(c)) throw new IllegalArgumentException("Expected '" + c + "' at " + pos);
            pos++;
        }
    }

    private OeiReplacements() {}
}
