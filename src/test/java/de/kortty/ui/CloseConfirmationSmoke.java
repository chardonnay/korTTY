package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.LanguageManager;
import de.kortty.model.GlobalSettings;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static com.google.common.truth.Truth.assertThat;

/** Exercises the File menu against a live main window and disposable tabs. */
public final class CloseConfirmationSmoke {
    private Stage owner;
    private MenuItem closeAll;
    private GuardedTab tab;

    public static void main(String[] args) throws Exception {
        System.setProperty("user.home", Files.createTempDirectory("kortty-close-confirmation").toString());
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            CloseConfirmationSmoke smoke = new CloseConfirmationSmoke();
            onFx(smoke::openWindow);
            onFx(() -> {
                smoke.tab.repeatQuit = true;
                MainWindow.requestApplicationQuit();
                MainWindow.requestApplicationQuit();
                assertThat(smoke.tab.confirmations).isEqualTo(0); // Return out of the native callback first.
            });
            onFx(() -> {
                assertThat(smoke.tab.confirmations).isEqualTo(1); // The tab vetoed, including a reentrant quit.
                MainWindow.requestApplicationQuit();
            });
            onFx(() -> {
                assertThat(smoke.tab.confirmations).isEqualTo(2); // A later quit can be cancelled independently.
                smoke.tab.confirmations = 0;
            });
            CompletableFuture<Boolean> rendered = new CompletableFuture<>();
            onFx(() -> {
                smoke.closeAll.fire(); // Must return while the confirmation is still showing.
                DialogPane pane = (DialogPane) smoke.button(ButtonType.OK).getScene().getRoot();
                // Asynchronous snapshot runs on a subsequent frame, as the real dialog stays open.
                var header = pane.lookup(".header-panel .label");
                Bounds bounds = pane.sceneToLocal(header.localToScene(header.getBoundsInLocal()));
                pane.snapshot(snapshot -> {
                    rendered.complete(hasVisibleText(snapshot.getImage(), bounds));
                    return null;
                }, null, null);
            });
            assertThat(rendered.get(10, TimeUnit.SECONDS)).isTrue();
            onFx(() -> {
                smoke.closeAll.fire();
                MainWindow.requestApplicationQuit();
                smoke.button(ButtonType.CANCEL).fire();
                assertThat(smoke.tab.getTabPane()).isNotNull();
                assertThat(smoke.tab.confirmations).isEqualTo(0);
            });
            onFx(() -> {
                smoke.closeAll.fire();
                smoke.button(ButtonType.OK).fire();
            });
            onFx(() -> {
                assertThat(smoke.tab.confirmations).isEqualTo(1);
                assertThat(smoke.tab.getTabPane()).isNotNull(); // Unsaved editor vetoed.
                smoke.tab.approve = true;
                smoke.closeAll.fire();
                smoke.button(ButtonType.OK).fire();
            });
            onFx(() -> {
                assertThat(smoke.tab.confirmations).isEqualTo(2);
                assertThat(smoke.tab.getTabPane()).isNull();
                smoke.owner.hide();
            });
            System.out.println("CloseConfirmationSmoke OK");
        } finally {
            Platform.exit();
        }
    }

    private void openWindow() {
        KorTTYApplication app = new KorTTYApplication();
        try {
            app.init();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        GlobalSettings settings = app.getGlobalSettingsManager().getSettings();
        settings.setLanguage("en");
        settings.setCloseActiveTerminalWindowsWithoutConfirmation(false);
        LanguageManager.getInstance().initialize(settings);
        AppDesignStyleSupport.initializeGlobalStyling(settings.getAppDesign());
        owner = new Stage();
        new MainWindow(owner);
        owner.show();
        TabPane tabs = (TabPane) owner.getScene().lookup(".tab-pane");
        tab = new GuardedTab();
        tabs.getTabs().add(tab);
        closeAll = owner.getScene().getRoot().lookupAll(".menu-bar").stream()
            .map(MenuBar.class::cast).filter(MenuBar::isVisible)
            .flatMap(bar -> bar.getMenus().stream()).flatMap(menu -> menu.getItems().stream())
            .filter(item -> "Close All Tabs".equals(item.getText())).findFirst().orElseThrow();
    }

    private Button button(ButtonType type) {
        var dialogs = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast)
            .filter(stage -> stage.getScene().getRoot() instanceof DialogPane).toList();
        assertThat(dialogs).hasSize(1);
        Stage dialog = dialogs.getFirst();
        assertThat(dialog.getOwner()).isSameInstanceAs(owner);
        DialogPane pane = (DialogPane) dialog.getScene().getRoot();
        assertThat(pane.getHeaderText()).isEqualTo("Close all tabs?");
        Button button = (Button) pane.lookupButton(type);
        assertThat(button.isVisible()).isTrue();
        assertThat(button.getWidth()).isGreaterThan(0.0);
        return button;
    }

    private static boolean hasVisibleText(WritableImage dialog, Bounds header) {
        var pixels = dialog.getPixelReader();
        double darkest = 1.0;
        double lightest = 0.0;
        for (int y = (int) Math.ceil(header.getMinY()); y < (int) header.getMaxY(); y++) {
            for (int x = (int) Math.ceil(header.getMinX()); x < (int) header.getMaxX(); x++) {
                double brightness = pixels.getColor(x, y).getBrightness();
                darkest = Math.min(darkest, brightness);
                lightest = Math.max(lightest, brightness);
            }
        }
        return lightest - darkest > 0.3;
    }

    private static void onFx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    private static final class GuardedTab extends Tab implements HostedCloseGuard {
        int confirmations;
        boolean approve;
        boolean repeatQuit;

        @Override
        public boolean confirmHostedClose() {
            confirmations++;
            if (repeatQuit) {
                repeatQuit = false;
                MainWindow.requestApplicationQuit();
            }
            return approve;
        }
    }
}
