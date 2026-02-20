package com.codex.devenv.ui.panel;

import com.codex.devenv.component.DockerDesktopActions;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.provider.DockerDesktopVersionProvider;
import java.awt.GridBagConstraints;
import javax.swing.JCheckBox;
import javax.swing.JPanel;

public final class DockerDesktopPanel extends BaseComponentPanel {
    private final JCheckBox silentInstallBox = new JCheckBox(I18n.t("docker.checkbox.silentInstall"), false);

    public DockerDesktopPanel(TaskEngine taskEngine, DockerDesktopActions actions) {
        super(
                I18n.t("component.dockerDesktop"),
                taskEngine,
                new DockerDesktopVersionProvider(),
                actions,
                actions,
                actions,
                null);
        installDirField.setText("D:\\DevEnv\\docker-desktop");
        initializePanel();
    }

    @Override
    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        return addRow(form, gc, row, I18n.t("docker.label.installOption"), silentInstallBox);
    }

    @Override
    protected void appendContext(TaskContext ctx) {
        ctx.put("silentInstall", Boolean.toString(silentInstallBox.isSelected()));
    }
}
