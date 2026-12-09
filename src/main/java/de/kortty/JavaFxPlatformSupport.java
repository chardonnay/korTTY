package de.kortty;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Properties;

/** Platform-specific workarounds for JavaFX startup. */
public final class JavaFxPlatformSupport {

    private static final String PRISM_ORDER = "prism.order";
    private static final String ANIMATION_FULLSPEED = "javafx.animation.fullspeed";
    private static final int PULSE_INTERVAL_MILLIS = 16;
    private static boolean useBoundedIntervalTimer;

    private JavaFxPlatformSupport() {
    }

    static void configureStartup() {
        configureRenderer();
        if (configurePulseTimer(System.getProperties())) {
            useBoundedIntervalTimer = true;
        }
    }

    /**
     * Selects JavaFX's interval timer before toolkit startup. On macOS, stalled CVDisplayLink
     * callbacks can leave existing windows frozen and new windows black while native menus work.
     * An explicit system property takes precedence over the workaround.
     */
    static boolean configurePulseTimer(Properties properties) {
        return contains(properties.getProperty("os.name"), "mac")
                && properties.putIfAbsent(ANIMATION_FULLSPEED, "true") == null;
    }

    static void installPulseRateLimit(Logger logger) {
        if (!useBoundedIntervalTimer) {
            return;
        }
        useBoundedIntervalTimer = false;
        // Wait for the first pulse so the original native timer has already started.
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                stop();
                Platform.runLater(() -> limitPulseRate(logger));
            }
        }.start();
    }

    /**
     * The fullspeed flag starts a 1 ms interval intended for benchmarks. Restart the same
     * Glass timer at the ordinary 16 ms interval. JavaFX exposes no public API for this.
     */
    private static void limitPulseRate(Logger logger) {
        try {
            Class<?> toolkitClass = Class.forName("com.sun.javafx.tk.Toolkit");
            Object toolkit = toolkitClass.getMethod("getToolkit").invoke(null);
            var pulseTimer = toolkit.getClass().getDeclaredField("pulseTimer");
            pulseTimer.setAccessible(true);
            Object timer = pulseTimer.get(toolkit);
            Method start = pulseTimer.getType().getMethod("start", int.class);
            try {
                start.invoke(timer, PULSE_INTERVAL_MILLIS);
            } catch (ReflectiveOperationException failure) {
                try {
                    start.invoke(timer, 1);
                } catch (ReflectiveOperationException fallbackFailure) {
                    failure.addSuppressed(fallbackFailure);
                }
                throw failure;
            }
            logger.info("JavaFX interval timer enabled ({} ms)", PULSE_INTERVAL_MILLIS);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            logger.warn("Could not limit the JavaFX interval timer to {} ms", PULSE_INTERVAL_MILLIS, failure);
        }
    }

    /**
     * Uses JavaFX's software renderer for an x64 JVM emulated on Windows ARM. The Direct3D
     * pipeline can create a window on that combination while failing to paint its scene graph,
     * leaving dialogs completely blank. An explicitly configured Prism pipeline always wins.
     */
    public static void configureRenderer() {
        if (System.getProperty(PRISM_ORDER) != null) {
            return;
        }
        if (requiresSoftwareRenderer(
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                System.getenv("PROCESSOR_IDENTIFIER"),
                System.getenv("PROCESSOR_ARCHITEW6432"))) {
            System.setProperty(PRISM_ORDER, "sw");
        }
    }

    static boolean requiresSoftwareRenderer(
            String osName, String jvmArchitecture, String processorIdentifier,
            String emulationHostArchitecture) {
        return contains(osName, "windows")
                && (contains(jvmArchitecture, "amd64") || contains(jvmArchitecture, "x86_64"))
                && (contains(processorIdentifier, "arm")
                    || contains(processorIdentifier, "aarch64")
                    || contains(emulationHostArchitecture, "arm64")
                    || contains(emulationHostArchitecture, "aarch64"));
    }

    private static boolean contains(String value, String token) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(token);
    }
}
