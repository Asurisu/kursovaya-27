package ru.spbgut.filerecovery.service;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Выбирает новое имя и создаёт копию, не перезаписывая существующие файлы. */
final class ExtensionRecoveryService {
    private static final int MAX_ATTEMPTS = 10_000;

    /** Сравнивает существующий суффикс с предложенным без учёта регистра. */
    boolean hasExtension(Path source, String extension) {
        String name = source.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 && name.substring(dot + 1).toLowerCase(Locale.ROOT).equals(extension);
    }

    /** Копирует содержимое под первым свободным именем. */
    Path copy(Path source, Path directory, String extension) throws IOException {
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Папка назначения не должна быть символической ссылкой: " + directory);
        }
        String base = stem(source.getFileName().toString());
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String suffix = attempt == 0 ? "" : "_" + attempt;
            Path destination = directory.resolve(base + suffix + "." + extension);
            if (tryCopy(source, destination)) {
                return destination;
            }
        }
        throw new IOException("Не удалось подобрать свободное имя в " + directory);
    }

    /** Убирает последний суффикс, сохраняя начальную точку скрытого имени. */
    private String stem(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** Возвращает false только при совпадении имени; частичную копию удаляет. */
    private boolean tryCopy(Path source, Path destination) throws IOException {
        boolean created = false;
        try (var input = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS)) {
            try (var output = Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE)) {
                created = true;
                input.transferTo(output);
            }
            return true;
        } catch (FileAlreadyExistsException ex) {
            if (!created) {
                return false;
            }
            discardPartial(destination, ex);
            throw ex;
        } catch (IOException ex) {
            if (created) {
                discardPartial(destination, ex);
            }
            throw ex;
        }
    }

    /** Пытается удалить созданную неполную копию, не скрывая исходную ошибку. */
    private void discardPartial(Path destination, IOException original) {
        try {
            Files.deleteIfExists(destination);
        } catch (IOException | SecurityException cleanup) {
            original.addSuppressed(cleanup);
        }
    }
}
