package ru.spbgut.filerecovery.detector;

import ru.spbgut.filerecovery.database.SignatureDatabase;
import ru.spbgut.filerecovery.model.DetectionResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import static ru.spbgut.filerecovery.model.DetectionResult.Method.SIGNATURE;

/** Определяет формат без использования имени файла. */
public final class FileTypeDetector {
    private final SignatureDatabase database;
    private final ContainerInspector containers = new ContainerInspector();
    private final TextClassifier text = new TextClassifier();

    /** Создаёт анализатор для переданной базы правил. */
    public FileTypeDetector(SignatureDatabase database) {
        this.database = database;
    }

    /** Проверяет заголовок контейнера, базу сигнатур и при необходимости текст. */
    public DetectionResult detect(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Путь не указывает на обычный файл: " + path);
        }
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] header = input.readNBytes(SignatureDatabase.HEADER_LIMIT);
            if (header.length == 0) {
                return DetectionResult.unknown("Пустой файл");
            }
            if (ContainerInspector.hasZipHeader(header)) {
                return containers.inspectZip(path);
            }
            var binary = inspectBinary(header);
            if (binary.isPresent()) {
                return binary.get();
            }
            return text.classify(header, input);
        }
    }

    /** Применяет контейнерные и сигнатурные правила к одному буферу. */
    private java.util.Optional<DetectionResult> inspectBinary(byte[] header) {
        return containers.inspectHeader(header).or(() -> database.match(header).map(rule ->
                DetectionResult.found(rule.format(), SIGNATURE,
                        rule.description() + "; смещение " + rule.offset() + " байт")));
    }
}
