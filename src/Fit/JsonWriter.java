package Fit;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/**
 * Writes JSON text from plain Java values: {@code Map} (object), {@code Collection} (array),
 * {@code String}, {@code Number}, {@code Boolean} and {@code null}. Decimals are rounded to three
 * places; NaN and infinity become {@code null}. No library needed. {@link JsonReader} reads it back.
 */
public final class JsonWriter {
    private JsonWriter() {
    }

    /** The value as JSON text. */
    public static String write(Object value) {
        StringBuilder json = new StringBuilder();
        writeValue(json, value);
        return json.toString();
    }

    private static void writeValue(StringBuilder json, Object value) {
        switch (value) {
            case null -> json.append("null");
            case String text -> writeString(json, text);
            case Boolean bool -> json.append(bool);
            case Double number -> writeDecimal(json, number);
            case Float number -> writeDecimal(json, number.doubleValue());
            case Number number -> json.append(number.longValue());
            case Map<?, ?> map -> writeObject(json, map);
            case Collection<?> list -> writeArray(json, list);
            default -> writeString(json, value.toString());
        }
    }

    private static void writeObject(StringBuilder json, Map<?, ?> map) {
        json.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            json.append(first ? "" : ",");
            writeString(json, String.valueOf(entry.getKey()));
            json.append(':');
            writeValue(json, entry.getValue());
            first = false;
        }
        json.append('}');
    }

    private static void writeArray(StringBuilder json, Collection<?> list) {
        json.append('[');
        boolean first = true;
        for (Object item : list) {
            json.append(first ? "" : ",");
            writeValue(json, item);
            first = false;
        }
        json.append(']');
    }

    private static void writeDecimal(StringBuilder json, double number) {
        if (!Double.isFinite(number)) {
            json.append("null");
            return;
        }
        json.append(BigDecimal.valueOf(Math.round(number * 1000) / 1000.0).stripTrailingZeros().toPlainString());
    }

    private static void writeString(StringBuilder json, String text) {
        json.append('"');
        for (char character : text.toCharArray()) {
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        json.append('"');
    }
}
