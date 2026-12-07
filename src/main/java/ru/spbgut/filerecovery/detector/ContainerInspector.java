package ru.spbgut.filerecovery.detector;

import ru.spbgut.filerecovery.model.DetectionResult;
import ru.spbgut.filerecovery.model.FileFormat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import static ru.spbgut.filerecovery.model.DetectionResult.Method.CONTAINER;

/** Различает форматы с общим заголовком ZIP, RIFF или ISO BMFF. */
final class ContainerInspector {
    private static final int MAX_ZIP_ENTRIES = 10_000;
    private static final int MAX_MIMETYPE_BYTES = 80;
    private static final String OFFICE_MIME = "application/vnd.openxmlformats-officedocument.";
    private static final FileFormat ZIP = new FileFormat("ZIP", "zip", "application/zip");
    private static final Map<String, FileFormat> OFFICE = Map.of(
            "word/document.xml", new FileFormat("Документ Word", "docx", OFFICE_MIME + "wordprocessingml.document"),
            "xl/workbook.xml", new FileFormat("Книга Excel", "xlsx", OFFICE_MIME + "spreadsheetml.sheet"),
            "ppt/presentation.xml", new FileFormat("Презентация PowerPoint", "pptx", OFFICE_MIME + "presentationml.presentation"));
    private static final Map<String, FileFormat> RIFF = Map.of(
            "WAVE", new FileFormat("Звук WAVE", "wav", "audio/wav"),
            "AVI ", new FileFormat("Видео AVI", "avi", "video/x-msvideo"),
            "WEBP", new FileFormat("Изображение WebP", "webp", "image/webp"));
    private static final Map<String, String> BRAND_EXTENSIONS = Map.ofEntries(
            Map.entry("avif", "avif"), Map.entry("avis", "avif"),
            Map.entry("heic", "heic"), Map.entry("heix", "heic"),
            Map.entry("qt  ", "mov"), Map.entry("M4A ", "m4a"),
            Map.entry("isom", "mp4"), Map.entry("iso2", "mp4"),
            Map.entry("mp41", "mp4"), Map.entry("mp42", "mp4"));

    /** Проверяет, начинается ли файл известным маркером ZIP. */
    static boolean hasZipHeader(byte[] header) {
        if (header.length < 4 || header[0] != 'P' || header[1] != 'K') {
            return false;
        }
        int first = header[2];
        int second = header[3];
        return (first == 3 && second == 4) || (first == 5 && second == 6)
                || (first == 7 && second == 8);
    }

    /** Читает каталог ZIP. Повреждённому архиву расширение не назначается. */
    DetectionResult inspectZip(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile(), StandardCharsets.UTF_8)) {
            return zip.size() <= MAX_ZIP_ENTRIES
                    ? identifyZip(zip)
                    : DetectionResult.found(ZIP, CONTAINER, "Каталог ZIP открыт; уточнение ограничено 10 000 записями");
        } catch (ZipException | IllegalArgumentException ex) {
            return DetectionResult.unknown("Есть заголовок ZIP, но каталог архива не читается");
        }
    }

    /** Сопоставляет служебные записи ZIP с правилами уточнения формата. */
    private DetectionResult identifyZip(ZipFile zip) throws IOException {
        if (hasEntry(zip, "AndroidManifest.xml") && hasEntry(zip, "classes.dex")) {
            return found("Заголовок ZIP; AndroidManifest.xml и classes.dex", "Пакет Android",
                    "apk", "application/vnd.android.package-archive");
        }
        if (hasEntry(zip, "[Content_Types].xml")) {
            return identifyOffice(zip);
        }
        if (hasEntry(zip, "META-INF/container.xml") && isEpub(zip)) {
            return found("Запись mimetype и META-INF/container.xml", "Электронная книга EPUB",
                    "epub", "application/epub+zip");
        }
        if (hasEntry(zip, "META-INF/MANIFEST.MF")) {
            return found("Служебная запись META-INF/MANIFEST.MF", "Архив Java", "jar", "application/java-archive");
        }
        return DetectionResult.found(ZIP, CONTAINER, "Каталог ZIP прочитан, признаков подтипа нет");
    }

    /** Уточняет подтип Office только при единственной подходящей основной записи. */
    private DetectionResult identifyOffice(ZipFile zip) {
        var main = OFFICE.entrySet().stream().filter(entry -> hasEntry(zip, entry.getKey())).toList();
        if (main.size() > 1) {
            return DetectionResult.unknown("В ZIP найдено несколько конфликтующих частей Office");
        }
        if (main.isEmpty()) {
            return DetectionResult.found(ZIP, CONTAINER, "Тип документа Office не подтверждён основной записью");
        }
        var entry = main.get(0);
        return DetectionResult.found(entry.getValue(), CONTAINER, "[Content_Types].xml и " + entry.getKey());
    }

    /** Сверяет содержимое короткой записи EPUB без извлечения файлов на диск. */
    private boolean isEpub(ZipFile zip) throws IOException {
        var entry = zip.getEntry("mimetype");
        if (entry == null || entry.isDirectory()) {
            return false;
        }
        try (InputStream input = zip.getInputStream(entry)) {
            String type = new String(input.readNBytes(MAX_MIMETYPE_BYTES + 1), StandardCharsets.US_ASCII);
            return type.equals("application/epub+zip");
        }
    }

    /** Проверяет, что запись каталога существует и не обозначает папку. */
    private static boolean hasEntry(ZipFile zip, String name) {
        var entry = zip.getEntry(name);
        return entry != null && !entry.isDirectory();
    }

    /** Анализирует RIFF и блок ftyp; пустой Optional передаёт управление базе сигнатур. */
    Optional<DetectionResult> inspectHeader(byte[] header) {
        if (header.length < 12) {
            return Optional.empty();
        }
        if (ascii(header, 0).equals("RIFF")) {
            return Optional.of(inspectRiff(ascii(header, 8)));
        }
        if (ascii(header, 4).equals("ftyp")) {
            return Optional.of(inspectFtyp(header));
        }
        return Optional.empty();
    }

    /** Определяет подтип RIFF по коду из байтов 8–11. */
    private DetectionResult inspectRiff(String marker) {
        FileFormat format = RIFF.get(marker);
        return format == null ? DetectionResult.unknown("Обнаружен RIFF неизвестного подтипа")
                : DetectionResult.found(format, CONTAINER, "Заголовок RIFF, код " + marker.strip());
    }

    /** Проверяет размер ftyp и выбирает расширение по известной основной марке. */
    private DetectionResult inspectFtyp(byte[] header) {
        long blockLength = Integer.toUnsignedLong(java.nio.ByteBuffer.wrap(header, 0, 4).getInt());
        if (blockLength < 16 || (blockLength - 16) % 4 != 0 || blockLength > header.length) {
            return DetectionResult.unknown("Блок ftyp неполон либо имеет неверный размер");
        }
        String brand = ascii(header, 8);
        String extension = BRAND_EXTENSIONS.get(brand);
        if (extension == null) {
            return DetectionResult.unknown("Марка ISO BMFF не поддерживается");
        }
        String mime = switch (extension) {
            case "avif", "heic" -> "image/" + extension;
            case "m4a" -> "audio/mp4";
            case "mov" -> "video/quicktime";
            default -> "video/mp4";
        };
        return found("Блок ftyp, основная марка " + brand.strip(), "ISO BMFF (" + extension + ")",
                extension, mime);
    }

    /** Декодирует четырёхбайтовый код контейнера как ASCII. */
    private static String ascii(byte[] header, int offset) {
        return new String(header, offset, 4, StandardCharsets.US_ASCII);
    }

    /** Создаёт найденный результат одного из контейнерных правил. */
    private static DetectionResult found(String evidence, String name, String extension, String mime) {
        return DetectionResult.found(new FileFormat(name, extension, mime), CONTAINER, evidence);
    }
}
