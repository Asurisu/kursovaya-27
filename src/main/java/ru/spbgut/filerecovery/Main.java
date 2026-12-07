package ru.spbgut.filerecovery;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.spbgut.filerecovery.cli.CommandLine;

import java.io.IOException;

/** Точка входа автономного консольного JAR. */
public final class Main {
    private static final Logger LOG = LogManager.getLogger(Main.class);

    /** Не позволяет создавать экземпляры класса точки входа. */
    private Main() { }

    /** Запускает программу и передаёт операционной системе итоговый код. */
    public static void main(String[] args) {
        int status = execute(args);
        if (status != 0) {
            System.exit(status);
        }
    }

    /** Разделяет ошибки команды и доступа к данным. */
    private static int execute(String[] args) {
        try {
            return new CommandLine(System.out).run(args);
        } catch (IllegalArgumentException ex) {
            LOG.error("Неверная команда: {}. Подсказка: --help", safe(ex));
            return 2;
        } catch (IOException | SecurityException ex) {
            LOG.error("Операция не выполнена: {}", safe(ex));
            return 1;
        }
    }

    /** Убирает управляющие символы из диагностического сообщения. */
    private static String safe(Exception ex) {
        return ex.getMessage() == null ? ex.getClass().getSimpleName()
                : ex.getMessage().replaceAll("\\p{Cntrl}", " ");
    }
}
