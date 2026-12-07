package ru.spbgut.filerecovery.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Результат определения формата без числовой оценки «уверенности».
 * @param format найденный формат или пустое значение
 * @param method метод, давший результат
 * @param evidence объяснение для пользователя
 */
public record DetectionResult(Optional<FileFormat> format, Method method, String evidence) {
    /** Признак, на котором основан вывод. */
    public enum Method { SIGNATURE, CONTAINER, TEXT, UNKNOWN }

    /** Проверяет согласованность статуса и наличия формата. */
    public DetectionResult {
        Objects.requireNonNull(evidence);
        if (format.isEmpty() != (method == Method.UNKNOWN)) {
            throw new IllegalArgumentException("Статус не согласован с форматом");
        }
    }

    /** Создаёт результат проверки с определённым форматом. */
    public static DetectionResult found(FileFormat format, Method method, String evidence) {
        return new DetectionResult(Optional.of(format), method, evidence);
    }

    /** Создаёт результат, для которого расширение не предлагается. */
    public static DetectionResult unknown(String evidence) {
        return new DetectionResult(Optional.empty(), Method.UNKNOWN, evidence);
    }

    /** Возвращает расширение с точкой или тире при отсутствии результата. */
    public String displayedExtension() {
        return format.map(value -> "." + value.extension()).orElse("—");
    }
}
