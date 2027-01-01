package dev.zoroaster1x.vlcskin.format;

import dev.zoroaster1x.vlcskin.model.SkinTheme;
import dev.zoroaster1x.vlcskin.model.resource.BitmapResource;
import dev.zoroaster1x.vlcskin.model.resource.BitmapFontResource;
import dev.zoroaster1x.vlcskin.model.resource.FontResource;
import dev.zoroaster1x.vlcskin.model.resource.IniFileResource;
import dev.zoroaster1x.vlcskin.model.resource.Resource;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;

/**
 * Reads and writes VLT theme archives. VLC bundles a theme as a gzipped tar
 * with theme.xml and every referenced asset. Some archives in the wild are
 * plain zip, so both are accepted.
 */
public final class VltCodec {

    public record Contents(String themeXml, String themeEntryName, Map<String, byte[]> assets) {
    }

    private VltCodec() {
    }

    public static Contents read(Path archive) throws IOException {
        byte[] bytes = Files.readAllBytes(archive);
        if (bytes.length > 2 && bytes[0] == 'P' && bytes[1] == 'K') {
            return readZip(bytes);
        }
        return readTarGz(bytes);
    }

    private static Contents readZip(byte[] bytes) throws IOException {
        String themeXml = null;
        String themeEntry = null;
        Map<String, byte[]> assets = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                byte[] data = zip.readAllBytes();
                String name = normalizeEntry(entry.getName());
                if (isThemeXml(name)) {
                    themeXml = new String(data, StandardCharsets.UTF_8);
                    themeEntry = name;
                } else {
                    assets.put(name, data);
                }
            }
        }
        return new Contents(themeXml, themeEntry, assets);
    }

    private static Contents readTarGz(byte[] bytes) throws IOException {
        String themeXml = null;
        String themeEntry = null;
        Map<String, byte[]> assets = new LinkedHashMap<>();
        try (InputStream in = new BufferedInputStream(new java.io.ByteArrayInputStream(bytes));
             TarArchiveInputStream tar = new TarArchiveInputStream(new GZIPInputStream(in))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                byte[] data = tar.readAllBytes();
                String name = normalizeEntry(entry.getName());
                if (isThemeXml(name)) {
                    themeXml = new String(data, StandardCharsets.UTF_8);
                    themeEntry = name;
                } else {
                    assets.put(name, data);
                }
            }
        }
        return new Contents(themeXml, themeEntry, assets);
    }

    private static String normalizeEntry(String name) {
        return name == null ? "" : name.replace('\\', '/');
    }

    private static boolean isThemeXml(String name) {
        String base = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
        return base.equalsIgnoreCase("theme.xml");
    }

    /**
     * Writes a gzipped tar with theme.xml first and every referenced asset.
     */
    public static void write(SkinTheme theme, Path skinFile, Path target) throws IOException {
        Path folder = skinFile == null ? Path.of(".") : skinFile.getParent();
        if (folder == null) {
            folder = Path.of(".");
        }
        String themeXml = SkinWriter.toXml(theme);
        Path targetParent = target.toAbsolutePath().getParent();
        if (targetParent != null) {
            Files.createDirectories(targetParent);
        }
        Path folderRoot = folder.toAbsolutePath().normalize();
        Set<String> written = new LinkedHashSet<>();
        try (OutputStream fileOut = Files.newOutputStream(target);
             BufferedOutputStream buffered = new BufferedOutputStream(fileOut);
             TarArchiveOutputStream tar = new TarArchiveOutputStream(new GZIPOutputStream(buffered))) {
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            writeEntry(tar, "theme.xml", themeXml.getBytes(StandardCharsets.UTF_8));
            for (String relative : referencedFiles(theme)) {
                Path asset = folderRoot.resolve(relative.replace('\\', '/')).normalize();
                if (!asset.startsWith(folderRoot)) {
                    throw new IOException("Asset path is outside the skin folder and cannot be packed: " + relative);
                }
                String entryName = folderRoot.relativize(asset).toString().replace('\\', '/');
                if (entryName.isEmpty() || entryName.startsWith("../") || !written.add(entryName)) {
                    continue;
                }
                if (!Files.isRegularFile(asset)) {
                    continue;
                }
                byte[] data = Files.readAllBytes(asset);
                writeEntry(tar, entryName, data);
            }
        }
    }

    /**
     * Writes a theme archive into memory, for tests and MCP replies.
     */
    public static byte[] toBytes(SkinTheme theme, Path skinFile) throws IOException {
        Path temp = Files.createTempFile("vlcskin-vlt", ".tar.gz");
        try {
            write(theme, skinFile, temp);
            return Files.readAllBytes(temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void writeEntry(TarArchiveOutputStream tar, String name, byte[] data) throws IOException {
        TarArchiveEntry entry = new TarArchiveEntry(name);
        entry.setSize(data.length);
        entry.setModTime(System.currentTimeMillis());
        tar.putArchiveEntry(entry);
        tar.write(data);
        tar.closeArchiveEntry();
    }

    /**
     * Every file a theme references, main skin folder relative.
     */
    public static Set<String> referencedFiles(SkinTheme theme) {
        Set<String> files = new LinkedHashSet<>();
        for (Resource resource : theme.getResources()) {
            switch (resource) {
                case BitmapResource bitmap -> add(files, bitmap.getFile());
                case FontResource font -> add(files, font.getFile());
                case BitmapFontResource font -> add(files, font.getFile());
                case IniFileResource ini -> add(files, ini.getFile());
                default -> {
                }
            }
        }
        theme.getIncludes().forEach(include -> add(files, include.getFile()));
        return files;
    }

    private static void add(Set<String> files, String file) {
        if (file != null && !file.isBlank() && !"none".equals(file)) {
            files.add(file);
        }
    }

    /**
     * Extracts an archive next to itself into a folder, for VLT import. Some
     * gallery entries are a plain zip that bundles further .vlt archives; those
     * are unpacked too, one folder per bundled theme.
     */
    public static Path unpack(Path archive, Path targetFolder) throws IOException {
        Contents contents = read(archive);
        if (contents.themeXml() != null) {
            return extract(contents, targetFolder);
        }
        java.util.List<Map.Entry<String, byte[]>> nested = contents.assets().entrySet().stream()
                .filter(entry -> entry.getKey().toLowerCase(java.util.Locale.ROOT).endsWith(".vlt"))
                .filter(entry -> looksLikeArchive(entry.getValue()))
                .toList();
        if (nested.isEmpty()) {
            Path winamp2 = tryWinamp2(contents, targetFolder);
            if (winamp2 != null) {
                return winamp2;
            }
            throw new IOException("The archive contains no theme.xml");
        }
        Path first = null;
        for (Map.Entry<String, byte[]> entry : nested) {
            Contents inner = readBytes(entry.getValue());
            if (inner.themeXml() == null) {
                continue;
            }
            String base = entry.getKey();
            int slash = base.lastIndexOf('/');
            base = slash >= 0 ? base.substring(slash + 1) : base;
            base = base.substring(0, base.length() - 4);
            Path folder = nested.size() == 1 ? targetFolder : targetFolder.resolve(base);
            Path themeFile = extract(inner, folder);
            if (first == null) {
                first = themeFile;
            }
        }
        if (first == null) {
            Path winamp2 = tryWinamp2(contents, targetFolder);
            if (winamp2 != null) {
                return winamp2;
            }
            throw new IOException("The bundled .vlt files contain no theme.xml");
        }
        return first;
    }

    /**
     * Winamp2 archives carry BMPs and no theme.xml. VLC falls back to its
     * bundled winamp2.xml template against the archive contents; this does the
     * same with a bundled copy of that template.
     */
    private static Path tryWinamp2(Contents contents, Path targetFolder) throws IOException {
        String mainEntry = null;
        for (String name : contents.assets().keySet()) {
            String base = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
            if (base.equalsIgnoreCase("main.bmp")) {
                mainEntry = name;
                break;
            }
        }
        if (mainEntry == null) {
            return null;
        }
        // VLC resolves the whole theme relative to the folder holding main.bmp.
        int slash = mainEntry.lastIndexOf('/');
        String prefix = slash >= 0 ? mainEntry.substring(0, slash + 1) : "";
        String template;
        try (InputStream in = VltCodec.class.getResourceAsStream("winamp2.xml")) {
            if (in == null) {
                throw new IOException("winamp2.xml is missing from the classpath");
            }
            template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return extractWithPrefix(new Contents(template, null, contents.assets()), targetFolder, prefix);
    }

    private static Path extract(Contents contents, Path targetFolder) throws IOException {
        return extractWithPrefix(contents, targetFolder, folderPrefix(contents.themeEntryName()));
    }

    private static Path extractWithPrefix(Contents contents, Path targetFolder, String prefix) throws IOException {
        Files.createDirectories(targetFolder);
        Files.writeString(targetFolder.resolve("theme.xml"), contents.themeXml(), StandardCharsets.UTF_8);
        Path normalizedTarget = targetFolder.toAbsolutePath().normalize();
        for (Map.Entry<String, byte[]> asset : contents.assets().entrySet()) {
            String relative = stripPrefix(normalizeEntry(asset.getKey()), prefix).replace('\\', '/');
            Path file = normalizedTarget.resolve(relative).normalize();
            if (!file.startsWith(normalizedTarget)) {
                throw new IOException("The archive tries to write outside the target folder: " + asset.getKey());
            }
            Files.createDirectories(file.getParent());
            Files.write(file, asset.getValue());
        }
        return targetFolder.resolve("theme.xml");
    }

    /**
     * Many gallery zips keep the whole theme under one folder, for example
     * {@code CoolSkin/theme.xml} and {@code CoolSkin/image.png}. The folder is
     * dropped so the theme lands flat in the target.
     */
    private static String folderPrefix(String themeEntryName) {
        if (themeEntryName == null) {
            return "";
        }
        int slash = themeEntryName.lastIndexOf('/');
        return slash >= 0 ? themeEntryName.substring(0, slash + 1) : "";
    }

    private static String stripPrefix(String name, String prefix) {
        if (!prefix.isEmpty() && name.startsWith(prefix)) {
            return name.substring(prefix.length());
        }
        return name;
    }

    private static boolean looksLikeArchive(byte[] bytes) {
        if (bytes.length > 2 && bytes[0] == 'P' && bytes[1] == 'K') {
            return true;
        }
        return bytes.length > 2 && (bytes[0] & 0xFF) == 0x1F && (bytes[1] & 0xFF) == 0x8B;
    }

    /**
     * Convenience for tests: reads bytes instead of a file.
     */
    public static Contents readBytes(byte[] bytes) throws IOException {
        if (bytes.length > 2 && bytes[0] == 'P' && bytes[1] == 'K') {
            return readZip(bytes);
        }
        return readTarGz(bytes);
    }
}
