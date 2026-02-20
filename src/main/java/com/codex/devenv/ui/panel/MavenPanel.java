package com.codex.devenv.ui.panel;

import com.codex.devenv.component.MavenComponentActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.ApacheMavenVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class MavenPanel extends BaseComponentPanel {
    private final JTextField localRepoField = new JTextField("D:\\DevEnv\\m2repo");
    private final JTextField mirrorUrlField = new JTextField("https://maven.aliyun.com/repository/public");
    private final JCheckBox setMavenHomeBox = new JCheckBox(I18n.t("maven.checkbox.mavenHome"), true);
    private final JCheckBox appendPathBox = new JCheckBox(I18n.t("maven.checkbox.path"), true);

    public MavenPanel(TaskEngine taskEngine, MavenComponentActions actions) {
        super(I18n.t("component.maven"), taskEngine, new ApacheMavenVersionProvider(), actions, actions, actions, null);
        installDirField.setText("D:\\DevEnv\\maven\\current");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("maven.label.localRepo"), createDirectoryInput(localRepoField));
        row = addRow(form, gc, row, I18n.t("maven.label.mirrorUrl"), mirrorUrlField);
        row = addRow(form, gc, row, I18n.t("maven.label.env"), setMavenHomeBox);
        return addRow(form, gc, row, I18n.t("maven.label.path"), appendPathBox);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("localRepo", localRepoField.getText().trim());
        ctx.put("mirrorUrl", mirrorUrlField.getText().trim());
        ctx.put("setMavenHome", Boolean.toString(setMavenHomeBox.isSelected()));
        ctx.put("appendPath", Boolean.toString(appendPathBox.isSelected()));
    }
}
