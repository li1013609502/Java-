package com.codex.devenv.ui.panel;

import com.codex.devenv.component.NginxComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.NginxVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class NginxPanel extends BaseComponentPanel {
    private final JTextField portField = new JTextField("80");
    private final JCheckBox appendPathBox = new JCheckBox(I18n.t("nginx.checkbox.path"), false);
    private final JCheckBox generateConfBox = new JCheckBox(I18n.t("nginx.checkbox.generateConf"), true);

    public NginxPanel(TaskEngine taskEngine, NginxComponentActions actions) {
        super(I18n.t("component.nginx"), taskEngine, new NginxVersionProvider(), actions, actions, actions, actions);
        installDirField.setText("D:\\DevEnv\\nginx\\current");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("nginx.label.port"), portField);
        row = addRow(form, gc, row, I18n.t("nginx.label.path"), appendPathBox);
        return addRow(form, gc, row, I18n.t("nginx.label.generateConf"), generateConfBox);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("port", portField.getText().trim());
        ctx.put("appendPath", Boolean.toString(appendPathBox.isSelected()));
        ctx.put("generateConf", Boolean.toString(generateConfBox.isSelected()));
    }
}
