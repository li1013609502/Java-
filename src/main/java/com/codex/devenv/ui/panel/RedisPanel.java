package com.codex.devenv.ui.panel;

import com.codex.devenv.component.RedisDockerActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.RedisDockerVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class RedisPanel extends BaseComponentPanel {
    private final JTextField dataDirField = new JTextField("D:\\DevEnv\\data\\redis");
    private final JTextField portField = new JTextField("6379");

    public RedisPanel(TaskEngine taskEngine, RedisDockerActions actions) {
        super(
                I18n.t("component.redis"),
                taskEngine,
                new RedisDockerVersionProvider(),
                actions,
                actions,
                actions,
                actions);
        installDirField.setText("D:\\DevEnv\\redis");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        row = addRow(form, gc, row, I18n.t("redis.label.dataDir"), createDirectoryInput(dataDirField));
        return addRow(form, gc, row, I18n.t("redis.label.port"), portField);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("dataDir", dataDirField.getText().trim());
        ctx.put("port", portField.getText().trim());
    }
}
