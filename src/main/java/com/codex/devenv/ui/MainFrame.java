package com.codex.devenv.ui;

import com.codex.devenv.component.JdkComponentActions;
import com.codex.devenv.component.MavenComponentActions;
import com.codex.devenv.component.MySqlComponentActions;
import com.codex.devenv.component.NginxComponentActions;
import com.codex.devenv.component.NvmNodeManager;
import com.codex.devenv.component.PostgreSqlComponentActions;
import com.codex.devenv.component.PythonComponentActions;
import com.codex.devenv.component.RedisDockerActions;
import com.codex.devenv.component.DockerDesktopActions;
import com.codex.devenv.component.GitComponentActions;
import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.ProxySettings;
import com.codex.devenv.core.TaskEngine;
import com.codex.devenv.ui.panel.DockerDesktopPanel;
import com.codex.devenv.ui.panel.GitPanel;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.ui.panel.JdkPanel;
import com.codex.devenv.ui.panel.MavenPanel;
import com.codex.devenv.ui.panel.MySqlPanel;
import com.codex.devenv.ui.panel.NginxPanel;
import com.codex.devenv.ui.panel.NvmNodePanel;
import com.codex.devenv.ui.panel.PostgreSqlPanel;
import com.codex.devenv.ui.panel.PythonPanel;
import com.codex.devenv.ui.panel.RedisPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;

public final class MainFrame extends JFrame {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JTextArea logArea = new JTextArea();
    private final JTextArea statusArea = new JTextArea(2, 1);
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardPanel = new JPanel(cardLayout);
    private final Map<String, java.awt.Component> cards = new HashMap<String, java.awt.Component>();
    private final List<String> cardOrder = new ArrayList<String>();
    private final TaskEngine taskEngine;

    private final I18n.LanguageChangeListener languageListener = new I18n.LanguageChangeListener() {
        @Override
        public void onLanguageChanged(I18n.Language language) {
            SwingUtilities.invokeLater(() -> rebuildUI());
        }
    };

    public MainFrame() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 860);
        setLocationRelativeTo(null);

        this.taskEngine = new TaskEngine(this::appendLog, this::updateProgress, this::updateStatus);
        I18n.addListener(languageListener);
        rebuildUI();
    }

    @Override
    public void dispose() {
        I18n.removeListener(languageListener);
        super.dispose();
    }

    private void rebuildUI() {
        setTitle(I18n.t("app.title"));
        getContentPane().removeAll();
        initUI();
        revalidate();
        repaint();
    }

    private void initUI() {
        setLayout(new BorderLayout(8, 8));
        add(buildTopBar(), BorderLayout.NORTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setResizeWeight(0.2);
        splitPane.setLeftComponent(new JScrollPane(buildTree()));
        splitPane.setRightComponent(cardPanel);
        add(splitPane, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        progressBar.setStringPainted(true);
        bottom.add(progressBar, BorderLayout.NORTH);
        statusArea.setEditable(false);
        statusArea.setLineWrap(true);
        statusArea.setWrapStyleWord(false);
        statusArea.setRows(2);
        statusArea.setText(" ");
        bottom.add(statusArea, BorderLayout.CENTER);
        logArea.setEditable(false);
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(0, 220));
        bottom.setPreferredSize(new Dimension(0, 280));
        bottom.add(logScroll, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);

        createCards();
    }

    private JPanel buildTopBar() {
        JPanel panel = new JPanel(new BorderLayout());
        JPanel right = new JPanel();
        JButton proxyBtn = new JButton(I18n.t("top.proxy"));
        proxyBtn.addActionListener(e -> showProxyDialog());
        JLabel label = new JLabel(I18n.t("top.language") + ": ");
        JComboBox<I18n.Language> languageBox = new JComboBox<I18n.Language>(I18n.Language.values());
        languageBox.setSelectedItem(I18n.getLanguage());
        languageBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(
                    javax.swing.JList<?> list,
                    Object value,
                    int index,
                    boolean isSelected,
                    boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof I18n.Language) {
                    setText(I18n.displayLanguage((I18n.Language) value));
                }
                return this;
            }
        });
        languageBox.addActionListener(e -> {
            Object selected = languageBox.getSelectedItem();
            if (selected instanceof I18n.Language) {
                I18n.setLanguage((I18n.Language) selected);
            }
        });
        right.add(proxyBtn);
        right.add(label);
        right.add(languageBox);
        panel.add(right, BorderLayout.EAST);
        return panel;
    }

    private void showProxyDialog() {
        ProxySettings.Config currentConfig = ProxySettings.current();

        JCheckBox enabledBox = new JCheckBox(I18n.t("proxy.enabled"), currentConfig.enabled());
        JCheckBox useSystemBox = new JCheckBox(I18n.t("proxy.useSystem"), currentConfig.useSystem());
        JTextField hostField = new JTextField(currentConfig.host(), 18);
        JTextField portField = new JTextField(Integer.toString(currentConfig.port()), 8);

        Runnable updateControlState = () -> {
            boolean enabled = enabledBox.isSelected();
            useSystemBox.setEnabled(enabled);
            boolean manual = enabled && !useSystemBox.isSelected();
            hostField.setEnabled(manual);
            portField.setEnabled(manual);
        };
        enabledBox.addActionListener(e -> updateControlState.run());
        useSystemBox.addActionListener(e -> updateControlState.run());
        updateControlState.run();

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 6, 6, 6);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        gc.gridx = 0;
        gc.gridy = 0;
        gc.gridwidth = 2;
        form.add(enabledBox, gc);

        gc.gridy = 1;
        form.add(useSystemBox, gc);

        gc.gridwidth = 1;
        gc.gridy = 2;
        gc.gridx = 0;
        gc.weightx = 0;
        form.add(new JLabel(I18n.t("proxy.host")), gc);
        gc.gridx = 1;
        gc.weightx = 1;
        form.add(hostField, gc);

        gc.gridy = 3;
        gc.gridx = 0;
        gc.weightx = 0;
        form.add(new JLabel(I18n.t("proxy.port")), gc);
        gc.gridx = 1;
        gc.weightx = 1;
        form.add(portField, gc);

        JButton testBtn = new JButton(I18n.t("proxy.test"));
        testBtn.addActionListener(e -> testProxyConnectivityFromDialog(
                enabledBox.isSelected(),
                useSystemBox.isSelected(),
                hostField.getText(),
                portField.getText()));
        gc.gridy = 4;
        gc.gridx = 0;
        gc.gridwidth = 2;
        gc.weightx = 0;
        form.add(testBtn, gc);

        int result = JOptionPane.showConfirmDialog(
                this,
                form,
                I18n.t("proxy.title"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        ProxySettings.Config toSave = buildProxyConfigFromInputs(
                enabledBox.isSelected(),
                useSystemBox.isSelected(),
                hostField.getText(),
                portField.getText());
        if (toSave == null) {
            return;
        }

        try {
            ProxySettings.saveAndApply(toSave);
            appendLog(I18n.t("proxy.saved"));
            JOptionPane.showMessageDialog(this, I18n.t("proxy.saved"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, I18n.t("proxy.saveFailed", ex.getMessage()));
        }
    }

    private void testProxyConnectivityFromDialog(boolean enabled, boolean useSystem, String hostText, String portText) {
        final ProxySettings.Config config = buildProxyConfigFromInputs(enabled, useSystem, hostText, portText);
        if (config == null) {
            return;
        }
        final String[] reportHolder = new String[1];
        taskEngine.runAsync(
                I18n.t("proxy.test.task"),
                ctx -> {
                    ctx.status(I18n.t("proxy.test.running"));
                    ctx.progress(10);
                    String report = ProxySettings.testConnectivityReport(config);
                    reportHolder[0] = report;
                    ctx.log(report);
                    ctx.progress(100);
                },
                () -> JOptionPane.showMessageDialog(
                        this,
                        reportHolder[0] == null ? "" : reportHolder[0],
                        I18n.t("proxy.test.resultTitle"),
                        JOptionPane.INFORMATION_MESSAGE),
                error -> JOptionPane.showMessageDialog(
                        this,
                        I18n.t("proxy.test.failed", error.getMessage()),
                        I18n.t("proxy.test.resultTitle"),
                        JOptionPane.ERROR_MESSAGE));
    }

    private ProxySettings.Config buildProxyConfigFromInputs(boolean enabled, boolean useSystem, String hostText, String portText) {
        String host = hostText == null ? "" : hostText.trim();
        int port = parsePort(portText, -1);

        if (enabled && !useSystem) {
            if (host.isEmpty()) {
                JOptionPane.showMessageDialog(this, I18n.t("proxy.error.hostRequired"));
                return null;
            }
            if (port <= 0 || port > 65535) {
                JOptionPane.showMessageDialog(this, I18n.t("proxy.error.portInvalid"));
                return null;
            }
        }

        if (!enabled) {
            return new ProxySettings.Config(false, false, "", 7890);
        }
        if (useSystem) {
            return new ProxySettings.Config(true, true, "", 7890);
        }
        return new ProxySettings.Config(true, false, host, port);
    }

    private int parsePort(String text, int def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ex) {
            return def;
        }
    }

    private JTree buildTree() {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode(new TreeNodeData(I18n.t("tree.root"), null));
        DefaultMutableTreeNode basic = new DefaultMutableTreeNode(new TreeNodeData(I18n.t("tree.basic"), null));
        DefaultMutableTreeNode storage = new DefaultMutableTreeNode(new TreeNodeData(I18n.t("tree.storage"), null));
        DefaultMutableTreeNode gateway = new DefaultMutableTreeNode(new TreeNodeData(I18n.t("tree.gateway"), null));
        DefaultMutableTreeNode container = new DefaultMutableTreeNode(new TreeNodeData(I18n.t("tree.container"), null));

        basic.add(node("tree.node.jdk", "jdk"));
        basic.add(node("tree.node.maven", "maven"));
        basic.add(node("tree.node.git", "git"));
        basic.add(node("tree.node.nvm", "nvm-node"));
        basic.add(node("tree.node.python", "python"));

        storage.add(node("tree.node.mysql", "mysql"));
        storage.add(node("tree.node.pg", "postgresql"));
        storage.add(node("tree.node.redis", "redis"));

        gateway.add(node("tree.node.nginx", "nginx"));
        container.add(node("tree.node.dockerDesktop", "docker-desktop"));

        root.add(basic);
        root.add(storage);
        root.add(gateway);
        root.add(container);

        JTree tree = new JTree(new DefaultTreeModel(root));
        tree.addTreeSelectionListener(this::onTreeSelected);
        tree.setRootVisible(true);
        tree.expandRow(0);
        tree.expandRow(1);
        tree.expandRow(2);
        tree.expandRow(3);
        return tree;
    }

    private DefaultMutableTreeNode node(String key, String cardId) {
        return new DefaultMutableTreeNode(new TreeNodeData(I18n.t(key), cardId));
    }

    private void onTreeSelected(TreeSelectionEvent event) {
        Object nodeObj = event.getPath().getLastPathComponent();
        if (!(nodeObj instanceof DefaultMutableTreeNode)) {
            return;
        }
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodeObj;
        Object userObj = node.getUserObject();
        if (!(userObj instanceof TreeNodeData)) {
            return;
        }
        String cardId = ((TreeNodeData) userObj).cardId;
        if (cardId != null) {
            cardLayout.show(cardPanel, cardId);
            activateCard(cardId);
        }
    }

    private void createCards() {
        CommandRunner runner = new CommandRunner();
        Downloader downloader = new Downloader();
        EnvManagerWindows env = new EnvManagerWindows(runner);

        JdkComponentActions jdk = new JdkComponentActions(downloader, env, runner);
        MavenComponentActions maven = new MavenComponentActions(downloader, env, runner);
        MySqlComponentActions mySql = new MySqlComponentActions(downloader, runner, env);
        PostgreSqlComponentActions pg = new PostgreSqlComponentActions(downloader, runner, env);
        GitComponentActions git = new GitComponentActions(downloader, runner, env);
        PythonComponentActions python = new PythonComponentActions(downloader, runner);
        NginxComponentActions nginx = new NginxComponentActions(downloader, runner, env);
        RedisDockerActions redis = new RedisDockerActions(runner);
        DockerDesktopActions dockerDesktop = new DockerDesktopActions(downloader, runner);
        NvmNodeManager nvmNodeManager = new NvmNodeManager(downloader, runner, env);

        cardPanel.removeAll();
        cards.clear();
        cardOrder.clear();
        addCard("jdk", new JdkPanel(taskEngine, jdk));
        addCard("maven", new MavenPanel(taskEngine, maven));
        addCard("mysql", new MySqlPanel(taskEngine, mySql));
        addCard("postgresql", new PostgreSqlPanel(taskEngine, pg));
        addCard("git", new GitPanel(taskEngine, git));
        addCard("nvm-node", new NvmNodePanel(taskEngine, nvmNodeManager));
        addCard("python", new PythonPanel(taskEngine, python));
        addCard("nginx", new NginxPanel(taskEngine, nginx));
        addCard("redis", new RedisPanel(taskEngine, redis));
        addCard("docker-desktop", new DockerDesktopPanel(taskEngine, dockerDesktop));

        cardLayout.show(cardPanel, "jdk");
        activateCard("jdk");
        prefetchOtherCardsVersions();
    }

    private void addCard(String id, java.awt.Component panel) {
        cards.put(id, panel);
        cardOrder.add(id);
        cardPanel.add(panel, id);
    }

    private void prefetchOtherCardsVersions() {
        final List<String> prefetchOrder = new ArrayList<String>(cardOrder);
        prefetchOrder.remove("jdk");
        if (prefetchOrder.isEmpty()) {
            return;
        }

        Thread prefetchThread = new Thread(() -> {
            for (String cardId : prefetchOrder) {
                try {
                    Thread.sleep(120L);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
                SwingUtilities.invokeLater(() -> activateCard(cardId));
            }
        }, "version-prefetch");
        prefetchThread.setDaemon(true);
        prefetchThread.start();
    }

    private void activateCard(String cardId) {
        java.awt.Component panel = cards.get(cardId);
        if (panel instanceof com.codex.devenv.ui.panel.BaseComponentPanel) {
            ((com.codex.devenv.ui.panel.BaseComponentPanel) panel).onPanelActivated();
            return;
        }
        if (panel instanceof com.codex.devenv.ui.panel.NvmNodePanel) {
            ((com.codex.devenv.ui.panel.NvmNodePanel) panel).onPanelActivated();
        }
    }

    private void appendLog(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append("[" + TS.format(LocalDateTime.now()) + "] " + message + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private void updateProgress(int value) {
        SwingUtilities.invokeLater(() -> progressBar.setValue(value));
    }

    private void updateStatus(String message) {
        SwingUtilities.invokeLater(() -> {
            String value = message == null || message.trim().isEmpty() ? " " : message;
            statusArea.setText(value);
            statusArea.setCaretPosition(0);
            statusArea.setToolTipText(value.trim().isEmpty() ? null : value);
        });
    }

    private static final class TreeNodeData {
        private final String text;
        private final String cardId;

        private TreeNodeData(String text, String cardId) {
            this.text = text;
            this.cardId = cardId;
        }

        @Override
        public String toString() {
            return text;
        }
    }
}
