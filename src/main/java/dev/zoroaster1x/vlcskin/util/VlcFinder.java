package dev.zoroaster1x.vlcskin.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Finds VLC and starts it on a skin. Handles native installs and the Flatpak
 * build, whose sandbox keeps its own VLC data folder under
 * ~/.var/app/org.videolan.VLC. A theme is shipped as a .vlt in the skins2
 * folder, which VLC's skin chooser expects.
 */
public final class VlcFinder {

    public static final String FLATPAK_ID = "org.videolan.VLC";

    private VlcFinder() {
    }

    /**
     * A native VLC binary, empty when only the Flatpak build is installed.
     */
    public static Optional<Path> find() {
        List<Path> candidates = new ArrayList<>();
        if (Platform.isWindows()) {
            String programFiles = System.getenv("ProgramFiles");
            if (programFiles != null) {
                candidates.add(Path.of(programFiles, "VideoLAN", "VLC", "vlc.exe"));
            }
            String programFilesX86 = System.getenv("ProgramFiles(x86)");
            if (programFilesX86 != null) {
                candidates.add(Path.of(programFilesX86, "VideoLAN", "VLC", "vlc.exe"));
            }
        } else if (Platform.isMac()) {
            candidates.add(Path.of("/Applications/VLC.app/Contents/MacOS/VLC"));
            candidates.add(Path.of(System.getProperty("user.home"), "Applications/VLC.app/Contents/MacOS/VLC"));
        } else {
            candidates.add(Path.of("/usr/bin/vlc"));
            candidates.add(Path.of("/usr/local/bin/vlc"));
            candidates.add(Path.of(System.getProperty("user.home"), ".local/bin/vlc"));
        }
        for (Path candidate : candidates) {
            if (Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
        }
        return onPath();
    }

    /**
     * True when the Flatpak VLC application is installed.
     */
    public static boolean isFlatpak() {
        if (find().isPresent()) {
            return false;
        }
        Optional<Path> flatpak = onPathNamed("flatpak");
        if (flatpak.isEmpty()) {
            return false;
        }
        try {
            Process process = new ProcessBuilder(flatpak.get().toString(), "info", FLATPAK_ID)
                    .redirectErrorStream(true).start();
            process.getInputStream().readAllBytes();
            return process.waitFor() == 0;
        } catch (IOException | InterruptedException ex) {
            return false;
        }
    }

    /**
     * The folder VLC reads skins from, native or Flatpak.
     */
    public static Path skinsFolder() {
        Path home = Path.of(System.getProperty("user.home"));
        if (Platform.isWindows()) {
            String appData = System.getenv("APPDATA");
            Path base = appData != null && !appData.isBlank()
                    ? Path.of(appData)
                    : home.resolve("AppData").resolve("Roaming");
            return base.resolve("vlc").resolve("skins2");
        }
        if (Platform.isMac()) {
            return home.resolve("Library/Application Support/org.videolan.vlc/skins2");
        }
        if (isFlatpak()) {
            return home.resolve(".var/app/" + FLATPAK_ID + "/data/vlc/skins2");
        }
        return home.resolve(".local/share/vlc/skins2");
    }

    /**
     * Copies a theme archive into VLC's skins folder, creating it if needed.
     */
    public static Path install(Path archive) throws IOException {
        Path folder = skinsFolder();
        Files.createDirectories(folder);
        Path target = folder.resolve(archive.getFileName());
        Files.copy(archive, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /**
     * Writes the current theme as a stable preview archive in VLC's skins
     * folder, replacing the previous one instead of leaving a random file per
     * launch.
     */
    public static Path installTheme(dev.zoroaster1x.vlcskin.model.SkinTheme theme, Path skinFile) throws IOException {
        Path folder = skinsFolder();
        Files.createDirectories(folder);
        Path target = folder.resolve(previewArchiveName(skinFile));
        Path temp = Files.createTempFile(folder, "vlc-skin-", ".part");
        try {
            dev.zoroaster1x.vlcskin.format.VltCodec.write(theme, skinFile, temp);
            try {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return target;
    }

    /**
     * The archive name used for a test launch: readable, safe and stable so a
     * second test replaces the first instead of filling the skins chooser.
     */
    static String previewArchiveName(Path skinFile) {
        String name = skinFile == null || skinFile.getFileName() == null
                ? "" : skinFile.getFileName().toString().replaceAll("(?i)\\.(xml|vlt)$", "");
        if (name.isBlank() || name.equalsIgnoreCase("theme")) {
            Path parent = skinFile == null ? null : skinFile.toAbsolutePath().getParent();
            if (parent != null && parent.getFileName() != null) {
                name = parent.getFileName().toString();
            }
        }
        name = name.replaceAll("[^A-Za-z0-9._-]+", "_");
        if (name.isBlank()) {
            name = "theme";
        }
        if (name.length() > 40) {
            name = name.substring(0, 40);
        }
        return name + "-studio-preview.vlt";
    }

    /**
     * Starts VLC on an installed theme archive. For a Flatpak VLC the host
     * archive path is already what the sandbox sees, because the app data
     * directory is mounted at the same location.
     */
    public static void launch(Path installedArchive) throws IOException {
        ProcessBuilder builder;
        Optional<Path> nativeVlc = find();
        if (nativeVlc.isPresent()) {
            builder = new ProcessBuilder(nativeVlc.get().toString(), "--no-one-instance", "-I", "skins2",
                    "--skins2-last=" + installedArchive.toAbsolutePath());
        } else {
            Optional<Path> flatpak = onPathNamed("flatpak");
            if (flatpak.isEmpty()) {
                throw new IOException("VLC was not found");
            }
            builder = new ProcessBuilder(flatpak.get().toString(), "run", FLATPAK_ID,
                    "--no-one-instance", "-I", "skins2",
                    "--skins2-last=" + installedArchive.toAbsolutePath());
        }
        if (Platform.isLinux()) {
            builder.environment().put("QT_QPA_PLATFORM", "xcb");
        }
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.start();
    }

    /**
     * The exact command a user could paste when launching fails.
     */
    public static String describeLaunch(Path installedArchive) {
        if (find().isPresent()) {
            return "vlc -I skins2 --skins2-last=" + installedArchive.toAbsolutePath();
        }
        return "flatpak run " + FLATPAK_ID + " --no-one-instance -I skins2 --skins2-last="
                + installedArchive.toAbsolutePath();
    }

    private static Optional<Path> onPath() {
        return onPathNamed(Platform.isWindows() ? "vlc.exe" : "vlc");
    }

    private static Optional<Path> onPathNamed(String name) {
        String path = System.getenv("PATH");
        if (path == null) {
            return Optional.empty();
        }
        for (String entry : path.split(java.io.File.pathSeparator)) {
            Path candidate = Path.of(entry, name);
            if (Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }
}
