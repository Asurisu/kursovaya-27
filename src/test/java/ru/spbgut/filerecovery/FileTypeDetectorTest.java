package ru.spbgut.filerecovery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.spbgut.filerecovery.database.SignatureDatabase;
import ru.spbgut.filerecovery.detector.FileTypeDetector;
import ru.spbgut.filerecovery.model.DetectionResult;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** Проверяет сигнатуры, контейнеры, текст и отрицательные результаты. */
class FileTypeDetectorTest {
    @TempDir Path temp;
    private FileTypeDetector detector;

    /** Загружает реальную базу для каждого теста. */
    @BeforeEach
    void prepare() throws IOException {
        detector = new FileTypeDetector(SignatureDatabase.loadDefault());
    }

    /** Проверяет получение расширения из заголовка независимо от имени файла. */
    @ParameterizedTest
    @CsvSource({"89504e470d0a1a0a,png", "255044462d312e37,pdf", "474946383961,gif",
            "526172211a070100,rar", "524946461000000057415645,wav"})
    void detectsSignatures(String hex, String extension) throws IOException {
        assertExtension(write(HexFormat.of().parseHex(hex)), extension);
    }

    /** Проверяет сигнатуру TAR вне начальной части заголовка. */
    @Test
    void detectsOffset() throws IOException {
        byte[] bytes = new byte[512];
        System.arraycopy("ustar".getBytes(StandardCharsets.US_ASCII), 0, bytes, 257, 5);
        assertExtension(write(bytes), "tar");
    }

    /** Проверяет, что те же байты на неверном смещении не дают расширение TAR. */
    @Test
    void declinesWrongOffset() throws IOException {
        byte[] bytes = new byte[512];
        System.arraycopy("ustar".getBytes(StandardCharsets.US_ASCII), 0, bytes, 258, 5);
        assertTrue(detector.detect(write(bytes)).format().isEmpty());
    }

    /** Проверяет различение Office, JAR, APK, EPUB и обычного ZIP. */
    @ParameterizedTest
    @CsvSource({"word/document.xml,docx", "xl/workbook.xml,xlsx", "ppt/presentation.xml,pptx",
            "META-INF/MANIFEST.MF,jar", "AndroidManifest.xml,apk",
            "META-INF/container.xml,epub", "notes/data,zip"})
    void distinguishesArchives(String entry, String ext) throws IOException {
        Path path = temp.resolve("archive");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            add(zip, entry, "");
            if (entry.startsWith("word/") || entry.startsWith("xl/") || entry.startsWith("ppt/")) {
                add(zip, "[Content_Types].xml", "");
            }
            if (ext.equals("apk")) {
                add(zip, "classes.dex", "");
            } else if (ext.equals("epub")) {
                add(zip, "mimetype", "application/epub+zip");
            }
        }
        assertExtension(path, ext);
    }

    /** Проверяет, что две основные части Office не приводят к выбору случайного формата. */
    @Test
    void declinesAmbiguousOffice() throws IOException {
        Path path = temp.resolve("ambiguous");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            add(zip, "[Content_Types].xml", "");
            add(zip, "word/document.xml", "");
            add(zip, "xl/workbook.xml", "");
        }
        assertTrue(detector.detect(path).format().isEmpty());
    }

    /** Проверяет пустой файл, двоичные данные, обрыв ZIP и неизвестную марку ISO BMFF. */
    @ParameterizedTest
    @ValueSource(strings = {"", "01000300ffaa11", "504b03040000", "00000010667479707a7a7a7a00000000"})
    void declinesUnrecognizedBytes(String hex) throws IOException {
        assertEquals(DetectionResult.Method.UNKNOWN,
                detector.detect(write(HexFormat.of().parseHex(hex))).method());
    }

    /** Проверяет настоящий JSON и отсутствие ложной метки JSON для ошибочного синтаксиса. */
    @ParameterizedTest
    @CsvSource(value = {"[1,2]|json", "{\"a\":true}|json", "{a:true}|txt", "[1,]|txt",
            "[1,2] tail|txt", "Первая строка.|txt"}, delimiter = '|')
    void recognizesStrictJsonAndText(String sample, String extension) throws IOException {
        assertExtension(write(sample.getBytes(StandardCharsets.UTF_8)), extension);
    }

    /** Проверяет поддержку UTF-16 с BOM. */
    @Test
    void handlesUtf16() throws IOException {
        assertExtension(write("Локальная заметка".getBytes(StandardCharsets.UTF_16)), "txt");
    }

    /** Проверяет отказ от распознавания текста длиннее 64 КиБ. */
    @Test
    void limitsTextSize() throws IOException {
        assertTrue(detector.detect(write("a".repeat(65_537).getBytes(StandardCharsets.UTF_8)))
                .format().isEmpty());
    }

    /** Проверяет сообщение при повреждённой строке базы. */
    @Test
    void rejectsInvalidRules() {
        var input = new ByteArrayInputStream("bad;X;x;mime;-1;AA;Invalid".getBytes(StandardCharsets.UTF_8));
        assertTrue(assertThrows(IOException.class, () -> SignatureDatabase.load(input))
                .getMessage().contains("1"));
    }

    /** Записывает управляемый образец под именем с обманным суффиксом. */
    private Path write(byte[] bytes) throws IOException {
        return Files.write(temp.resolve("sample.unrelated"), bytes);
    }

    /** Добавляет служебную запись для проверки классификации контейнера. */
    private void add(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /** Сравнивает расширение из детектора с ожидаемым. */
    private void assertExtension(Path path, String extension) throws IOException {
        assertEquals("." + extension, detector.detect(path).displayedExtension());
    }
}
