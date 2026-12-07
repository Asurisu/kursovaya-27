package ru.spbgut.filerecovery.service;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.spbgut.filerecovery.detector.FileTypeDetector;
import ru.spbgut.filerecovery.model.DetectionResult;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Выполняет общие для консоли и JavaFX операции над файлом или каталогом. */
public final class ProcessingService {
    private static final Logger LOG = LogManager.getLogger(ProcessingService.class);
    private static final int MAX_FILES = 10_000;
    private static final LinkOption NO_LINK = LinkOption.NOFOLLOW_LINKS;

    private final FileTypeDetector detector;
    private final ExtensionRecoveryService recovery = new ExtensionRecoveryService();

    /** Состояние обработки входного файла. */
    public enum Status {
        FOUND("Определён"), COPIED("Копия создана"), UNCHANGED("Уже верное"),
        UNKNOWN("Не определён"), ERROR("Ошибка");

        private final String label;

        /** Сохраняет подпись состояния для обоих интерфейсов. */
        Status(String label) {
            this.label = label;
        }

        /** Возвращает русскоязычное состояние. */
        public String label() {
            return label;
        }
    }

    /**
     * Строка результата одной операции.
     * @param source исходный путь
     * @param status состояние операции
     * @param analysis результат распознавания
     * @param destination путь копии, если она создана
     * @param message пояснение
     */
    public record Row(Path source, Status status, DetectionResult analysis,
                      Optional<Path> destination, String message) {
        /** Возвращает имя формата для вывода в таблицу и консоль. */
        public String formatName() {
            return analysis.format().map(f -> f.name()).orElse("—");
        }
    }

    /** Подключает детектор к сервису файловых операций. */
    public ProcessingService(FileTypeDetector detector) {
        this.detector = detector;
    }

    /** Обрабатывает вход и не разрешает создание копий в корне входной папки. */
    public List<Row> process(Path source, boolean recursive, boolean restore, Path target)
            throws IOException {
        Path input = source.toAbsolutePath().normalize();
        boolean directory = Files.isDirectory(input, NO_LINK);
        Path output = outputDirectory(input, directory, target);
        if (directory && restore && input.equals(output)) {
            throw new IOException("Выходная папка должна отличаться от входной");
        }
        List<Path> files = directory ? collect(input, recursive, output) : single(input);
        LOG.info("Операция: {}; вход: {}; файлов: {}", restore ? "восстановить" : "определить", input, files.size());
        return files.stream().map(file -> processFile(file, restore, output)).toList();
    }

    /** Возвращает выбранную папку назначения либо папку recovered по умолчанию. */
    private Path outputDirectory(Path input, boolean directory, Path target) {
        return target != null ? target.toAbsolutePath().normalize()
                : directory ? input.resolve("recovered") : input.resolveSibling("recovered");
    }

    /** Проверяет одиночный путь и возвращает список из одного файла. */
    private List<Path> single(Path input) throws IOException {
        if (!Files.isRegularFile(input, NO_LINK)) {
            throw new IOException("Файл или папка недоступны: " + input);
        }
        return List.of(input);
    }

    /** Собирает не более 10 000 обычных файлов, исключая папку результатов. */
    private List<Path> collect(Path root, boolean recursive, Path output) throws IOException {
        Predicate<Path> included = p -> !output.startsWith(root) || output.equals(root) || !p.startsWith(output);
        try (var paths = Files.walk(root, recursive ? Integer.MAX_VALUE : 1)) {
            List<Path> found = paths.filter(included).filter(p -> Files.isRegularFile(p, NO_LINK))
                    .limit(MAX_FILES + 1L).toList();
            if (found.size() > MAX_FILES) {
                throw new IOException("Слишком много входных файлов: разделите папку на части (до 10 000)");
            }
            return found.stream().sorted().toList();
        } catch (UncheckedIOException ex) {
            throw new IOException("Ошибка обхода папки: " + ex.getCause().getMessage(), ex);
        }
    }

    /** Определяет формат одного файла и при необходимости восстанавливает суффикс. */
    private Row processFile(Path source, boolean restore, Path output) {
        try {
            return result(source, detector.detect(source), restore, output);
        } catch (IOException | SecurityException ex) {
            String reason = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            LOG.warn("Файл {}: {}", source, reason);
            return new Row(source, Status.ERROR, DetectionResult.unknown(reason), Optional.empty(), reason);
        }
    }

    /** Выбирает действие после распознавания; неизвестный тип не копируется. */
    private Row result(Path source, DetectionResult analysis, boolean restore, Path output)
            throws IOException {
        if (analysis.format().isEmpty()) {
            LOG.info("Формат не определён: {}; {}", source, analysis.evidence());
            return row(source, Status.UNKNOWN, analysis);
        }
        String extension = analysis.format().orElseThrow().extension();
        LOG.info("Распознан: {} -> .{} ({})", source, extension, analysis.method());
        if (!restore) {
            return row(source, Status.FOUND, analysis);
        }
        if (recovery.hasExtension(source, extension)) {
            return row(source, Status.UNCHANGED, analysis);
        }
        Path copy = recovery.copy(source, output, extension);
        LOG.info("Создана копия: {}", copy);
        return new Row(source, Status.COPIED, analysis, Optional.of(copy), analysis.evidence());
    }

    /** Создаёт строку результата для операции без новой копии. */
    private Row row(Path source, Status status, DetectionResult analysis) {
        return new Row(source, status, analysis, Optional.empty(), analysis.evidence());
    }
}
