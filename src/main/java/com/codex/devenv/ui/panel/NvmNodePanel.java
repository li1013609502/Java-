package com.codex.devenv.ui.panel;

import com.codex.devenv.component.NvmNodeManager;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.provider.NodeJsVersionProvider;
import com.codex.devenv.provider.NvmWindowsVersionProvider;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class NvmNodePanel extends JPanel {
    private final TaskEngine taskEngine;
    private final NvmNodeManager manager;
    private final NvmWindowsVersionProvider nvmProvider = new NvmWindowsVersionProvider();
    private final NodeJsVersionProvider nodeProvider = new NodeJsVersionProvider();

    private final JComboBox<VersionItem> nvmVersionCombo = new JComboBox<VersionItem>();
    private final JTextField nvmHomeField = new JTextField("C:\\nvm");
    private final JTextField nvmLinkField = new JTextField("C:\\Program Files\\nodejs");
    private final JCheckBox silentInstallBox = new JCheckBox(I18n.t("nvm.checkbox.silentInstall"), false);
    private final JComboBox<VersionItem> nodeVersionCombo = new JComboBox<VersionItem>();

    public NvmNodePanel(TaskEngine taskEngine, NvmNodeManager manager) {
        this.taskEngine = taskEngine;
        this.manager = manager;
        initUI();
    }

    public void onPanelActivated() {
        if (nvmVersionCombo.getItemCount() == 0) {
            refreshNvmVersions();
        }
        if (nodeVersionCombo.getItemCount() == 0) {
            refreshNodeVersions();
        }
    }

    private void initUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        nodeVersionCombo.setEditable(true);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 6, 6, 6);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        row = addRow(form, gc, row, I18n.t("nvm.label.nvmVersion"), nvmVersionCombo);
        row = addRow(form, gc, row, I18n.t("nvm.label.nvmHome"), createDirectoryInput(nvmHomeField));
        row = addRow(form, gc, row, I18n.t("nvm.label.nvmLink"), createDirectoryInput(nvmLinkField));
        row = addRow(form, gc, row, I18n.t("nvm.label.installOption"), silentInstallBox);
        row = addRow(form, gc, row, I18n.t("nvm.label.nodeVersion"), nodeVersionCombo);
        add(form, BorderLayout.NORTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton refreshNvmBtn = new JButton(I18n.t("nvm.button.refreshNvm"));
        JButton installNvmBtn = new JButton(I18n.t("nvm.button.installNvm"));
        JButton refreshNodeBtn = new JButton(I18n.t("nvm.button.refreshNode"));
        JButton installNodeBtn = new JButton(I18n.t("nvm.button.installNode"));
        JButton useNodeBtn = new JButton(I18n.t("nvm.button.useNode"));
        JButton verifyBtn = new JButton(I18n.t("button.verify"));

        actions.add(refreshNvmBtn);
        actions.add(installNvmBtn);
        actions.add(refreshNodeBtn);
        actions.add(installNodeBtn);
        actions.add(useNodeBtn);
        actions.add(verifyBtn);
        add(actions, BorderLayout.CENTER);

        refreshNvmBtn.addActionListener(e -> refreshNvmVersions());
        installNvmBtn.addActionListener(e -> installNvm());
        refreshNodeBtn.addActionListener(e -> refreshNodeVersions());
        installNodeBtn.addActionListener(e -> installNode());
        useNodeBtn.addActionListener(e -> useNode());
        verifyBtn.addActionListener(e -> verify());
    }

    private int addRow(JPanel panel, GridBagConstraints gc, int row, String label, java.awt.Component comp) {
        gc.gridx = 0;
        gc.gridy = row;
        gc.weightx = 0;
        panel.add(new JLabel(label), gc);
        gc.gridx = 1;
        gc.weightx = 1;
        panel.add(comp, gc);
        return row + 1;
    }

    private JPanel createDirectoryInput(final JTextField field) {
        JPanel container = new JPanel(new BorderLayout(6, 0));
        JButton browseBtn = new JButton(I18n.t("button.browse"));
        browseBtn.addActionListener(e -> chooseDirectory(field));
        container.add(field, BorderLayout.CENTER);
        container.add(browseBtn, BorderLayout.EAST);
        return container;
    }

    private void chooseDirectory(JTextField field) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);

        String path = field.getText() == null ? "" : field.getText().trim();
        if (!path.isEmpty()) {
            File current = new File(path);
            File candidate = current.isDirectory() ? current : current.getParentFile();
            if (candidate != null && candidate.exists()) {
                chooser.setCurrentDirectory(candidate);
            }
        }

        int result = chooser.showDialog(this, I18n.t("chooser.selectDir"));
        if (result == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            field.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void refreshNvmVersions() {
        taskEngine.runAsync(
                I18n.t("nvm.task.refreshNvm"),
                ctx -> {
                    List<VersionItem> versions = nvmProvider.fetchAllVersions();
                    SwingUtilities.invokeLater(() -> {
                        nvmVersionCombo.removeAllItems();
                        for (VersionItem item : versions) {
                            nvmVersionCombo.addItem(item);
                        }
                    });
                    ctx.log(I18n.t("log.versionCount", Integer.valueOf(versions.size())));
                },
                null,
                this::showError);
    }

    private void installNvm() {
        VersionItem selected = (VersionItem) nvmVersionCombo.getSelectedItem();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, I18n.t("dialog.selectVersion"));
            return;
        }
        taskEngine.runAsync(
                I18n.t("nvm.task.installNvm"),
                ctx -> {
                    ctx.put("version", selected.version());
                    ctx.put("downloadUrl", selected.downloadUrl());
                    ctx.put("nvmHome", nvmHomeField.getText().trim());
                    ctx.put("nvmLink", nvmLinkField.getText().trim());
                    ctx.put("silentInstall", Boolean.toString(silentInstallBox.isSelected()));
                    manager.installNvm(ctx);
                },
                null,
                this::showError);
    }

    private void refreshNodeVersions() {
        taskEngine.runAsync(
                I18n.t("nvm.task.refreshNode"),
                ctx -> {
                    List<VersionItem> versions = nodeProvider.fetchAllVersions();
                    SwingUtilities.invokeLater(() -> {
                        nodeVersionCombo.removeAllItems();
                        for (VersionItem item : versions) {
                            nodeVersionCombo.addItem(item);
                        }
                    });
                    ctx.log(I18n.t("log.versionCount", Integer.valueOf(versions.size())));
                },
                null,
                this::showError);
    }

    private void installNode() {
        String version = selectedNodeVersion();
        if (version == null || version.trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, I18n.t("dialog.selectVersion"));
            return;
        }
        taskEngine.runAsync(
                I18n.t("nvm.task.installNode"),
                ctx -> manager.installNode(ctx, version),
                null,
                this::showError);
    }

    private void useNode() {
        String version = selectedNodeVersion();
        if (version == null || version.trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, I18n.t("dialog.selectVersion"));
            return;
        }
        taskEngine.runAsync(
                I18n.t("nvm.task.useNode"),
                ctx -> manager.useNode(ctx, version),
                null,
                this::showError);
    }

    private void verify() {
        taskEngine.runAsync(
                I18n.t("task.verify", I18n.t("component.nvmNode")),
                manager::verify,
                null,
                this::showError);
    }

    private void showError(Throwable error) {
        String message = error == null ? I18n.t("error.unknown") : error.getMessage();
        JOptionPane.showMessageDialog(
                this,
                message,
                I18n.t("error.title", I18n.t("component.nvmNode")),
                JOptionPane.ERROR_MESSAGE);
    }

    private String selectedNodeVersion() {
        Object selected = nodeVersionCombo.getSelectedItem();
        if (selected instanceof VersionItem) {
            return ((VersionItem) selected).version();
        }
        return selected == null ? "" : String.valueOf(selected).trim();
    }
}
