package ru.spbgut.filerecovery.gui;

import javafx.application.Application;

/** Обычная точка входа для старта JavaFX в отдельном режиме. */
public final class GuiLauncher {
    /** Не позволяет создавать экземпляры класса точки входа. */
    private GuiLauncher() { }

    /** Запускает графическую версию приложения. */
    public static void main(String[] args) {
        Application.launch(RecoveryApplication.class, args);
    }
}
