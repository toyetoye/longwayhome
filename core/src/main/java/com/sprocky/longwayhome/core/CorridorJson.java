package com.sprocky.longwayhome.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Minimal pure-JDK RFC-8259 JSON parser and typed field readers for corridor data.
 * Rejects partial numbers (such as truncated scientific notation or trailing suffixes),
 * invalid Unicode escapes, and wrong-type fields.
 */
final class CorridorJson {
    private static final int MAX_DEPTH = 64;
    private static final String[] CANONICAL_SECTIONS = {
            "schema",
            "city",
            "chapter",
            "source",
            "origin",
            "length",
            "closed",
            "centreline",
            "spans",
            "streets",
            "lanes",
            "crossings",
            "stops",
            "buildings",
            "clamps",
            "metrics",
            "next"
    };

    static final class JsonNumber {
        final double value;
        final String raw;
        final boolean integerToken;

        JsonNumber(double value, String raw, boolean integerToken) {
            this.value = value;
            this.raw = raw;
            this.integerToken = integerToken;
        }
    }

    static final class ParseException extends IllegalArgumentException {
        ParseException(String message, int offset) {
            super(message + " at offset " + offset);
        }
    }

    private final String src;
    private final int len;
    private int pos;

    private CorridorJson(String src) {
        this.src = src;
        this.len = src.length();
    }

    static Map<String, Object> parseObject(String json) {
        if (json == null) {
            throw new ParseException("JSON input is null", 0);
        }
        CorridorJson parser = new CorridorJson(json);
        parser.skipWhitespace();
        if (parser.pos >= parser.len) {
            throw new ParseException("JSON input is empty", parser.pos);
        }
        Object root = parser.readValue(0);
        parser.skipWhitespace();
        if (parser.pos != parser.len) {
            throw new ParseException("Unexpected trailing content", parser.pos);
        }
        if (!(root instanceof Map<?, ?>)) {
            throw new ParseException("Expected top-level JSON object", 0);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) root;
        return result;
    }

    static String optionalString(Map<String, Object> obj, String key, String fallback) {
        if (!obj.containsKey(key)) {
            return fallback;
        }
        Object val = obj.get(key);
        if (!(val instanceof String)) {
            throw new ParseException("Expected string for field '" + key + "'", 0);
        }
        return (String) val;
    }

    static boolean optionalBoolean(Map<String, Object> obj, String key, boolean fallback) {
        if (!obj.containsKey(key)) {
            return fallback;
        }
        Object val = obj.get(key);
        if (!(val instanceof Boolean)) {
            throw new ParseException("Expected boolean for field '" + key + "'", 0);
        }
        return ((Boolean) val).booleanValue();
    }

    static double optionalDouble(Map<String, Object> obj, String key, double fallback) {
        if (!obj.containsKey(key)) {
            return fallback;
        }
        return extractFiniteDouble(obj.get(key), "field '" + key + "'");
    }

    static Double optionalFiniteDoubleObject(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            return null;
        }
        return Double.valueOf(optionalDouble(obj, key, 0.0));
    }

    static double requiredDouble(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required number field '" + key + "'", 0);
        }
        return optionalDouble(obj, key, 0.0);
    }

    static String requiredString(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required string field '" + key + "'", 0);
        }
        Object val = obj.get(key);
        if (!(val instanceof String)) {
            throw new ParseException("Expected string for field '" + key + "'", 0);
        }
        return (String) val;
    }

    static String requiredNonEmptyString(Map<String, Object> obj, String key) {
        String s = requiredString(obj, key);
        if (s.trim().isEmpty()) {
            throw new ParseException("Empty required string field '" + key + "'", 0);
        }
        return s;
    }

    static boolean requiredBoolean(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required boolean field '" + key + "'", 0);
        }
        Object val = obj.get(key);
        if (!(val instanceof Boolean)) {
            throw new ParseException("Expected boolean for field '" + key + "'", 0);
        }
        return ((Boolean) val).booleanValue();
    }

    static int requiredInt(Map<String, Object> obj, String key) {
        long val = requiredLong(obj, key);
        if (val < Integer.MIN_VALUE || val > Integer.MAX_VALUE) {
            throw new ParseException("Integer out of range for field '" + key + "': " + val, 0);
        }
        return (int) val;
    }

    static long requiredLong(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required integer field '" + key + "'", 0);
        }
        Object raw = obj.get(key);
        if (raw instanceof JsonNumber) {
            JsonNumber num = (JsonNumber) raw;
            if (!num.integerToken) {
                throw new ParseException("Expected integer token for field '" + key + "'", 0);
            }
            try {
                return Long.parseLong(num.raw);
            } catch (NumberFormatException e) {
                throw new ParseException("Integer out of range for field '" + key + "': " + num.raw, 0);
            }
        }
        if (raw instanceof Double) {
            double d = ((Double) raw).doubleValue();
            if (!Double.isFinite(d) || d != Math.rint(d) || d < Long.MIN_VALUE || d > Long.MAX_VALUE) {
                throw new ParseException("Expected integer for field '" + key + "'", 0);
            }
            return (long) d;
        }
        throw new ParseException("Expected integer for field '" + key + "'", 0);
    }

    static int optionalInt(Map<String, Object> obj, String key, int fallback) {
        if (!obj.containsKey(key)) {
            return fallback;
        }
        return requiredInt(obj, key);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> requiredObject(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required object field '" + key + "'", 0);
        }
        Object val = obj.get(key);
        if (!(val instanceof Map<?, ?>)) {
            throw new ParseException("Expected object for field '" + key + "'", 0);
        }
        return (Map<String, Object>) val;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> optionalObject(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key) || obj.get(key) == null) {
            return null;
        }
        Object val = obj.get(key);
        if (!(val instanceof Map<?, ?>)) {
            throw new ParseException("Expected object for field '" + key + "'", 0);
        }
        return (Map<String, Object>) val;
    }

    @SuppressWarnings("unchecked")
    static List<Object> requiredArray(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required array field '" + key + "'", 0);
        }
        Object val = obj.get(key);
        if (!(val instanceof List<?>)) {
            throw new ParseException("Expected array for field '" + key + "'", 0);
        }
        return (List<Object>) val;
    }

    static double[] requiredDoubleTuple(Object raw, int expectedSize, String context) {
        if (!(raw instanceof List<?>)) {
            throw new ParseException("Expected array tuple for " + context, 0);
        }
        List<?> list = (List<?>) raw;
        if (list.size() != expectedSize) {
            throw new ParseException(
                    "Expected " + expectedSize + " numbers for " + context + " (got " + list.size() + ")",
                    0
            );
        }
        double[] out = new double[expectedSize];
        for (int i = 0; i < expectedSize; i++) {
            out[i] = extractFiniteDouble(list.get(i), context + "[" + i + "]");
        }
        return out;
    }

    static double extractFiniteDouble(Object val, String context) {
        double d;
        if (val instanceof JsonNumber) {
            d = ((JsonNumber) val).value;
        } else if (val instanceof Double) {
            d = ((Double) val).doubleValue();
        } else {
            throw new ParseException("Expected number for " + context, 0);
        }
        if (!Double.isFinite(d)) {
            throw new ParseException("Non-finite number for " + context, 0);
        }
        return d;
    }

    static String canonicalSha256(Map<String, Object> root) {
        List<List<Object>> orderedPairs = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        seen.add("digest");
        for (String section : CANONICAL_SECTIONS) {
            if (root.containsKey(section)) {
                List<Object> pair = new ArrayList<>(2);
                pair.add(section);
                pair.add(root.get(section));
                orderedPairs.add(pair);
                seen.add(section);
            }
        }
        String[] extraKeys = new String[root.size()];
        int extraCount = 0;
        for (String key : root.keySet()) {
            if (!seen.contains(key)) {
                extraKeys[extraCount++] = key;
            }
        }
        if (extraCount > 0) {
            Arrays.sort(extraKeys, 0, extraCount);
            for (int i = 0; i < extraCount; i++) {
                String k = extraKeys[i];
                List<Object> pair = new ArrayList<>(2);
                pair.add(k);
                pair.add(root.get(k));
                orderedPairs.add(pair);
            }
        }
        StringBuilder sb = new StringBuilder(1024);
        writeCanonicalJson(orderedPairs, sb);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >>> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static void writeCanonicalJson(Object value, StringBuilder sb) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof Boolean) {
            sb.append(((Boolean) value).booleanValue() ? "true" : "false");
        } else if (value instanceof JsonNumber) {
            sb.append(((JsonNumber) value).raw);
        } else if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (!Double.isFinite(d)) {
                throw new ParseException("Non-finite number in canonical JSON", 0);
            }
            sb.append(value.toString());
        } else if (value instanceof String) {
            writeCanonicalString((String) value, sb);
        } else if (value instanceof List<?>) {
            List<?> list = (List<?>) value;
            sb.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                writeCanonicalJson(list.get(i), sb);
            }
            sb.append(']');
        } else if (value instanceof Map<?, ?>) {
            Map<?, ?> rawMap = (Map<?, ?>) value;
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                sorted.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> entry : sorted.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                writeCanonicalString(entry.getKey(), sb);
                sb.append(':');
                writeCanonicalJson(entry.getValue(), sb);
            }
            sb.append('}');
        } else {
            throw new ParseException("Unsupported canonical JSON value: " + value.getClass().getName(), 0);
        }
    }

    private static void writeCanonicalString(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append("\\u00");
                        sb.append(Character.forDigit((c >>> 4) & 0xF, 16));
                        sb.append(Character.forDigit(c & 0xF, 16));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
    }

    static List<Map<String, Object>> requiredObjectArray(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            throw new ParseException("Missing required array field '" + key + "'", 0);
        }
        return asObjectList(obj.get(key), key);
    }

    static List<Map<String, Object>> optionalObjectArray(Map<String, Object> obj, String key) {
        if (!obj.containsKey(key)) {
            return null;
        }
        return asObjectList(obj.get(key), key);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asObjectList(Object raw, String key) {
        if (!(raw instanceof List<?>)) {
            throw new ParseException("Expected array for field '" + key + "'", 0);
        }
        List<?> list = (List<?>) raw;
        List<Map<String, Object>> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (!(item instanceof Map<?, ?>)) {
                throw new ParseException("Expected object at index " + i + " of '" + key + "'", 0);
            }
            out.add((Map<String, Object>) item);
        }
        return out;
    }

    private Object readValue(int depth) {
        if (depth > MAX_DEPTH) {
            throw new ParseException("JSON nesting exceeds maximum depth", this.pos);
        }
        skipWhitespace();
        if (this.pos >= this.len) {
            throw new ParseException("Unexpected end of JSON", this.pos);
        }
        char c = this.src.charAt(this.pos);
        switch (c) {
            case '{':
                return readObject(depth + 1);
            case '[':
                return readArray(depth + 1);
            case '"':
                return readString();
            case 't':
                expectLiteral("true");
                return Boolean.TRUE;
            case 'f':
                expectLiteral("false");
                return Boolean.FALSE;
            case 'n':
                expectLiteral("null");
                return null;
            default:
                if (c == '-' || (c >= '0' && c <= '9')) {
                    return readNumber();
                }
                throw new ParseException("Unexpected character '" + c + "'", this.pos);
        }
    }

    private Map<String, Object> readObject(int depth) {
        expectChar('{');
        Map<String, Object> map = new LinkedHashMap<>();
        skipWhitespace();
        if (peek('}')) {
            this.pos++;
            return map;
        }
        while (true) {
            skipWhitespace();
            if (!peek('"')) {
                throw new ParseException("Expected object key string", this.pos);
            }
            String key = readString();
            skipWhitespace();
            expectChar(':');
            Object value = readValue(depth);
            map.put(key, value);
            skipWhitespace();
            if (peek(',')) {
                this.pos++;
            } else if (peek('}')) {
                this.pos++;
                return map;
            } else {
                throw new ParseException("Expected ',' or '}' in object", this.pos);
            }
        }
    }

    private List<Object> readArray(int depth) {
        expectChar('[');
        List<Object> list = new ArrayList<>();
        skipWhitespace();
        if (peek(']')) {
            this.pos++;
            return list;
        }
        while (true) {
            list.add(readValue(depth));
            skipWhitespace();
            if (peek(',')) {
                this.pos++;
            } else if (peek(']')) {
                this.pos++;
                return list;
            } else {
                throw new ParseException("Expected ',' or ']' in array", this.pos);
            }
        }
    }

    private String readString() {
        expectChar('"');
        StringBuilder sb = new StringBuilder();
        while (this.pos < this.len) {
            char c = this.src.charAt(this.pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c < 0x20) {
                throw new ParseException("Unescaped control character in string", this.pos - 1);
            }
            if (c == '\\') {
                if (this.pos >= this.len) {
                    throw new ParseException("Unterminated escape sequence", this.pos);
                }
                char esc = this.src.charAt(this.pos++);
                switch (esc) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (this.pos + 4 > this.len) {
                            throw new ParseException("Truncated \\u escape", this.pos);
                        }
                        int cp = 0;
                        for (int i = 0; i < 4; i++) {
                            int digit = Character.digit(this.src.charAt(this.pos + i), 16);
                            if (digit < 0) {
                                throw new ParseException("Invalid hex digit in \\u escape", this.pos + i);
                            }
                            cp = (cp << 4) | digit;
                        }
                        this.pos += 4;
                        sb.append((char) cp);
                        break;
                    default:
                        throw new ParseException("Invalid escape sequence '\\" + esc + "'", this.pos - 1);
                }
            } else {
                sb.append(c);
            }
        }
        throw new ParseException("Unterminated string", this.pos);
    }

    private JsonNumber readNumber() {
        int start = this.pos;
        boolean hasFractionOrExp = false;
        if (this.src.charAt(this.pos) == '-') {
            this.pos++;
            if (this.pos >= this.len) {
                throw new ParseException("Dangling '-' in number", start);
            }
        }
        if (this.src.charAt(this.pos) == '0') {
            this.pos++;
            if (this.pos < this.len && isDigit(this.src.charAt(this.pos))) {
                throw new ParseException("Leading zero not allowed in JSON number", start);
            }
        } else if (isDigit(this.src.charAt(this.pos))) {
            while (this.pos < this.len && isDigit(this.src.charAt(this.pos))) {
                this.pos++;
            }
        } else {
            throw new ParseException("Expected digit in number", this.pos);
        }

        if (this.pos < this.len && this.src.charAt(this.pos) == '.') {
            hasFractionOrExp = true;
            this.pos++;
            if (this.pos >= this.len || !isDigit(this.src.charAt(this.pos))) {
                throw new ParseException("Expected fraction digit after '.'", this.pos);
            }
            while (this.pos < this.len && isDigit(this.src.charAt(this.pos))) {
                this.pos++;
            }
        }

        if (this.pos < this.len && (this.src.charAt(this.pos) == 'e' || this.src.charAt(this.pos) == 'E')) {
            hasFractionOrExp = true;
            this.pos++;
            if (this.pos < this.len && (this.src.charAt(this.pos) == '+' || this.src.charAt(this.pos) == '-')) {
                this.pos++;
            }
            if (this.pos >= this.len || !isDigit(this.src.charAt(this.pos))) {
                throw new ParseException("Expected exponent digit", this.pos);
            }
            while (this.pos < this.len && isDigit(this.src.charAt(this.pos))) {
                this.pos++;
            }
        }

        if (this.pos < this.len) {
            char next = this.src.charAt(this.pos);
            if (!isWhitespace(next) && next != ',' && next != ']' && next != '}') {
                throw new ParseException("Invalid trailing character in number token", this.pos);
            }
        }

        String token = this.src.substring(start, this.pos);
        try {
            double val = Double.parseDouble(token);
            if (!Double.isFinite(val)) {
                throw new ParseException("Non-finite number token: " + token, start);
            }
            return new JsonNumber(val, token, !hasFractionOrExp);
        } catch (NumberFormatException e) {
            throw new ParseException("Malformed number token: " + token, start);
        }
    }

    private void expectLiteral(String literal) {
        if (!this.src.regionMatches(this.pos, literal, 0, literal.length())) {
            throw new ParseException("Expected '" + literal + "'", this.pos);
        }
        this.pos += literal.length();
        if (this.pos < this.len) {
            char next = this.src.charAt(this.pos);
            if (!isWhitespace(next) && next != ',' && next != ']' && next != '}') {
                throw new ParseException("Invalid trailing character after '" + literal + "'", this.pos);
            }
        }
    }

    private void expectChar(char expected) {
        if (this.pos >= this.len || this.src.charAt(this.pos) != expected) {
            throw new ParseException("Expected '" + expected + "'", this.pos);
        }
        this.pos++;
    }

    private boolean peek(char c) {
        return this.pos < this.len && this.src.charAt(this.pos) == c;
    }

    private void skipWhitespace() {
        while (this.pos < this.len && isWhitespace(this.src.charAt(this.pos))) {
            this.pos++;
        }
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
    }
}
