package com.codex.devenv.ui.panel;

import com.codex.devenv.core.CommandExecutionException;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VerifyResult;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.Configurator;
import com.codex.devenv.spi.Installer;
import com.codex.devenv.spi.ServiceController;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.spi.Verifier;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public abstract class BaseComponentPanel extends JPanel {
    protected final String componentName;
    protected final TaskEngine taskEngine;
    protected final VersionProvider versionProvider;
    protected final Installer installer;
    protected final Configurator configurator;
    protected final Verifier verifier;
    protected final ServiceController serviceController;

    protected final JComboBox<VersionItem> versionCombo = new JComboBox<VersionItem>();
    protected final JTextField installDirField = new JTextField();
    protected final JLabel configStatusLabel = new JLabel(I18n.t("label.status.notConfigured"));

    private boolean initialized;
    private boolean versionsLoaded;
    private boolean versionsLoading;

    public BaseComponentPanel(
            String componentName,
            TaskEngine taskEngine,
            VersionProvider versionProvider,
            Installer installer,
            Configurator configurator,
            Verifier verifier,
            ServiceController serviceController) {
        this.componentName = componentName;
        this.taskEngine = taskEngine;
        this.versionProvider = versionProvider;
        this.installer = installer;
        this.configurator = configurator;
        this.verifier = verifier;
        this.serviceController = serviceController;
    }

    protected final void initializePanel() {
        if (initialized) {
            return;
        }
        initialized = true;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 6, 6, 6);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        row = addRow(form, gc, row, I18n.t("label.version"), versionCombo);
        row = addRow(form, gc, row, I18n.t("label.installDir"), createDirectoryInput(installDirField));
        row = addCustomFields(form, gc, row);
        row = addRow(form, gc, row, I18n.t("label.configStatus"), configStatusLabel);

        add(form, BorderLayout.NORTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton refreshBtn = new JButton(I18n.t("button.refresh"));
        JButton installBtn = new JButton(I18n.t("button.install"));
        JButton verifyBtn = new JButton(I18n.t("button.verify"));
        JButton startBtn = new JButton(I18n.t("button.start"));
        JButton stopBtn = new JButton(I18n.t("button.stop"));
        actions.add(refreshBtn);
        actions.add(installBtn);
        actions.add(verifyBtn);
        actions.add(startBtn);
        actions.add(stopBtn);
        add(actions, BorderLayout.CENTER);

        startBtn.setEnabled(serviceController != null);
        stopBtn.setEnabled(serviceController != null);

        refreshBtn.addActionListener(e -> loadVersions());
        installBtn.addActionListener(e -> installAndConfigure());
        verifyBtn.addActionListener(e -> verifyOnly());
        startBtn.addActionListener(e -> startService());
        stopBtn.addActionListener(e -> stopService());
    }

    public final void onPanelActivated() {
        if (!initialized) {
            initializePanel();
        }
        if (!versionsLoaded && !versionsLoading) {
            loadVersions();
        }
    }

    protected int addCustomFields(JPanel form, GridBagConstraints gc, int row) {
        return row;
    }

    protected final int addRow(JPanel panel, GridBagConstraints gc, int row, String label, java.awt.Component comp) {
        gc.gridx = 0;
        gc.gridy = row;
        gc.weightx = 0;
        panel.add(new JLabel(label), gc);
        gc.gridx = 1;
        gc.weightx = 1;
        panel.add(comp, gc);
        return row + 1;
    }

    protected final JPanel createDirectoryInput(final JTextField field) {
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

    private void loadVersions() {
        if (versionsLoading) {
            return;
        }
        versionsLoading = true;
        taskEngine.runAsync(
                I18n.t("task.loadVersions", componentName),
                ctx -> {
                    List<VersionItem> versions = versionProvider.fetchAllVersions();
                    SwingUtilities.invokeLater(() -> {
                        versionCombo.removeAllItems();
                        for (VersionItem item : versions) {
                            versionCombo.addItem(item);
                        }
                    });
                    ctx.log(I18n.t("log.versionCount", Integer.valueOf(versions.size())));
                },
                () -> {
                    versionsLoading = false;
                    versionsLoaded = versionCombo.getItemCount() > 0;
                },
                error -> {
                    versionsLoading = false;
                    showError(error);
                });
    }

    private void installAndConfigure() {
        VersionItem selected = (VersionItem) versionCombo.getSelectedItem();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, I18n.t("dialog.selectVersion"));
            return;
        }
        taskEngine.runPipeline(
                I18n.t("task.install", componentName),
                Arrays.asList(
                        new TaskEngine.PipelineStep("Detect", ctx -> fillContext(ctx, selected)),
                        new TaskEngine.PipelineStep("Download/Install", installer::install),
                        new TaskEngine.PipelineStep("Configure", configurator::configure),
                        new TaskEngine.PipelineStep("Verify", ctx -> {
                            VerifyResult result = verifier.verify(ctx);
                            ctx.log(result.message());
                            if (!result.success()) {
                                throw new IllegalStateException(result.message());
                            }
                        })),
                () -> configStatusLabel.setText(I18n.t("label.status.configured")),
                this::showError);
    }

    private void verifyOnly() {
        VersionItem selected = (VersionItem) versionCombo.getSelectedItem();
        taskEngine.runAsync(
                I18n.t("task.verify", componentName),
                ctx -> {
                    fillContext(ctx, selected);
                    VerifyResult result = verifier.verify(ctx);
                    ctx.log(result.message());
                    if (!result.success()) {
                        throw new IllegalStateException(result.message());
                    }
                },
                null,
                this::showError);
    }

    private void startService() {
        if (serviceController == null) {
            return;
        }
        VersionItem selected = (VersionItem) versionCombo.getSelectedItem();
        taskEngine.runAsync(
                I18n.t("task.start", componentName),
                ctx -> {
                    fillContext(ctx, selected);
                    serviceController.start(ctx);
                    ctx.log(I18n.t("log.status", serviceController.status(ctx)));
                },
                null,
                this::showError);
    }

    private void stopService() {
        if (serviceController == null) {
            return;
        }
        VersionItem selected = (VersionItem) versionCombo.getSelectedItem();
        taskEngine.runAsync(
                I18n.t("task.stop", componentName),
                ctx -> {
                    fillContext(ctx, selected);
                    serviceController.stop(ctx);
                    ctx.log(I18n.t("log.status", serviceController.status(ctx)));
                },
                null,
                this::showError);
    }

    private void fillContext(TaskContext ctx, VersionItem selected) {
        if (selected != null) {
            ctx.put("version", selected.version());
            ctx.put("downloadUrl", selected.downloadUrl());
            ctx.put("versionSource", selected.source());
        }
        ctx.put("installDir", installDirField.getText().trim());
        appendContext(ctx);
    }

    protected abstract void appendContext(TaskContext ctx);

    protected void showError(Throwable error) {
        Throwable root = unwrap(error);
        String message;
        if (root instanceof CommandExecutionException) {
            CommandExecutionException ce = (CommandExecutionException) root;
            message = I18n.t("error.stepFailed") + "\n"
                    + I18n.t("error.command") + ": " + ce.commandLine() + "\n"
                    + I18n.t("error.exitCode") + ": " + ce.exitCode() + "\n"
                    + I18n.t("error.logTail") + ":\n" + ce.outputTail();
        } else {
            message = root == null ? I18n.t("error.unknown") : root.getMessage();
        }
        JOptionPane.showMessageDialog(this, message, I18n.t("error.title", componentName), JOptionPane.ERROR_MESSAGE);
    }

    private Throwable unwrap(Throwable error) {
        if (error == null) {
            return null;
        }
        Throwable scan = error;
        while (scan != null) {
            if (scan instanceof CommandExecutionException) {
                return scan;
            }
            if (scan.getCause() == null || scan.getCause() == scan) {
                break;
            }
            scan = scan.getCause();
        }
        Throwable cur = error;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur;
    }
}
