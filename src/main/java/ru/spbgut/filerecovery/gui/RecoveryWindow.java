package ru.spbgut.filerecovery.gui;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.spbgut.filerecovery.service.ProcessingService;
import ru.spbgut.filerecovery.service.ProcessingService.Row;
import ru.spbgut.filerecovery.service.ProcessingService.Status;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

/** Форма выбора входа, запуска анализа и просмотра результатов. */
final class RecoveryWindow extends BorderPane {
    private static final Logger LOG = LogManager.getLogger(RecoveryWindow.class);
    private final ProcessingService service;
    private final TableView<Row> table = new TableView<>();
    private final Label sourceLabel = new Label("Не выбран");
    private final Label outputLabel = new Label("Папка recovered по умолчанию");
    private final Label status = new Label("Выберите файл или папку, чтобы начать.");
    private final Label details = new Label("Выберите строку, чтобы увидеть причину результата.");
    private final CheckBox recursive = new CheckBox("Включая подпапки");
    private final Button detect = new Button("Определить");
    private final Button restore = new Button("Восстановить копии");
    private final ProgressIndicator progress = new ProgressIndicator();
    private Path source;
    private Path output;
    private boolean busy;

    /** Создаёт элементы формы и связывает их с общим сервисом. */
    RecoveryWindow(ProcessingService service) {
        this.service = service;
        getStyleClass().add("recovery");
        var style = RecoveryWindow.class.getResource("/recovery.css");
        if (style != null) {
            getStylesheets().add(style.toExternalForm());
        }
        setTop(header());
        setCenter(resultPanel());
        setBottom(footer());
    }

    /** Строит верхнюю часть окна с выбором путей и действиями. */
    private VBox header() {
        Label title = new Label("Восстановление расширений");
        title.getStyleClass().add("app-title");
        Label hint = new Label("Тип определяется по содержимому. Восстановление сохраняет исходные файлы.");
        hint.getStyleClass().add("subtitle");
        Button file = new Button("Выбрать файл");
        Button folder = new Button("Выбрать папку");
        Button destination = new Button("Куда сохранить");
        file.setOnAction(event -> chooseFile());
        folder.setOnAction(event -> chooseDirectory(false));
        destination.setOnAction(event -> chooseDirectory(true));
        detect.setId("detect");
        restore.setId("restore");
        restore.getStyleClass().add("primary");
        detect.setOnAction(event -> run(false));
        restore.setOnAction(event -> run(true));
        HBox actions = new HBox(10, new Label("Операции:"), detect, restore, recursive, progress);
        actions.setAlignment(Pos.CENTER_LEFT);
        progress.setPrefSize(19, 19);
        progress.setVisible(false);
        VBox header = new VBox(10, title, hint, pathRow("Вход:", sourceLabel, file, folder),
                pathRow("Копии:", outputLabel, destination), actions);
        header.getStyleClass().add("header");
        return header;
    }

    /** Строит строку с именем поля, выбранным путём и кнопками. */
    private HBox pathRow(String name, Label value, Button... buttons) {
        Label caption = new Label(name);
        caption.setMinWidth(60);
        value.getStyleClass().add("path");
        value.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(value, Priority.ALWAYS);
        HBox row = new HBox(8, caption, value);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().addAll(buttons);
        return row;
    }

    /** Настраивает таблицу и переключение подробностей выбранной строки. */
    private VBox resultPanel() {
        table.setId("results");
        table.setPlaceholder(new Label("После анализа здесь появится список результатов"));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(column("Файл", 170, row -> row.source().getFileName().toString()));
        table.getColumns().add(column("Состояние", 135, row -> row.status().label()));
        table.getColumns().add(column("Формат", 145, Row::formatName));
        table.getColumns().add(column("Расширение", 95, row -> row.analysis().displayedExtension()));
        table.getColumns().add(column("Объяснение", 445, Row::message));
        table.getSelectionModel().selectedItemProperty().addListener((o, before, row) -> showDetails(row));
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox panel = new VBox(table);
        panel.setPadding(new Insets(0, 22, 8, 22));
        return panel;
    }

    /** Создаёт текстовый столбец с единообразным получением значения. */
    private TableColumn<Row, String> column(String caption, double width, Function<Row, String> value) {
        TableColumn<Row, String> column = new TableColumn<>(caption);
        column.setPrefWidth(width);
        column.setCellValueFactory(model -> new ReadOnlyStringWrapper(value.apply(model.getValue())));
        return column;
    }

    /** Строит панель сводки и пояснения выбранной строки. */
    private VBox footer() {
        status.setId("status");
        status.getStyleClass().add("status");
        details.setWrapText(true);
        details.setMinHeight(52);
        details.getStyleClass().add("details");
        VBox footer = new VBox(9, status, details);
        footer.setPadding(new Insets(3, 22, 15, 22));
        return footer;
    }

    /** Открывает стандартный диалог выбора файла. */
    private void chooseFile() {
        if (!busy) {
            File selected = new FileChooser().showOpenDialog(getScene().getWindow());
            if (selected != null) {
                selectSource(selected.toPath());
            }
        }
    }

    /** Открывает стандартный диалог выбора входной или выходной папки. */
    private void chooseDirectory(boolean destination) {
        if (!busy) {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(destination ? "Куда сохранить копии" : "Выберите папку для анализа");
            File selected = chooser.showDialog(getScene().getWindow());
            if (selected != null && destination) {
                selectOutput(selected.toPath());
            } else if (selected != null) {
                selectSource(selected.toPath());
            }
        }
    }

    /** Обновляет входной путь после подтверждения выбора. */
    void selectSource(Path path) {
        source = path;
        sourceLabel.setText(labelPath(path));
        sourceLabel.setTooltip(new javafx.scene.control.Tooltip(path.toString()));
        table.getItems().clear();
        status.setText("Вход выбран. Можно запустить анализ или восстановление.");
    }

    /** Обновляет указанный каталог для новых копий. */
    void selectOutput(Path path) {
        output = path;
        outputLabel.setText(labelPath(path));
        outputLabel.setTooltip(new javafx.scene.control.Tooltip(path.toString()));
    }

    /** Сокращает путь для формы, не теряя имя корневого диска. */
    private String labelPath(Path path) {
        return path.getFileName() == null ? path.toString() : path.getFileName().toString();
    }

    /** Возвращает состояние фонового задания. */
    boolean isBusy() {
        return busy;
    }

    /** Проверяет выбор входа и запускает выполнение вне потока интерфейса. */
    private void run(boolean copy) {
        if (busy) {
            return;
        }
        if (source == null) {
            status.setText("Выберите файл или папку перед запуском.");
            return;
        }
        startTask(operation(copy));
    }

    /** Фиксирует параметры на момент запуска операции. */
    private Task<List<Row>> operation(boolean copy) {
        Path input = source;
        Path destination = output;
        boolean scanSubfolders = recursive.isSelected();
        return new Task<>() {
            /** Выполняет чтение и запись на фоновом потоке. */
            @Override
            protected List<Row> call() throws java.io.IOException {
                return service.process(input, scanSubfolders, copy, destination);
            }
        };
    }

    /** Устанавливает обработчики успешного и неуспешного завершения. */
    private void startTask(Task<List<Row>> task) {
        setBusy(true);
        table.getItems().clear();
        status.setText("Выполняется проверка…");
        task.setOnSucceeded(event -> showResult(task.getValue()));
        task.setOnFailed(event -> showFailure(task.getException()));
        new Thread(task, "file-recovery-io").start();
    }

    /** Заполняет таблицу и рассчитывает счётчики результатов. */
    private void showResult(List<Row> rows) {
        table.getItems().setAll(rows);
        status.setText(String.format("Файлов: %d     Копий: %d     Не определено: %d     Ошибок: %d",
                rows.size(), count(rows, Status.COPIED), count(rows, Status.UNKNOWN), count(rows, Status.ERROR)));
        if (!rows.isEmpty()) {
            table.getSelectionModel().selectFirst();
        }
        setBusy(false);
    }

    /** Показывает исключение одним сообщением и возвращает управление пользователю. */
    private void showFailure(Throwable error) {
        LOG.warn("Ошибка операции: {}", error.getMessage());
        status.setText("Операция не выполнена: " + error.getMessage());
        setBusy(false);
    }

    /** Считает файлы с выбранным статусом. */
    private long count(List<Row> rows, Status value) {
        return rows.stream().filter(row -> row.status() == value).count();
    }

    /** Показывает пояснение и полный путь результата для выбранной строки. */
    private void showDetails(Row row) {
        details.setText(row == null ? "Выберите строку, чтобы увидеть причину результата."
                : row.message() + row.destination()
                .map(path -> "\nКопия: " + path.getFileName()).orElse(""));
    }

    /** Блокирует повторный запуск и показывает индикатор до завершения I/O. */
    private void setBusy(boolean value) {
        busy = value;
        detect.setDisable(value);
        restore.setDisable(value);
        recursive.setDisable(value);
        progress.setVisible(value);
    }
}
