package dev.zoroaster1x.vlcskin.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The stable preview archive name used for Test in VLC. */
class VlcFinderTest {

    @Test
    void previewNameIsStableSafeAndReadable() {
        assertThat(VlcFinder.previewArchiveName(Path.of("/themes/velocity/theme.xml")))
                .isEqualTo("velocity-studio-preview.vlt");
        assertThat(VlcFinder.previewArchiveName(Path.of("/themes/a.xml")))
                .isEqualTo("a-studio-preview.vlt");
        assertThat(VlcFinder.previewArchiveName(Path.of("/themes/ui.xml")))
                .isEqualTo("ui-studio-preview.vlt");
        assertThat(VlcFinder.previewArchiveName(Path.of("/themes/My Theme!.xml")))
                .isEqualTo("My_Theme_-studio-preview.vlt");
        assertThat(VlcFinder.previewArchiveName(Path.of("/themes/theme.xml")))
                .isEqualTo("themes-studio-preview.vlt");
    }
}
