package com.codex.devenv.ui.panel;

import com.codex.devenv.component.PythonComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.PythonVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class PythonPanel extends BaseComponentPanel {
    private final JCheckBox silentInstallBox = new JCheckBox(I18n.t("python.checkbox.silentInstall"), false);
    private final JCheckBox pipMirrorEnabledBox = new JCheckBox(I18n.t("python.checkbox.pipMirror"), true);
    private final JTextField pipMirrorUrlField = new JTextField("https://pypi.tuna.tsinghua.edu.cn/simple");

    public PythonPanel(TaskEngine taskEngine, PythonComponentActions actions) {
        super(I18n.t("component.python"), taskEngine, new PythonVersionProvider(), actions, actions, actions, null);
        installDirField.setText("D:\\DevEnv\\python\\current");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("python.label.installOption"), silentInstallBox);
        row = addRow(form, gc, row, I18n.t("python.label.pipMirror"), pipMirrorEnabledBox);
        return addRow(form, gc, row, I18n.t("python.label.pipMirrorUrl"), pipMirrorUrlField);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("silentInstall", Boolean.toString(silentInstallBox.isSelected()));
        ctx.put("pipMirrorEnabled", Boolean.toString(pipMirrorEnabledBox.isSelected()));
        ctx.put("pipMirrorUrl", pipMirrorUrlField.getText().trim());
    }
}
