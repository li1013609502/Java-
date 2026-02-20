package com.codex.devenv.ui.panel;

import com.codex.devenv.component.MySqlComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.MySqlVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

public final class MySqlPanel extends BaseComponentPanel {
    private final JTextField dataDirField = new JTextField("D:\\DevEnv\\data\\mysql");
    private final JTextField portField = new JTextField("3306");
    private final JPasswordField passwordField = new JPasswordField();
    private final JCheckBox registerServiceBox = new JCheckBox(I18n.t("mysql.checkbox.registerService"), true);
    private final JTextField serviceNameField = new JTextField("MySQL80");
    private final JCheckBox appendPathBox = new JCheckBox(I18n.t("mysql.checkbox.path"), true);

    public MySqlPanel(TaskEngine taskEngine, MySqlComponentActions actions) {
        super(I18n.t("component.mysql"), taskEngine, new MySqlVersionProvider(), actions, actions, actions, actions);
        installDirField.setText("D:\\DevEnv\\mysql\\current");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("mysql.label.dataDir"), createDirectoryInput(dataDirField));
        row = addRow(form, gc, row, I18n.t("mysql.label.port"), portField);
        row = addRow(form, gc, row, I18n.t("mysql.label.rootPassword"), passwordField);
        row = addRow(form, gc, row, I18n.t("mysql.label.registerService"), registerServiceBox);
        row = addRow(form, gc, row, I18n.t("mysql.label.serviceName"), serviceNameField);
        return addRow(form, gc, row, I18n.t("mysql.label.path"), appendPathBox);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("dataDir", dataDirField.getText().trim());
        ctx.put("port", portField.getText().trim());
        ctx.put("rootPassword", new String(passwordField.getPassword()));
        ctx.put("registerService", Boolean.toString(registerServiceBox.isSelected()));
        ctx.put("serviceName", serviceNameField.getText().trim());
        ctx.put("appendPath", Boolean.toString(appendPathBox.isSelected()));
    }
}
