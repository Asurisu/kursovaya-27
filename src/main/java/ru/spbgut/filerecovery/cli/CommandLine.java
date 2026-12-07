package ru.spbgut.filerecovery.cli;

import ru.spbgut.filerecovery.database.SignatureDatabase;
import ru.spbgut.filerecovery.detector.FileTypeDetector;
import ru.spbgut.filerecovery.service.ProcessingService;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

/** Разбирает команды и выводит результаты в терминал. */
public final class CommandLine {
    private static final String HELP = """
            Восстановление расширений файлов — вариант 27
            java -jar file-extension-recovery.jar detect <файл|папка> [-r]
            java -jar file-extension-recovery.jar restore <файл|папка> [-r] [-o <папка>]
            java -jar file-extension-recovery.jar list
            java -jar file-extension-recovery.jar --help
            -r — включить вложенные папки; -o — папка для копий (по умолчанию recovered).
            """;
    private final PrintStream out;

    /** Принимает поток обычного вывода для консоли или теста. */
    public CommandLine(PrintStream out) {
        this.out = out;
    }

    /** Выполняет справку, просмотр базы, анализ или восстановление. */
    public int run(String[] args) throws IOException {
        if (args.length == 0 || (args.length == 1 && List.of("--help", "-h").contains(args[0]))) {
            out.print(HELP);
            return 0;
        }
        if (args.length == 1 && args[0].equals("list")) {
            showRules(SignatureDatabase.loadDefault());
            return 0;
        }
        Request request = parse(args);
        ProcessingService service = new ProcessingService(new FileTypeDetector(SignatureDatabase.loadDefault()));
        var rows = service.process(request.input, request.recursive, request.restore, request.output);
        return printResults(rows);
    }

    /** Проверяет команду и обязательный путь до запуска файловых действий. */
    private Request parse(String[] args) {
        if (args.length < 2 || !List.of("detect", "restore").contains(args[0])) {
            throw new IllegalArgumentException("Ожидается detect/restore с путём, list или --help");
        }
        boolean restore = args[0].equals("restore");
        boolean recursive = false;
        Path output = null;
        for (int index = 2; index < args.length; index++) {
            if (args[index].equals("-r") && !recursive) {
                recursive = true;
            } else if (args[index].equals("-o") && restore && output == null && index + 1 < args.length) {
                output = Path.of(args[++index]);
            } else {
                throw new IllegalArgumentException("Неизвестный, повторный или неполный аргумент: " + args[index]);
            }
        }
        return new Request(Path.of(args[1]), recursive, restore, output);
    }

    /** Показывает конкретные правила, смещения и байты. */
    private void showRules(SignatureDatabase database) {
        out.println("Правил в базе: " + database.rules().size());
        database.rules().forEach(rule ->
                out.printf(".%-7s +%-3d %-20s %s%n",
                        rule.format().extension(), rule.offset(), rule.hex(), rule.format().name()));
        out.println("Дополнительно анализируются контейнеры ZIP, RIFF, ISO BMFF и текст.");
    }

    /** Печатает итог и возвращает код 1 при наличии ошибки ввода-вывода. */
    private int printResults(List<ProcessingService.Row> rows) {
        rows.forEach(this::printRow);
        long errors = count(rows, ProcessingService.Status.ERROR);
        out.printf("Всего: %d; копий: %d; не определено: %d; ошибок: %d%n",
                rows.size(), count(rows, ProcessingService.Status.COPIED),
                count(rows, ProcessingService.Status.UNKNOWN), errors);
        return errors == 0 ? 0 : 1;
    }

    /** Печатает результат и пояснение для одного файла. */
    private void printRow(ProcessingService.Row row) {
        out.printf("%s | %s | %s %s%n  %s%n",
                singleLine(row.source().getFileName().toString()), row.status().label(),
                row.formatName(), row.analysis().displayedExtension(), singleLine(row.message()));
        row.destination().ifPresent(path -> out.println("  Копия: " + singleLine(path.toString())));
    }

    /** Считает строки с указанным статусом. */
    private long count(List<ProcessingService.Row> rows, ProcessingService.Status status) {
        return rows.stream().filter(row -> row.status() == status).count();
    }

    /** Убирает управляющие знаки из значений, печатаемых в консоль. */
    private String singleLine(String text) {
        return text.replaceAll("\\p{Cntrl}", " ");
    }

    /** Параметры запроса после проверки команды. */
    private record Request(Path input, boolean recursive, boolean restore, Path output) { }
}
