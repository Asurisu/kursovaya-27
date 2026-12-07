package ru.spbgut.filerecovery.model;

import java.util.Objects;

/**
 * Формат файла.
 * @param name название формата
 * @param extension рекомендуемое расширение без точки
 * @param mime MIME-тип
 */
public record FileFormat(String name, String extension, String mime) {
    /** Проверяет обязательные поля и безопасный вид суффикса. */
    public FileFormat {
        Objects.requireNonNull(name);
        Objects.requireNonNull(mime);
        if (name.isBlank() || mime.isBlank() || !extension.matches("[a-z0-9]{1,12}")) {
            throw new IllegalArgumentException("Некорректное описание формата");
        }
    }
}
