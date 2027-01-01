package dev.zoroaster1x.vlcskin.app;

import dev.zoroaster1x.vlcskin.Version;
import dev.zoroaster1x.vlcskin.app.config.AppPaths;
import dev.zoroaster1x.vlcskin.app.config.SettingsStore;
import dev.zoroaster1x.vlcskin.app.config.StudioSettings;
import dev.zoroaster1x.vlcskin.app.dialog.ProgressDialog;
import dev.zoroaster1x.vlcskin.app.i18n.Messages;
import dev.zoroaster1x.vlcskin.app.theme.ThemeManager;
import dev.zoroaster1x.vlcskin.edit.EditorSession;
import dev.zoroaster1x.vlcskin.format.VltCodec;
import dev.zoroaster1x.vlcskin.mcp.EditorService;
import dev.zoroaster1x.vlcskin.model.SkinTheme;
import dev.zoroaster1x.vlcskin.util.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.JTextComponent;

/**
 * The application state behind the window: session, settings and operations.
 */
public final class Studio {

    private final EditorService service;
    private final SettingsStore settingsStore;
    private volatile StudioSettings settings;
    private final List<Consumer<String>> statusListeners = new ArrayList<>();
    private boolean darkTheme = true;
    private boolean inspectorEditing;
    private volatile String lastOfferedVersion;

    public Studio(EditorService service, SettingsStore settingsStore, StudioSettings settings) {
        this.service = service;
        this.settingsStore = settingsStore;
        this.settings = settings;
        this.darkTheme = ThemeManager.byId(settings.getTheme()).dark();
        ThemeManager.applyFontScale(settings.getFontScale());
        // Session changes can arrive from an MCP thread; the panels are Swing.
        service.setDispatcher(runnable -> {
            if (SwingUtilities.isEventDispatchThread()) {
                runnable.run();
            } else {
                SwingUtilities.invokeLater(runnable);
            }
        });
    }

    public EditorService service() {
        return service;
    }

    public EditorSession session() {
        return service.session();
    }

    public StudioSettings settings() {
        return settings;
    }

    /**
     * Runs an inspector field commit. The inspector listens to session changes
     * and skips rebuilding itself while its own field is committing, so focus
     * and the caret stay where the user is typing.
     */
    public void runInspectorEdit(Runnable action) {
        boolean previous = inspectorEditing;
        inspectorEditing = true;
        try {
            action.run();
        } finally {
            inspectorEditing = previous;
        }
    }

    public boolean isInspectorEditing() {
        return inspectorEditing;
    }

    public void replaceSettings(StudioSettings newSettings) {
        this.settings = newSettings;
    }

    public boolean isDarkTheme() {
        return darkTheme;
    }

    public void setDarkTheme(boolean dark) {
        this.darkTheme = dark;
        settings.setTheme(dark ? "dark" : "light");
        ThemeManager.apply(settings.getTheme());
        saveSettings();
    }

    public void applyTheme(String id) {
        darkTheme = ThemeManager.byId(id).dark();
        settings.setTheme(id);
        ThemeManager.apply(id);
        saveSettings();
    }

    /**
     * Applies and stores the interface font scale.
     */
    public void applyFontScale(int percent) {
        settings.setFontScale(percent);
        ThemeManager.applyFontScale(percent);
        saveSettings();
    }

    public void saveSettings() {
        settingsStore.save(settings);
    }

    public void addStatusListener(Consumer<String> listener) {
        synchronized (statusListeners) {
            statusListeners.add(listener);
        }
    }

    public void status(String message) {
        List<Consumer<String>> snapshot;
        synchronized (statusListeners) {
            snapshot = List.copyOf(statusListeners);
        }
        Runnable notify = () -> snapshot.forEach(listener -> listener.accept(message));
        if (SwingUtilities.isEventDispatchThread()) {
            notify.run();
        } else {
            SwingUtilities.invokeLater(notify);
        }
    }


    public void openFile(Path file) {
        openFile(file, null);
    }

    public void openFile(Path file, java.awt.Component parent) {
        if (!confirmDiscard(parent)) {
            return;
        }
        var outcome = service.open(file.toAbsolutePath().toString());
        if (outcome.error()) {
            error(outcome.text());
            return;
        }
        settings.remember(file.toAbsolutePath().toString());
        saveSettings();
        status("Opened " + file.getFileName());
        service.session().fireChanged();
    }

    public void openDialog(java.awt.Component parent) {
        JFileChooser chooser = chooser(parent, "Open skin",
                new FileNameExtensionFilter("VLC skins (*.xml, *.vlt)", "xml", "vlt"));
        if (chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path file = chooser.getSelectedFile().toPath();
        settings.setLastDirectory(chooser.getCurrentDirectory().getAbsolutePath());
        saveSettings();
        if (file.getFileName().toString().toLowerCase().endsWith(".vlt")) {
            importVlt(parent, file);
        } else {
            openFile(file, parent);
        }
    }

    public void newSkin() {
        service.newSkin("Untitled");
        status("New skin");
        service.session().fireChanged();
    }

    /**
     * Asks for a target file first, creates or replaces it, and only then
     * starts the in-memory skin pointed at that file.
     */
    public void newSkin(java.awt.Component parent) {
        if (!confirmDiscard(parent)) {
            return;
        }
        JFileChooser chooser = chooser(parent, "New skin",
                new FileNameExtensionFilter("VLC skin (*.xml)", "xml"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath().toAbsolutePath();
        if (!target.getFileName().toString().toLowerCase().endsWith(".xml")) {
            target = target.resolveSibling(target.getFileName() + ".xml");
        }
        if (Files.exists(target)) {
            int replace = JOptionPane.showConfirmDialog(parent,
                    "Replace the existing file \"" + target.getFileName() + "\"?", "New skin",
                    JOptionPane.YES_NO_OPTION);
            if (replace != JOptionPane.YES_OPTION) {
                return;
            }
        }
        service.newSkin("Untitled");
        var outcome = service.save(target.toString());
        if (outcome.error()) {
            error(outcome.text());
            return;
        }
        settings.remember(target.toString());
        settings.setLastDirectory(target.getParent().toString());
        saveSettings();
        status("New skin");
        service.session().fireChanged();
    }

    public boolean save() {
        return save(null);
    }

    /**
     * Saves the current document, prompting for a path when it is untitled or
     * when a parent was given and the operation needs a dialog. Returns false
     * when the user cancels or the write fails.
     */
    public boolean save(java.awt.Component parent) {
        EditorSession session = session();
        if (session.file() == null) {
            return saveAsDialog(parent);
        }
        var outcome = service.save(session.file().toString());
        if (outcome.error()) {
            error(outcome.text());
            return false;
        }
        settings.remember(session.file().toString());
        saveSettings();
        status("Saved " + session.file().getFileName());
        return true;
    }

    public boolean saveAsDialog(java.awt.Component parent) {
        JFileChooser chooser = chooser(parent, "Save skin as",
                new FileNameExtensionFilter("VLC skin (*.xml)", "xml"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return false;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase().endsWith(".xml")) {
            target = target.resolveSibling(target.getFileName() + ".xml");
        }
        var outcome = service.save(target.toString());
        if (outcome.error()) {
            error(outcome.text());
            return false;
        }
        settings.remember(target.toString());
        settings.setLastDirectory(target.getParent().toString());
        saveSettings();
        status("Saved " + target.getFileName());
        service.session().fireChanged();
        return true;
    }

    /**
     * Asks what to do with unsaved edits before the current document is
     * replaced. Returns false when the user cancels or saving failed.
     */
    public boolean confirmDiscard(java.awt.Component parent) {
        if (!session().isDirty()) {
            return true;
        }
        int choice = JOptionPane.showConfirmDialog(parent,
                Messages.get("APP_SAVE_CHANGES", "Save changes before closing?"),
                Version.NAME, JOptionPane.YES_NO_CANCEL_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            return save(parent);
        }
        return choice == JOptionPane.NO_OPTION;
    }

    /**
     * Imports a VLT next to itself, after the original confirmation.
     */
    public void importVlt(java.awt.Component parent, Path archive) {
        if (!confirmDiscard(parent)) {
            return;
        }
        String base = archive.getFileName().toString().replaceAll("(?i)\\.(vlt|zip|tar|gz)$", "");
        Path folder = archive.toAbsolutePath().getParent().resolve(base + "_unpacked");
        int confirm = JOptionPane.showConfirmDialog(parent,
                Messages.get("VLT_EX_MSG",
                        "The VLT file will be unpacked to a subfolder called \"%f\".\nDo you want to continue?")
                        .replace("%f", folder.getFileName().toString()),
                Messages.get("VLT_EX_TITLE", "Importing a VLT file"),
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        if (Files.exists(folder.resolve("theme.xml"))) {
            if (JOptionPane.showConfirmDialog(parent,
                    "The folder already exists. Replace it?", "Import VLT",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return;
            }
            try {
                deleteTree(folder);
            } catch (IOException ex) {
                error(ex.getMessage());
                return;
            }
        }
        try {
            var outcome = new ProgressDialog(parent).run(
                    Messages.get("VLT_EX_TITLE", "Importing a VLT file"),
                    Messages.get("VLT_EX_PROGRESS", "Unpacking VLT file..."),
                    () -> service.importVlt(archive.toAbsolutePath().toString(), folder.toString()));
            if (outcome.error()) {
                error(outcome.text());
                return;
            }
            Path opened = session().file() == null ? folder.resolve("theme.xml") : session().file();
            settings.remember(opened.toString());
            settings.setLastDirectory(opened.toAbsolutePath().getParent().toString());
            saveSettings();
            status("Imported " + archive.getFileName());
            service.session().fireChanged();
            JOptionPane.showMessageDialog(parent, "Imported " + archive.getFileName(),
                    Messages.get("VLT_EX_TITLE", "Importing a VLT file"), JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    public void importVlt(Path archive) {
        importVlt(null, archive);
    }

    public void exportVltDialog(java.awt.Component parent) {
        JFileChooser chooser = chooser(parent, "Export VLT",
                new FileNameExtensionFilter("VLC theme (*.vlt)", "vlt"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase().endsWith(".vlt")) {
            target = target.resolveSibling(target.getFileName() + ".vlt");
        }
        Path exportTarget = target;
        List<String> missing = missingReferencedFiles();
        try {
            var outcome = new ProgressDialog(parent).run(
                    "Export VLT",
                    Messages.get("VLT_PROGRESS", "Creating VLT file..."),
                    () -> service.exportVlt(exportTarget.toString()));
            if (outcome.error()) {
                error(outcome.text());
                return;
            }
            status("Exported " + exportTarget.getFileName());
            if (!missing.isEmpty()) {
                status("Warning: files that do not exist were skipped: " + String.join(", ", missing));
            }
            JOptionPane.showMessageDialog(parent, Messages.get("VLT_SUCCESS_MSG", "VLT file has been successfully created."),
                    Messages.get("VLT_SUCCESS_TITLE", "VLT file created"), JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    /**
     * Files the theme references that the exporter will skip because they are absent.
     */
    private List<String> missingReferencedFiles() {
        Path folder = session().file() == null ? Path.of(".") : session().file().getParent();
        if (folder == null) {
            folder = Path.of(".");
        }
        List<String> missing = new ArrayList<>();
        for (String relative : VltCodec.referencedFiles(session().theme())) {
            if (relative == null || relative.isBlank()) {
                continue;
            }
            Path asset = folder.resolve(relative.replace('\\', '/')).normalize();
            if (!Files.isRegularFile(asset)) {
                missing.add(relative);
            }
        }
        return missing;
    }

    public void renderPreviewDialog(java.awt.Component parent) {
        JFileChooser chooser = chooser(parent, "Save preview",
                new FileNameExtensionFilter("PNG image (*.png)", "png"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            dev.zoroaster1x.vlcskin.snapshot.PreviewSnapshot.Result result =
                    dev.zoroaster1x.vlcskin.snapshot.PreviewSnapshot.capture(session(), 1);
            Files.write(chooser.getSelectedFile().toPath(), result.png());
            status("Preview written");
        } catch (IOException | IllegalStateException ex) {
            error(ex.getMessage());
        }
    }

    public JFileChooser chooser(java.awt.Component parent, String title, FileNameExtensionFilter filter) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileFilter(filter);
        if (settings.getLastDirectory() != null) {
            chooser.setCurrentDirectory(Path.of(settings.getLastDirectory()).toFile());
        } else {
            Path fallback = defaultDirectory();
            if (fallback != null) {
                chooser.setCurrentDirectory(fallback.toFile());
            }
        }
        if (settings.getLastDirectory() == null && chooser.getCurrentDirectory() != null) {
            settings.setLastDirectory(chooser.getCurrentDirectory().getAbsolutePath());
        }
        return chooser;
    }

    /**
     * The folder the file choosers start in when there is no last directory:
     * VLC's skins folder when it exists, otherwise the examples folder under
     * the config directory, created on demand. Never the home folder.
     */
    private Path defaultDirectory() {
        Path skins = dev.zoroaster1x.vlcskin.util.VlcFinder.skinsFolder();
        if (Files.isDirectory(skins)) {
            return skins;
        }
        Path examples = AppPaths.examplesDir();
        try {
            Files.createDirectories(examples);
            return examples;
        } catch (IOException ex) {
            return null;
        }
    }

    /**
     * Asks GitHub for the releases in the background. A newer version opens the
     * update prompt with the notes of every release the user missed; failures
     * only reach the status bar when the user asked for the check. A periodic
     * check never offers the same version twice; only the update button
     * installs anything.
     */
    public void checkForUpdates(java.awt.Component parent, Runnable quit, boolean interactive) {
        Thread.ofVirtual().name("vlc-skin-studio-update-check").start(() -> {
            dev.zoroaster1x.vlcskin.update.UpdateService.UpdateInfo info;
            try {
                info = new dev.zoroaster1x.vlcskin.update.UpdateService().check();
            } catch (Exception ex) {
                if (interactive) {
                    status("Update check failed: " + ex.getMessage());
                }
                return;
            }
            if (info.updateAvailable()) {
                String offered = info.latest().version();
                if (!interactive && offered.equals(lastOfferedVersion)) {
                    return;
                }
                lastOfferedVersion = offered;
                SwingUtilities.invokeLater(() -> new dev.zoroaster1x.vlcskin.app.dialog.UpdateDialog(
                        this, parent, info, quit).setVisible(true));
            } else if (interactive) {
                status(Version.NAME + " " + Version.VERSION + " is up to date");
            }
        });
    }

    /**
     * Re-checks the releases every 30 minutes while the window is open, so a
     * release cut during a long session still reaches the user. Installing
     * always needs the update button; the timer only checks.
     */
    public void startUpdateTimer(java.awt.Component parent, Runnable quit) {
        int halfHour = 30 * 60 * 1000;
        javax.swing.Timer timer = new javax.swing.Timer(halfHour, event -> {
            if (settings.isAutoUpdate()) {
                checkForUpdates(parent, quit, false);
            }
        });
        timer.setInitialDelay(halfHour);
        timer.setRepeats(true);
        timer.start();
    }

    public void error(String message) {
        status(message);
        runOnEdt(() -> JOptionPane.showMessageDialog(null, message, "VLC Skin Studio",
                JOptionPane.ERROR_MESSAGE));
    }

    public void runOnEdt(Runnable runnable) {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
        } else {
            SwingUtilities.invokeLater(runnable);
        }
    }

    /**
     * Replaces the whole document from an edited XML text, with validation.
     */
    /**
     * Removes a directory tree, used only after the user confirmed replacing
     * an unpacked VLT folder.
     */
    private static void deleteTree(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        try (var paths = Files.walk(folder)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    public void applyXml(String xml, java.awt.Component parent) {
        var result = dev.zoroaster1x.vlcskin.format.SkinParser.parse(
                xml.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                session().file() == null ? "untitled.xml" : session().file().toString());
        if (result.hasErrors()) {
            StringBuilder message = new StringBuilder("The XML has errors:\n");
            result.issues().stream()
                    .filter(issue -> issue.severity() == dev.zoroaster1x.vlcskin.format.ParseIssue.Severity.ERROR)
                    .limit(8)
                    .forEach(issue -> message.append("  ").append(issue).append('\n'));
            error(message.toString());
            return;
        }
        SkinTheme theme = result.theme();
        session().replace(theme, session().file(), result.issues());
        session().touch();
        if (parent instanceof dev.zoroaster1x.vlcskin.app.panel.XmlPanel panel) {
            panel.markSynced();
        }
        status("Applied XML");
    }
}
