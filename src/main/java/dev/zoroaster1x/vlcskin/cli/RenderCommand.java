package dev.zoroaster1x.vlcskin.cli;

import dev.zoroaster1x.vlcskin.edit.EditorSession;
import dev.zoroaster1x.vlcskin.mcp.EditorService;
import dev.zoroaster1x.vlcskin.util.Json;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

/**
 * Render a layout to a PNG and optionally write the geometry JSON.
 */
@Command(name = "render", description = "Render a layout to PNG and print or write its geometry.")
public final class RenderCommand implements Callable<Integer> {

    @Parameters(index = "0", paramLabel = "SKIN", description = "The skin XML file.")
    Path skin;

    @Option(names = {"-w", "--window"}, description = "Window id, defaults to the first.")
    String window;

    @Option(names = {"-l", "--layout"}, description = "Layout id, defaults to the first.")
    String layout;

    @Option(names = {"-z", "--zoom"}, description = "Zoom 1 to 16.", defaultValue = "1")
    int zoom;

    @Option(names = {"-o", "--out"}, description = "PNG output path.", defaultValue = "preview.png")
    Path out;

    @Option(names = "--json", description = "Write the layout description to this JSON file.")
    Path json;

    @Option(names = "--quiet", description = "Do not print the description.")
    boolean quiet;

    @Override
    public Integer call() throws Exception {
        long started = System.nanoTime();
        dev.zoroaster1x.vlcskin.util.Log.debug("opening %s", skin.toAbsolutePath());
        EditorService service = new EditorService(EditorSession.open(skin));
        long parsed = System.nanoTime();
        dev.zoroaster1x.vlcskin.util.Log.debug("parsed in %d ms: %s",
                (parsed - started) / 1_000_000, service.documentInfo().get("name"));
        int level = Math.max(1, Math.min(16, zoom));
        var outcome = service.renderLayout(window, layout, level, null);
        if (outcome.error()) {
            System.err.println(outcome.text());
            return 1;
        }
        long rendered = System.nanoTime();
        if (out.toAbsolutePath().getParent() != null) {
            Files.createDirectories(out.toAbsolutePath().getParent());
        }
        Files.write(out, outcome.png());
        if (json != null) {
            if (json.toAbsolutePath().getParent() != null) {
                Files.createDirectories(json.toAbsolutePath().getParent());
            }
            Files.writeString(json, Json.write(outcome.structured()));
        }
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> geometry = outcome.structured() instanceof java.util.Map<?, ?> map
                ? (java.util.Map<String, Object>) map : java.util.Map.of();
        dev.zoroaster1x.vlcskin.util.Log.debug(
                "rendered %s/%s at zoom %d in %d ms, %d bytes to %s",
                geometry.get("windowId"), geometry.get("layoutId"),
                level, (rendered - parsed) / 1_000_000, outcome.png().length,
                out.toAbsolutePath());
        if (!quiet) {
            System.out.println(outcome.text());
            System.out.println(Json.write(outcome.structured()));
        }
        System.out.println("Wrote " + out);
        return 0;
    }
}
