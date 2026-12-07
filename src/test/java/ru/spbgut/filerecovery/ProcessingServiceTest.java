package ru.spbgut.filerecovery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.spbgut.filerecovery.database.SignatureDatabase;
import ru.spbgut.filerecovery.detector.FileTypeDetector;
import ru.spbgut.filerecovery.service.ProcessingService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static ru.spbgut.filerecovery.service.ProcessingService.Status.*;

/** Проверяет пакетную обработку и сохранность исходников. */
class ProcessingServiceTest {
    @TempDir Path temp;
    private ProcessingService service;

    /** Создаёт сервис со встроенной базой. */
    @BeforeEach
    void prepare() throws IOException {
        service = new ProcessingService(new FileTypeDetector(SignatureDatabase.loadDefault()));
    }

    /** Проверяет побайтовое равенство копии, сохранение исходника и разрешение коллизии. */
    @Test
    void createsCopyWithoutOverwrite() throws IOException {
        Path source = Files.writeString(temp.resolve("a.bin"), "%PDF-1.7\n");
        Path out = Files.createDirectory(temp.resolve("out"));
        Path existing = Files.writeString(out.resolve("a.pdf"), "не менять");
        var result = service.process(source, false, true, out).get(0);
        assertEquals(COPIED, result.status());
        assertEquals(out.resolve("a_1.pdf"), result.destination().orElseThrow());
        assertEquals(-1L, Files.mismatch(source, out.resolve("a_1.pdf")));
        assertEquals("не менять", Files.readString(existing));
        assertTrue(Files.exists(source));
    }

    /** Проверяет, что подходящий суффикс не приводит к созданию копии. */
    @Test
    void preservesMatchingExtension() throws IOException {
        Path source = Files.writeString(temp.resolve("a.PDF"), "%PDF-1.7\n");
        assertEquals(UNCHANGED, service.process(source, false, true, null).get(0).status());
        assertFalse(Files.exists(temp.resolve("recovered")));
    }

    /** Проверяет, что неизвестный файл не создаёт выходную папку. */
    @Test
    void skipsUnknown() throws IOException {
        Path source = Files.createFile(temp.resolve("empty"));
        assertEquals(UNKNOWN, service.process(source, false, true, null).get(0).status());
        assertFalse(Files.exists(temp.resolve("recovered")));
    }

    /** Проверяет рекурсию и исключение каталога готовых файлов. */
    @Test
    void recursesAndIgnoresOutput() throws IOException {
        Files.writeString(temp.resolve("top"), "Данные");
        Files.writeString(Files.createDirectory(temp.resolve("sub")).resolve("nested"), "Текст");
        Files.writeString(Files.createDirectory(temp.resolve("recovered")).resolve("done"), "Старый результат");
        assertEquals(1, service.process(temp, false, false, null).size());
        assertEquals(2, service.process(temp, true, false, null).size());
    }

    /** Проверяет сообщение для пути, которого нет. */
    @Test
    void rejectsMissingPath() {
        assertThrows(IOException.class, () -> service.process(temp.resolve("missing"), false, false, null));
    }

    /** Проверяет обработку случая, когда вместо выходной папки указан существующий файл. */
    @Test
    void reportsInvalidOutputWithoutAffectingSource() throws IOException {
        Path source = Files.writeString(temp.resolve("draft"), "Текст");
        Path destination = Files.createFile(temp.resolve("not-a-folder"));
        assertEquals(ERROR, service.process(source, false, true, destination).get(0).status());
        assertEquals("Текст", Files.readString(source));
    }

    /** Проверяет отказ от восстановления прямо в корень входной папки. */
    @Test
    void rejectsSameInputAndOutputDirectory() {
        assertThrows(IOException.class, () -> service.process(temp, true, true, temp));
    }
}
