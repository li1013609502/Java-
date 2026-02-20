package com.codex.devenv.ui.panel;

import com.codex.devenv.component.GitComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.GitVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JPanel;

public final class GitPanel extends BaseComponentPanel {
    private final JComboBox<String> installModeCombo = new JComboBox<String>(
            new String[] {"installer", "portable"});
    private final JCheckBox silentInstallBox = new JCheckBox(I18n.t("git.checkbox.silentInstall"), false);
    private final JCheckBox appendPathBox = new JCheckBox(I18n.t("git.checkbox.path"), true);

    public GitPanel(TaskEngine taskEngine, GitComponentActions actions) {
        super(I18n.t("component.git"), taskEngine, new GitVersionProvider(), actions, actions, actions, null);
        installDirField.setText("D:\\DevEnv\\git\\current");
        installModeCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(
                    javax.swing.JList<?> list,
                    Object value,
                    int index,
                    boolean isSelected,
                    boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if ("installer".equals(value)) {
                    setText(I18n.t("git.mode.installer"));
                } else if ("portable".equals(value)) {
                    setText(I18n.t("git.mode.portable"));
                }
                return this;
            }
        });
        installModeCombo.addActionListener(e -> refreshModeState());
        refreshModeState();
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("git.label.mode"), installModeCombo);
        row = addRow(form, gc, row, I18n.t("git.label.silentInstall"), silentInstallBox);
        return addRow(form, gc, row, I18n.t("git.label.path"), appendPathBox);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("installMode", String.valueOf(installModeCombo.getSelectedItem()));
        ctx.put("silentInstall", Boolean.toString(silentInstallBox.isSelected()));
        ctx.put("appendPath", Boolean.toString(appendPathBox.isSelected()));
    }

    private void refreshModeState() {
        boolean installerMode = "installer".equals(installModeCombo.getSelectedItem());
        silentInstallBox.setEnabled(installerMode);
    }
}
