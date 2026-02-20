package com.codex.devenv;

import com.codex.devenv.core.ProxySettings;
import com.codex.devenv.ui.MainFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class App {
    private App() {
    }

    public static void main(String[] args) {
        ProxySettings.reloadAndApply();
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Keep default look and feel when system LAF fails.
            }
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
