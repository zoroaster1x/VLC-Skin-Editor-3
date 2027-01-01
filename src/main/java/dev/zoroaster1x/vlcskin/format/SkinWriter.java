package dev.zoroaster1x.vlcskin.format;

import dev.zoroaster1x.vlcskin.model.SkinTheme;
import dev.zoroaster1x.vlcskin.util.XmlWriter;

/**
 * Serializes a theme to skin XML text.
 */
public final class SkinWriter {

    public static final String DOCTYPE =
            "<!DOCTYPE Theme PUBLIC \"-//VideoLAN//DTD VLC Skins V2.0//EN\" \"skin.dtd\">";
    public static final String INDENT = "  ";

    private SkinWriter() {
    }

    public static String toXml(SkinTheme theme) {
        XmlWriter writer = new XmlWriter(INDENT);
        ThemeWriter.write(theme, writer);
        StringBuilder out = new StringBuilder();
        for (String comment : theme.getLeadingComments()) {
            out.append(comment).append('\n');
        }
        out.append(DOCTYPE).append('\n').append(writer.toXml()).append('\n');
        return out.toString();
    }
}
