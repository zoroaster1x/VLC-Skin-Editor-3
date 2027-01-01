package dev.zoroaster1x.vlcskin.app.dialog;

import dev.zoroaster1x.vlcskin.app.docs.DocumentationPanel;
import dev.zoroaster1x.vlcskin.app.i18n.Messages;
import java.awt.Window;
import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/**
 * The bundled documentation in its own window: searchable topics, rendered
 * markdown, images and links.
 */
public final class DocumentationDialog extends JDialog {

    private static DocumentationDialog openViewer;
    private final DocumentationPanel panel = new DocumentationPanel();

    public DocumentationDialog(Window owner) {
        super(owner, Messages.get("APP_DOCS_TITLE", "Documentation"), java.awt.Dialog.ModalityType.MODELESS);
        setSize(1180, 780);
        setLocationRelativeTo(owner);
        setContentPane(panel);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (openViewer == DocumentationDialog.this) {
                    openViewer = null;
                }
            }
        });
    }

    /**
     * Opens the viewer on a topic; used by every built-in help button.
     */
    public static void openTopic(java.awt.Component parent, String topicId) {
        DocumentationDialog dialog = openViewer;
        if (dialog == null || !dialog.isDisplayable()) {
            Window owner = parent instanceof Window window ? window
                    : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
            dialog = new DocumentationDialog(owner);
            openViewer = dialog;
        }
        if (topicId != null && !topicId.isBlank()) {
            dialog.panel().selectTopic(topicId);
        }
        dialog.setVisible(true);
        dialog.toFront();
    }

    public DocumentationPanel panel() {
        return panel;
    }
}
