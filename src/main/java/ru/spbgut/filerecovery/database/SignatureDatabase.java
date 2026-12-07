package ru.spbgut.filerecovery.database;

import ru.spbgut.filerecovery.model.FileFormat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Загружает и проверяет встроенную базу байтовых сигнатур. */
public final class SignatureDatabase {
    /** Верхняя граница области, в которой ищутся сигнатуры. */
    public static final int HEADER_LIMIT = 512;

    /**
     * Правило распознавания с фиксированным смещением.
     * @param id уникальный идентификатор
     * @param format формат
     * @param offset смещение от начала файла в байтах
     * @param hex ожидаемые байты в шестнадцатеричном виде
     * @param description объяснение признака
     */
    public record Rule(String id, FileFormat format, int offset,
                       String hex, String description) {
        /** Проверяет границы смещения и наличие правильной HEX-последовательности. */
        public Rule {
            byte[] pattern = HexFormat.of().parseHex(hex);
            if (id.isBlank() || description.isBlank() || pattern.length == 0
                    || offset < 0 || offset > HEADER_LIMIT - pattern.length) {
                throw new IllegalArgumentException("Некорректное правило: " + id);
            }
        }

        /** Определяет, присутствует ли шаблон в начале файла по заданному смещению. */
        public boolean matches(byte[] header) {
            byte[] pattern = HexFormat.of().parseHex(hex);
            int end = offset + pattern.length;
            return end <= header.length
                    && Arrays.equals(header, offset, end, pattern, 0, pattern.length);
        }

        /** Возвращает длину проверяемой последовательности в байтах. */
        public int length() {
            return hex.length() / 2;
        }
    }

    private final List<Rule> rules;

    /** Упорядочивает загруженные правила по убыванию длины сигнатуры. */
    private SignatureDatabase(List<Rule> rules) {
        this.rules = rules.stream()
                .sorted(Comparator.comparingInt(Rule::length).reversed()).toList();
    }

    /** Открывает базу, поставляемую вместе с приложением. */
    public static SignatureDatabase loadDefault() throws IOException {
        InputStream input = SignatureDatabase.class.getResourceAsStream("/signatures.csv");
        if (input == null) {
            throw new IOException("Ресурс signatures.csv не найден");
        }
        return load(input);
    }

    /** Считывает базу UTF-8 из переданного потока и закрывает поток. */
    public static SignatureDatabase load(InputStream input) throws IOException {
        List<Rule> rules = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<String> patterns = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            int number = 0;
            for (String line; (line = reader.readLine()) != null; ) {
                number++;
                if (!line.isBlank() && !line.stripLeading().startsWith("#")) {
                    Rule rule = parse(line, number);
                    ensureUnique(rule, ids, patterns, number);
                    rules.add(rule);
                }
            }
        }
        if (rules.isEmpty()) {
            throw new IOException("База сигнатур пуста");
        }
        return new SignatureDatabase(rules);
    }

    /** Преобразует одну строку CSV в проверенное правило. */
    private static Rule parse(String line, int number) throws IOException {
        String[] parts = Arrays.stream(line.split(";", -1)).map(String::strip).toArray(String[]::new);
        if (parts.length != 7) {
            throw new IOException("Строка " + number + " базы сигнатур: требуется семь полей");
        }
        try {
            FileFormat format = new FileFormat(parts[1], parts[2], parts[3]);
            String hex = parts[5].toUpperCase(java.util.Locale.ROOT);
            return new Rule(parts[0], format, Integer.parseInt(parts[4]), hex, parts[6]);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Строка " + number + " базы сигнатур: " + ex.getMessage(), ex);
        }
    }

    /** Отклоняет повтор идентификатора или последовательности на том же смещении. */
    private static void ensureUnique(Rule rule, Set<String> ids, Set<String> patterns, int number)
            throws IOException {
        if (!ids.add(rule.id()) || !patterns.add(rule.offset() + ":" + rule.hex())) {
            throw new IOException("Дубликат правила в строке " + number);
        }
    }

    /** Возвращает неизменяемый список правил. */
    public List<Rule> rules() {
        return rules;
    }

    /** Ищет первое, то есть наиболее длинное, подходящее правило. */
    public Optional<Rule> match(byte[] header) {
        return rules.stream().filter(rule -> rule.matches(header)).findFirst();
    }
}
