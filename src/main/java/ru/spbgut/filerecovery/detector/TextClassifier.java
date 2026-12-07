package ru.spbgut.filerecovery.detector;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import ru.spbgut.filerecovery.model.DetectionResult;
import ru.spbgut.filerecovery.model.FileFormat;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

import static ru.spbgut.filerecovery.model.DetectionResult.Method.TEXT;

/** Отличает обычный текст и несколько структурированных текстовых форматов. */
final class TextClassifier {
    private static final int LIMIT = 65_536;
    private static final int MIN_TABLE_LINES = 3;

    /** Анализирует полный текст до 64 КиБ; для большего файла не угадывает суффикс. */
    DetectionResult classify(byte[] header, InputStream remaining) throws IOException {
        byte[] suffix = remaining.readNBytes(LIMIT + 1 - header.length);
        if (header.length + suffix.length > LIMIT) {
            return DetectionResult.unknown("Нет сигнатуры; текстовый анализ ограничен 64 КиБ");
        }
        byte[] sample = Arrays.copyOf(header, header.length + suffix.length);
        System.arraycopy(suffix, 0, sample, header.length, suffix.length);
        try {
            String content = decode(sample).strip();
            return looksLikeText(content) ? identify(content)
                    : DetectionResult.unknown("Не найдена сигнатура, пример не похож на текст");
        } catch (CharacterCodingException ex) {
            return DetectionResult.unknown("Не найдена сигнатура; данные не декодируются как поддерживаемый текст");
        }
    }

    /** Декодирует UTF-8 или UTF-16 с BOM, отклоняя некорректные последовательности. */
    private String decode(byte[] sample) throws CharacterCodingException {
        boolean isUtf16 = sample.length >= 2 && (((sample[0] & 255) == 255 && (sample[1] & 255) == 254)
                || ((sample[0] & 255) == 254 && (sample[1] & 255) == 255));
        Charset charset = isUtf16 ? StandardCharsets.UTF_16 : StandardCharsets.UTF_8;
        String text = charset.newDecoder().decode(ByteBuffer.wrap(sample)).toString();
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    /** Отклоняет пустые данные и управляющие символы, кроме текстовых разделителей. */
    private boolean looksLikeText(String text) {
        return !text.isBlank() && text.codePoints().noneMatch(c ->
                Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t');
    }

    /** Ищет специальные текстовые признаки перед общим вариантом TXT. */
    private DetectionResult identify(String text) {
        String start = text.substring(0, Math.min(256, text.length())).toLowerCase(Locale.ROOT);
        if ((start.startsWith("{") || start.startsWith("[")) && isJson(text)) {
            return found("JSON", "json", "application/json", "Gson подтвердил объект или массив JSON");
        }
        if (start.startsWith("<!doctype html") || start.matches("(?s)<html(?:[>\\s]).*")) {
            return found("HTML", "html", "text/html", "Начальное объявление HTML или тег html");
        }
        if (start.startsWith("<?xml ") && start.contains("?>")) {
            return found("XML", "xml", "application/xml", "Начальная декларация XML");
        }
        if (hasColumnPattern(text, '\t')) {
            return found("Таблица TSV", "tsv", "text/tab-separated-values", "Одинаковое число табуляций в строках");
        }
        if (hasColumnPattern(text, ';') || hasColumnPattern(text, ',')) {
            return found("Таблица CSV", "csv", "text/csv", "Одинаковое число разделителей в строках без кавычек");
        }
        return found("Обычный текст", "txt", "text/plain", "Декодирование удалось, специальных признаков нет");
    }

    /** Проверяет полный JSON в строгом режиме, включая отсутствие лишнего хвоста. */
    private boolean isJson(String text) {
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setStrictness(Strictness.STRICT);
            reader.setNestingLimit(64);
            JsonElement value = JsonParser.parseReader(reader);
            return (value.isJsonObject() || value.isJsonArray()) && reader.peek() == JsonToken.END_DOCUMENT;
        } catch (IOException | JsonParseException | IllegalStateException ex) {
            return false;
        }
    }

    /** Проверяет простые таблицы минимум из трёх непустых строк, не интерпретируя кавычки. */
    private boolean hasColumnPattern(String text, char delimiter) {
        if (text.indexOf('"') >= 0) {
            return false;
        }
        var counts = text.lines().filter(line -> !line.isBlank())
                .mapToLong(line -> line.chars().filter(c -> c == delimiter).count()).toArray();
        return counts.length >= MIN_TABLE_LINES && counts[0] > 0
                && Arrays.stream(counts).allMatch(count -> count == counts[0]);
    }

    /** Формирует текстовый результат с пояснением правила. */
    private DetectionResult found(String name, String extension, String mime, String explanation) {
        return DetectionResult.found(new FileFormat(name, extension, mime), TEXT, explanation);
    }
}
