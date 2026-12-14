package dev.serazon.audioanalyser;

/**
 * Process entry point. This class must not extend {@code Application}: when the
 * main class is a JavaFX application and JavaFX is on the classpath rather than
 * the module path, the JVM aborts before {@code main} with "JavaFX runtime
 * components are missing". Forwarding keeps {@code mvn javafx:run} and the
 * later jpackage image on the non-modular path.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        AudioAnalyserApp.main(args);
    }
}
