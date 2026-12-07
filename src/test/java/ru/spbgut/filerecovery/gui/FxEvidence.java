package ru.spbgut.filerecovery.gui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.image.PixelFormat;
import javafx.stage.Stage;
import javafx.util.Duration;
import ru.spbgut.filerecovery.database.SignatureDatabase;
import ru.spbgut.filerecovery.detector.FileTypeDetector;
import ru.spbgut.filerecovery.service.ProcessingService;
import ru.spbgut.filerecovery.service.ProcessingService.Row;
import ru.spbgut.filerecovery.service.ProcessingService.Status;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/** Дымовая проверка живой формы с записью доказательств работы интерфейса. */
public final class FxEvidence extends Application {
    private static volatile Throwable failure;
    private Path samples;
    private Path out;
    private Path recovered;
    private RecoveryWindow window;
    private int step;
    private int ticks;

    /** JavaFX создаёт экземпляр для измерения сцен приложения. */
    public FxEvidence() { }

    /** Запускает графическую проверку и возвращает ошибку сборщику при нарушении ожидания. */
    public static void main(String[] args) {
        Application.launch(FxEvidence.class, args);
        if (failure != null) {
            throw new IllegalStateException("Ошибка графической проверки", failure);
        }
    }

    /** Показывает реальное окно программы и начинает сценарии. */
    @Override
    public void start(Stage stage) throws Exception {
        samples = Path.of(getParameters().getRaw().get(0));
        out = Path.of(getParameters().getRaw().get(1));
        Files.createDirectories(out);
        recovered = Files.createTempDirectory(out, "recovered-");
        Path stable = Files.createDirectory(recovered.resolve("Копии"));
        Files.writeString(stable.resolve("01-foto.png"), "контроль коллизии");
        window = new RecoveryWindow(new ProcessingService(new FileTypeDetector(SignatureDatabase.loadDefault())));
        RecoveryApplication.show(stage, window);
        var timeline = new Timeline(new KeyFrame(Duration.millis(200), event -> tick(stage)));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
    }

    /** Ждёт завершения фоновой операции, не блокируя события JavaFX. */
    private void tick(Stage stage) {
        try {
            if (++ticks > 80) {
                throw new IllegalStateException("Истекло ожидание действий JavaFX");
            }
            if (!window.isBusy()) {
                advance(stage);
            }
        } catch (Exception ex) {
            failure = ex;
            stage.close();
            Platform.exit();
        }
    }

    /** Нажимает кнопки и проверяет результаты как последовательность наблюдаемых состояний. */
    private void advance(Stage stage) throws Exception {
        switch (step++) {
            case 0 -> detectFolder();
            case 1 -> verifyDetectionAndRestore();
            case 2 -> verifyCopiesAndRunUnknown();
            case 3 -> verifyUnknownAndRunMissing();
            case 4 -> {
                require(status().contains("Операция не выполнена"));
                snapshot("04-missing");
                System.out.println("GUI EVIDENCE: detect, restore, unknown, missing — PASS");
                stage.close();
                Platform.exit();
            }
            default -> { }
        }
    }

    /** Запускает проверку всех файлов, предварительно проверив подсказку без входа. */
    private void detectFolder() {
        button("detect").fire();
        require(status().contains("перед запуском"));
        window.selectSource(samples);
        button("detect").fire();
    }

    /** Проверяет совпадение PNG, DOCX и PDF и запускает восстановление. */
    private void verifyDetectionAndRestore() throws Exception {
        require(table().getItems().size() == 8);
        require(table().getItems().get(0).analysis().displayedExtension().equals(".png"));
        require(table().getItems().get(1).analysis().displayedExtension().equals(".docx"));
        require(table().getItems().get(2).analysis().displayedExtension().equals(".pdf"));
        table().getSelectionModel().select(1);
        snapshot("01-detect");
        window.selectOutput(recovered.resolve("Копии"));
        button("restore").fire();
    }

    /** Проверяет имя копии при коллизии и побайтовое равенство. */
    private void verifyCopiesAndRunUnknown() throws Exception {
        Row first = table().getItems().get(0);
        require(first.status() == Status.COPIED);
        Path path = first.destination().orElseThrow();
        require(path.getFileName().toString().equals("01-foto_1.png"));
        require(Files.mismatch(samples.resolve("01-foto"), path) == -1);
        table().getSelectionModel().select(0);
        snapshot("02-restore");
        window.selectSource(samples.resolve("06-broken-zip"));
        button("restore").fire();
    }

    /** Проверяет отказ в копировании обрезанного ZIP и выбирает отсутствующий путь. */
    private void verifyUnknownAndRunMissing() throws Exception {
        Row row = table().getItems().get(0);
        require(row.status() == Status.UNKNOWN && row.destination().isEmpty());
        snapshot("03-broken");
        window.selectSource(samples.resolve("no-such-file"));
        button("detect").fire();
    }

    /** Находит кнопку по идентификатору. */
    private Button button(String id) {
        return (Button) window.lookup("#" + id);
    }

    /** Возвращает текущее сообщение интерфейса. */
    private String status() {
        return ((Label) window.lookup("#status")).getText();
    }

    /** Получает ту же таблицу, которую видит пользователь. */
    @SuppressWarnings("unchecked")
    private TableView<Row> table() {
        return (TableView<Row>) window.lookup("#results");
    }

    /** Сохраняет пиксели реально построенной JavaFX-сцены без подстановки текста. */
    private void snapshot(String name) throws Exception {
        var image = window.snapshot(new SnapshotParameters(), null);
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height,
                PixelFormat.getIntArgbInstance(), pixels, 0, width);
        var buffer = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        buffer.setRGB(0, 0, width, height, pixels, 0, width);
        ImageIO.write(buffer, "PNG", out.resolve(name + ".png").toFile());
    }

    /** Останавливает проверку, если состояние не соответствует ожиданию. */
    private void require(boolean expected) {
        if (!expected) {
            throw new IllegalStateException("Неожиданное состояние формы, шаг " + step + ": " + status());
        }
    }
}
