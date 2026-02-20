package com.codex.devenv.ui.panel;

import com.codex.devenv.i18n.I18n;
import java.awt.BorderLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

public final class PlaceholderPanel extends JPanel {
    public PlaceholderPanel(String title) {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        add(new JLabel(I18n.t("placeholder.text", title), SwingConstants.CENTER), BorderLayout.CENTER);
    }
}
