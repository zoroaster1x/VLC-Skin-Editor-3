package dev.zoroaster1x.vlcskin.app.dialog;

import dev.zoroaster1x.vlcskin.app.Studio;
import dev.zoroaster1x.vlcskin.app.i18n.Messages;
import dev.zoroaster1x.vlcskin.app.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import net.miginfocom.swing.MigLayout;

/**
 * Preferences: theme, language, interface scale, checkerboard, toolbar and the
 * keyboard shortcuts.
 */
public final class PreferencesDialog extends JDialog {

    public PreferencesDialog(Studio studio) {
        this(studio, null, null);
    }

    public PreferencesDialog(Studio studio, Consumer<Boolean> toolbarToggle) {
        this(studio, toolbarToggle, null);
    }

    public PreferencesDialog(Studio studio, Consumer<Boolean> toolbarToggle, Runnable keymapChanged) {
        super((java.awt.Frame) null, Messages.get("MENU_EDIT_PREFS", "Preferences"), true);
        JPanel content = new JPanel(new MigLayout("insets 16, fillx, wrap 2",
                "[right,pref!]12[grow,fill]", ""));
        content.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        JComboBox<String> themeBox = new JComboBox<>();
        for (ThemeManager.Theme theme : ThemeManager.themes().values()) {
            themeBox.addItem(theme.label());
        }
        themeBox.setSelectedItem(ThemeManager.byId(studio.settings().getTheme()).label());

        JComboBox<Messages.Language> languageBox = new JComboBox<>();
        for (Messages.Language language : Messages.available()) {
            languageBox.addItem(language);
        }
        for (int i = 0; i < languageBox.getItemCount(); i++) {
            if (languageBox.getItemAt(i).code().equals(studio.settings().getLanguage())) {
                languageBox.setSelectedIndex(i);
            }
        }

        JComboBox<String> backgroundBox = new JComboBox<>(new String[] {
                Messages.get("APP_PREFS_CANVAS_THEME", "Follow the theme"),
                Messages.get("APP_PREFS_CANVAS_LIGHT", "Light"),
                Messages.get("APP_PREFS_CANVAS_DARK", "Dark")});
        backgroundBox.setSelectedIndex(switch (studio.settings().getCanvasBackground()) {
            case "light" -> 1;
            case "dark" -> 2;
            default -> 0;
        });

        JCheckBox checkerboard = new JCheckBox(Messages.get("APP_PREFS_CHECKERBOARD", "Checkerboard behind the preview"),
                studio.settings().isCheckerboard());
        JCheckBox showToolbar = new JCheckBox(Messages.get("WIN_PREFS_TBAR_L", "Show the toolbar"),
                studio.settings().isShowToolbar());
        JCheckBox mcpEnabled = new JCheckBox(Messages.get("APP_PREFS_MCP_ENABLE",
                "Enable the MCP server"), studio.settings().isMcpEnabled());
        JCheckBox showToolCalls = new JCheckBox(Messages.get("APP_PREFS_MCP_SHOW",
                "Show tool calls in the status bar"), studio.settings().isShowToolCalls());
        JTextField mcpCommand = new JTextField(mcpCommand());
        mcpCommand.setEditable(false);
        mcpCommand.setColumns(22);
        mcpCommand.setCaretPosition(0);
        mcpCommand.setToolTipText(mcpCommand.getText());
        JLabel mcpStatus = new JLabel(mcpStatusText());
        JButton copyCommand = new JButton(Messages.get("APP_PREFS_MCP_COPY", "Copy command"));
        copyCommand.addActionListener(e -> {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                    new java.awt.datatransfer.StringSelection(mcpCommand.getText()), null);
            studio.status(Messages.get("APP_PREFS_MCP_COPIED", "MCP command copied"));
        });
        JButton refreshStatus = new JButton(Messages.get("APP_PREFS_MCP_REFRESH", "Refresh status"));
        refreshStatus.addActionListener(e -> mcpStatus.setText(mcpStatusText()));
        JSpinner fontScale = new JSpinner(new javax.swing.SpinnerNumberModel(
                studio.settings().getFontScale(), 75, 200, 25));
        JButton keys = new JButton(Messages.get("APP_PREFS_KEYS_BUTTON", "Keyboard shortcuts..."));

        content.add(new JLabel(Messages.get("WIN_PREFS_LAF_L", "Look and feel")));
        content.add(themeBox, "w 260!");
        content.add(new JLabel(Messages.get("WIN_PREFS_LANG_L", "Language")));
        content.add(languageBox, "w 260!");
        content.add(new JLabel(Messages.get("APP_PREFS_FONT_SCALE", "Interface size")));
        content.add(fontScale, "w 96!");
        content.add(new JLabel(Messages.get("APP_PREFS_KEYS", "Keys")));
        content.add(keys, "w 220!");
        content.add(new JLabel(Messages.get("APP_PREFS_CANVAS_BG", "Canvas background")));
        content.add(backgroundBox, "w 260!");
        content.add(checkerboard, "span 2, alignx left, gapleft 0");
        content.add(showToolbar, "span 2, alignx left, gapleft 0, gaptop 2");

        JLabel mcpTitle = new JLabel(Messages.get("APP_PREFS_MCP_TITLE", "AI and MCP"));
        mcpTitle.setFont(mcpTitle.getFont().deriveFont(java.awt.Font.BOLD));
        content.add(mcpTitle, "span 2, alignx left, gapleft 0, gaptop 12");
        content.add(mcpEnabled, "span 2, alignx left, gapleft 0, gaptop 4");
        content.add(showToolCalls, "span 2, alignx left, gapleft 0");

        JPanel commandRow = new JPanel(new BorderLayout(6, 0));
        commandRow.add(mcpCommand, BorderLayout.CENTER);
        JPanel commandButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        commandButtons.add(copyCommand);
        commandButtons.add(refreshStatus);
        commandRow.add(commandButtons, BorderLayout.EAST);
        content.add(new JLabel(Messages.get("APP_PREFS_MCP_COMMAND", "Command")));
        content.add(commandRow, "growx");
        content.add(mcpStatus, "span 2, alignx left, gapleft 0");
        JTextArea mcpNote = note(Messages.get("APP_PREFS_MCP_NOTE",
                "<html><span>The server edits a skin file; this window does not share its session, so save "
                        + "here before the AI reads and open the file again after it writes. Its activity is "
                        + "logged with timestamps in the MCP panel and in the cache mcp.log.</span></html>"));
        content.add(mcpNote, "span 2, growx, gapleft 0, gaptop 4");
        JTextArea footerNote = note(Messages.get("APP_PREFS_NOTE",
                "<html><span>Interface size scales every panel and dialog without a restart.</span></html>"));
        content.add(footerNote, "span 2, growx, gapleft 0");
        content.add(new JLabel(" "), "span 2, height 4!");

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton cancel = new JButton(Messages.get("BUTTON_CANCEL", "Cancel"));
        cancel.addActionListener(e -> dispose());
        keys.addActionListener(e -> {
            KeymapDialog dialog = new KeymapDialog(studio);
            dialog.setVisible(true);
            if (dialog.saved()) {
                studio.settings().getKeys().clear();
                studio.settings().getKeys().putAll(dialog.keys());
                studio.saveSettings();
                if (keymapChanged != null) {
                    keymapChanged.run();
                }
            }
        });
        JButton ok = new JButton(Messages.get("BUTTON_OK", "OK"));
        ok.addActionListener(e -> {
            ThemeManager.Theme theme = ThemeManager.themes().get(studio.settings().getTheme());
            String selectedThemeId = theme == null ? "dark" : theme.id();
            for (ThemeManager.Theme candidate : ThemeManager.themes().values()) {
                if (candidate.label().equals(themeBox.getSelectedItem())) {
                    selectedThemeId = candidate.id();
                }
            }
            studio.applyTheme(selectedThemeId);
            Messages.Language language = (Messages.Language) languageBox.getSelectedItem();
            if (language != null) {
                Messages.setLanguage(language.code());
                studio.settings().setLanguage(language.code());
            }
            studio.settings().setCanvasBackground(switch (backgroundBox.getSelectedIndex()) {
                case 1 -> "light";
                case 2 -> "dark";
                default -> "theme";
            });
            studio.applyFontScale((Integer) fontScale.getValue());
            studio.settings().setCheckerboard(checkerboard.isSelected());
            studio.settings().setShowToolbar(showToolbar.isSelected());
            studio.settings().setMcpEnabled(mcpEnabled.isSelected());
            studio.settings().setShowToolCalls(showToolCalls.isSelected());
            if (toolbarToggle != null) {
                toolbarToggle.accept(showToolbar.isSelected());
            }
            studio.saveSettings();
            studio.session().fireChanged();
            studio.status(Messages.get("APP_PREFS_SAVED", "Preferences saved"));
            dispose();
        });
        footer.add(cancel);
        footer.add(ok);
        content.add(footer, "span 2, growx, gaptop 10");

        setContentPane(content);
        pack();
        setLocationRelativeTo(null);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });
    }

    private static JTextArea note(String text) {
        WrapNote area = new WrapNote(text.replaceAll("<[^>]+>", ""));
        return area;
    }

    /**
     * A note that wraps with the dialog width so the dialog stays a sensible
     * width instead of stretching to the longest sentence.
     */
    private static final class WrapNote extends JTextArea implements javax.swing.Scrollable {
        WrapNote(String text) {
            super(text);
            setEditable(false);
            setFocusable(false);
            setOpaque(false);
            setBorder(null);
            setLineWrap(true);
            setWrapStyleWord(true);
            setColumns(58);
            setRows(1);
            setFont(javax.swing.UIManager.getFont("Label.font"));
            setForeground(javax.swing.UIManager.getColor("Label.disabledForeground"));
        }

        @Override
        public Dimension getPreferredSize() {
            int width = getWidth();
            if (width <= 0) {
                width = getParent() == null ? 460 : Math.max(240, getParent().getWidth() - 32);
            }
            setSize(width, Integer.MAX_VALUE);
            Dimension size = super.getPreferredSize();
            return new Dimension(width, Math.max(size.height, getFontMetrics(getFont()).getHeight()));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle visible, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle visible, int orientation, int direction) {
            return 64;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * The command an MCP client should run. The jar that is running is the
     * honest answer; the classes directory case (tests and IDE runs) has no
     * stable command, so the released name is shown instead.
     */
    private static String mcpCommand() {
        try {
            java.nio.file.Path location = java.nio.file.Path.of(PreferencesDialog.class
                    .getProtectionDomain().getCodeSource().getLocation().toURI());
            if (java.nio.file.Files.isDirectory(location)) {
                return "java -jar vlc-skin-studio.jar mcp";
            }
            return "java -jar " + location + " mcp";
        } catch (Exception ex) {
            return "java -jar vlc-skin-studio.jar mcp";
        }
    }

    /**
     * Whether a server is running, how many calls it made and what it did last.
     */
    private static String mcpStatusText() {
        java.util.Map<String, Object> status = dev.zoroaster1x.vlcskin.mcp.McpLog.readStatus();
        if (status.isEmpty()) {
            return Messages.get("APP_PREFS_MCP_NEVER", "MCP server: no run recorded yet");
        }
        long calls = status.get("calls") instanceof Number number ? number.longValue() : 0;
        String tool = String.valueOf(status.getOrDefault("lastTool", ""));
        long last = status.get("lastCallAt") instanceof Number number ? number.longValue() : 0;
        String when = last == 0 ? Messages.get("APP_PREFS_MCP_NEVER_CALLED", "never")
                : Math.max(0, (System.currentTimeMillis() - last) / 1000) + "s ago";
        return Messages.format("APP_PREFS_MCP_STATUS", "MCP server: %s, %s call(s), last: %s %s",
                dev.zoroaster1x.vlcskin.mcp.McpLog.isRunning() ? "running" : "not running",
                calls, tool.isBlank() ? "-" : tool, when);
    }
}
