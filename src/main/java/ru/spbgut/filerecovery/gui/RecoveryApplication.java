package ru.spbgut.filerecovery.gui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.spbgut.filerecovery.database.SignatureDatabase;
import ru.spbgut.filerecovery.detector.FileTypeDetector;
import ru.spbgut.filerecovery.service.ProcessingService;

import java.io.IOException;

/** Настраивает главное окно и сообщает об ошибке первоначальной загрузки. */
public final class RecoveryApplication extends Application {
    private static final Logger LOG = LogManager.getLogger(RecoveryApplication.class);

    /** Инициализирует объект JavaFX-приложения. */
    public RecoveryApplication() { }

    /** Загружает базу и отображает окно восстановления. */
    @Override
    public void start(Stage stage) {
        try {
            var service = new ProcessingService(new FileTypeDetector(SignatureDatabase.loadDefault()));
            show(stage, new RecoveryWindow(service));
        } catch (IOException | SecurityException ex) {
            LOG.error("Не удалось открыть интерфейс: {}", ex.getMessage());
            new Alert(Alert.AlertType.ERROR, "Не удалось открыть базу сигнатур. " + ex.getMessage()).showAndWait();
        }
    }

    /** Применяет оформление и размеры окна. */
    static void show(Stage stage, RecoveryWindow window) {
        stage.setTitle("Восстановление расширений файлов");
        stage.setMinWidth(820);
        stage.setMinHeight(575);
        stage.setScene(new Scene(window, 1080, 658));
        stage.setOnCloseRequest(event -> {
            if (window.isBusy()) {
                event.consume();
            }
        });
        stage.show();
    }
}
