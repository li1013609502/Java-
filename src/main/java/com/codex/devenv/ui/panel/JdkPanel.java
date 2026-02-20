package com.codex.devenv.ui.panel;

import com.codex.devenv.component.JdkComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.AdoptiumJdkVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JPanel;

public final class JdkPanel extends BaseComponentPanel {
    private final JCheckBox setJavaHomeBox = new JCheckBox(I18n.t("jdk.checkbox.javaHome"), true);
    private final JCheckBox appendPathBox = new JCheckBox(I18n.t("jdk.checkbox.path"), true);

    public JdkPanel(TaskEngine taskEngine, JdkComponentActions actions) {
        super(I18n.t("component.jdk"), taskEngine, new AdoptiumJdkVersionProvider(), actions, actions, actions, null);
        installDirField.setText("D:\\DevEnv\\jdk\\current");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("jdk.label.env"), setJavaHomeBox);
        return addRow(form, gc, row, I18n.t("jdk.label.path"), appendPathBox);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("setJavaHome", Boolean.toString(setJavaHomeBox.isSelected()));
        ctx.put("appendPath", Boolean.toString(appendPathBox.isSelected()));
    }
}
