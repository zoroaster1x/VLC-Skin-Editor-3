package dev.zoroaster1x.vlcskin.app.dialog;

import dev.zoroaster1x.vlcskin.Version;
import dev.zoroaster1x.vlcskin.app.i18n.Messages;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URI;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * About box with the honest version and ecosystem notes.
 */
public final class AboutDialog extends JDialog {

    private static final String WEBSITE = "https://github.com/zoroaster1x/VLC-Skin-Editor-3";
    private static final String MONERO =
            "8BdxmQSniku4dBJXWPXeXvgjztmj5nmvWQqeCrVvCtYciusbAyo4rqrGCefTfQ4gGaVZmLN7VgLiYUYyBdYFEwHn1UWPjWs";

    public AboutDialog() {
        super((java.awt.Frame) null,
                Messages.get("ABOUT_TITLE", "About VLC Skin Studio").replace("%v", Version.VERSION), true);
        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setBorder(BorderFactory.createEmptyBorder(16, 18, 12, 18));
        JLabel title = new JLabel(Version.NAME + " " + Version.VERSION);
        title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD,
                title.getFont().getSize2D() + 5f));
        javax.swing.JTextPane body = new javax.swing.JTextPane();
        body.setContentType("text/html");
        body.setText("""
                <html><body style='font-family:sans-serif;font-size:12px;margin:0'>\
                A modern editor for VLC skins2 themes.<br><br>\
                Original VLC Skin Editor: Copyright 2007-2011 Daniel Dreibrodt.<br>\
                This project: Copyright (C) 2026 Zoroaster1x and contributors.<br>\
                GPL-3.0-or-later, derivative of the original VLC Skin Editor 0.8.6 \
                (GPL-2.0-or-later). Attribution terms under GPLv3 section 7(b), see \
                NOTICE.md in the project root.<br><br>\
                Desktop UI with dockable panels, a terminal UI, a CLI and an MCP server.<br>\
                Built with Java 25, FlatLaf, ModernDocking and the official MCP Java SDK.<br>\
                Skin format: VLC skins2 V2.0.<br><br>\
                <b>Developers</b><br>\
                Zoroaster1x, maintainer and project owner.<br>\
                Made with love by a Kurdish developer.<br><br>\
                <b>Support</b><br>\
                Monero (XMR): <a href="%s#funding">donate</a><br>\
                <span style='font-family:monospace;font-size:11px'>%s</span><br><br>\
                Website: <a href="%s">github.com/zoroaster1x/VLC-Skin-Editor-3</a><br>\
                Releases: <a href="%s/releases">updates and patch notes</a> &middot; \
                Issues: <a href="%s/issues">report a bug</a><br>\
                Documentation: the Help menu, or F1\
                </body></html>\
                """.formatted(WEBSITE, MONERO.substring(0, 48) + "<br>" + MONERO.substring(48),
                WEBSITE, WEBSITE, WEBSITE));
        body.setEditable(false);
        body.setOpaque(false);
        body.setBorder(null);
        body.addHyperlinkListener(event -> {
            if (event.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) {
                browse(event.getDescription());
            }
        });
        javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(body,
                javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getViewport().setPreferredSize(new java.awt.Dimension(480, 240));
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        footer.add(close);
        content.add(title, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(footer, BorderLayout.SOUTH);
        setContentPane(content);
        pack();
        setMinimumSize(new java.awt.Dimension(520, 340));
        setLocationRelativeTo(null);
        body.setCaretPosition(0);
        scroll.getVerticalScrollBar().setValue(0);
        javax.swing.SwingUtilities.invokeLater(() -> {
            body.setCaretPosition(0);
            scroll.getVerticalScrollBar().setValue(0);
        });
        getRootPane().getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(javax.swing.KeyStroke.getKeyStroke("ESCAPE"), "close");
        getRootPane().getActionMap().put("close", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                dispose();
            }
        });
    }

    private static void browse(String url) {
        try {
            Desktop.getDesktop().browse(URI.create(url));
        } catch (Exception ex) {
            // Opening the browser is best effort.
        }
    }
}
