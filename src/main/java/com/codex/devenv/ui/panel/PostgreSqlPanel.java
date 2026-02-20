package com.codex.devenv.ui.panel;

import com.codex.devenv.component.PostgreSqlComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.PostgreSqlVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

public final class PostgreSqlPanel extends BaseComponentPanel {
    private final JTextField dataDirField = new JTextField("D:\\DevEnv\\data\\postgres");
    private final JTextField portField = new JTextField("5432");
    private final JTextField userField = new JTextField("postgres");
    private final JPasswordField passwordField = new JPasswordField();
    private final JTextField serviceNameField = new JTextField("PostgreSQL");

    public PostgreSqlPanel(TaskEngine taskEngine, PostgreSqlComponentActions actions) {
        super(I18n.t("component.pg"), taskEngine, new PostgreSqlVersionProvider(), actions, actions, actions, actions);
        installDirField.setText("D:\\DevEnv\\pgsql\\current");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("pg.label.dataDir"), createDirectoryInput(dataDirField));
        row = addRow(form, gc, row, I18n.t("pg.label.port"), portField);
        row = addRow(form, gc, row, I18n.t("pg.label.user"), userField);
        row = addRow(form, gc, row, I18n.t("pg.label.password"), passwordField);
        return addRow(form, gc, row, I18n.t("pg.label.serviceName"), serviceNameField);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("dataDir", dataDirField.getText().trim());
        ctx.put("port", portField.getText().trim());
        ctx.put("pgUser", userField.getText().trim());
        ctx.put("pgPassword", new String(passwordField.getPassword()));
        ctx.put("serviceName", serviceNameField.getText().trim());
        ctx.put("appendPath", "true");
    }
}
