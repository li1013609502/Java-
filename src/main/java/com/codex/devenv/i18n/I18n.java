package com.codex.devenv.i18n;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class I18n {
    public enum Language {
        ZH,
        EN
    }

    public interface LanguageChangeListener {
        void onLanguageChanged(Language language);
    }

    private static final Map<Language, Map<String, String>> DICT =
            new EnumMap<Language, Map<String, String>>(Language.class);
    private static final List<LanguageChangeListener> LISTENERS =
            new ArrayList<LanguageChangeListener>();
    private static volatile Language current = Language.ZH;

    static {
        Map<String, String> zh = new HashMap<String, String>();
        zh.put("app.title", "Swing \u5f00\u53d1\u73af\u5883\u914d\u7f6e\u5668");
        zh.put("top.language", "\u8bed\u8a00");
        zh.put("top.proxy", "\u7f51\u7edc\u4ee3\u7406");
        zh.put("lang.zh", "\u4e2d\u6587");
        zh.put("lang.en", "English");
        zh.put("proxy.title", "\u7f51\u7edc\u4ee3\u7406\u8bbe\u7f6e");
        zh.put("proxy.enabled", "\u542f\u7528\u4ee3\u7406");
        zh.put("proxy.useSystem", "\u4f7f\u7528\u7cfb\u7edf\u4ee3\u7406");
        zh.put("proxy.host", "\u4ee3\u7406\u4e3b\u673a");
        zh.put("proxy.port", "\u4ee3\u7406\u7aef\u53e3");
        zh.put("proxy.test", "\u6d4b\u8bd5\u8fde\u901a\u6027");
        zh.put("proxy.test.running", "\u6b63\u5728\u6d4b\u8bd5\u4ee3\u7406\u8fde\u901a\u6027...");
        zh.put("proxy.test.task", "\u6d4b\u8bd5\u4ee3\u7406\u8fde\u901a\u6027");
        zh.put("proxy.test.resultTitle", "\u4ee3\u7406\u8fde\u901a\u6027\u7ed3\u679c");
        zh.put("proxy.test.failed", "\u4ee3\u7406\u6d4b\u8bd5\u5931\u8d25: {0}");
        zh.put("proxy.saved", "\u4ee3\u7406\u8bbe\u7f6e\u5df2\u4fdd\u5b58\u5e76\u751f\u6548");
        zh.put("proxy.saveFailed", "\u4ee3\u7406\u8bbe\u7f6e\u4fdd\u5b58\u5931\u8d25: {0}");
        zh.put("proxy.error.hostRequired", "\u8bf7\u586b\u5199\u4ee3\u7406\u4e3b\u673a");
        zh.put("proxy.error.portInvalid", "\u4ee3\u7406\u7aef\u53e3\u65e0\u6548\uff0c\u8bf7\u586b\u5199 1-65535");

        zh.put("tree.root", "\u7ec4\u4ef6");
        zh.put("tree.basic", "\u57fa\u7840\u5de5\u5177");
        zh.put("tree.storage", "\u6570\u636e\u5b58\u50a8");
        zh.put("tree.gateway", "\u7f51\u5173\u670d\u52a1");
        zh.put("tree.container", "\u5bb9\u5668\u5e73\u53f0");
        zh.put("tree.node.jdk", "JDK");
        zh.put("tree.node.maven", "Maven");
        zh.put("tree.node.git", "Git");
        zh.put("tree.node.nvm", "NVM + Node");
        zh.put("tree.node.python", "Python");
        zh.put("tree.node.mysql", "MySQL");
        zh.put("tree.node.pg", "PostgreSQL");
        zh.put("tree.node.nginx", "Nginx");
        zh.put("tree.node.redis", "Redis");
        zh.put("tree.node.dockerDesktop", "Docker Desktop");

        zh.put("button.refresh", "\u5237\u65b0\u7248\u672c");
        zh.put("button.install", "\u5b89\u88c5");
        zh.put("button.verify", "\u6821\u9a8c");
        zh.put("button.start", "\u542f\u52a8");
        zh.put("button.stop", "\u505c\u6b62");
        zh.put("button.browse", "\u9009\u62e9...");

        zh.put("label.version", "\u7248\u672c");
        zh.put("label.installDir", "\u5b89\u88c5\u76ee\u5f55");
        zh.put("label.configStatus", "\u914d\u7f6e\u72b6\u6001");
        zh.put("label.status.notConfigured", "\u672a\u914d\u7f6e");
        zh.put("label.status.configured", "\u5df2\u914d\u7f6e");
        zh.put("chooser.selectDir", "\u9009\u62e9\u76ee\u5f55");

        zh.put("task.loadVersions", "\u52a0\u8f7d\u7248\u672c - {0}");
        zh.put("task.install", "\u5b89\u88c5 - {0}");
        zh.put("task.verify", "\u6821\u9a8c - {0}");
        zh.put("task.start", "\u542f\u52a8 - {0}");
        zh.put("task.stop", "\u505c\u6b62 - {0}");
        zh.put("log.versionCount", "\u7248\u672c\u6570\u91cf: {0}");
        zh.put("log.status", "\u72b6\u6001: {0}");

        zh.put("dialog.selectVersion", "\u8bf7\u5148\u9009\u62e9\u7248\u672c");
        zh.put("error.unknown", "\u672a\u77e5\u9519\u8bef");
        zh.put("error.title", "{0} \u6267\u884c\u5931\u8d25");
        zh.put("error.stepFailed", "\u6b65\u9aa4\u5931\u8d25");
        zh.put("error.command", "\u547d\u4ee4");
        zh.put("error.exitCode", "\u9000\u51fa\u7801");
        zh.put("error.logTail", "\u65e5\u5fd7\u5c3e\u90e8");
        zh.put("error.missingCommand", "\u7f3a\u5c11\u547d\u4ee4: {0}");
        zh.put("error.suggestion", "\u5efa\u8bae");
        zh.put("error.adminRequired", "{0} \u64cd\u4f5c\u9700\u8981\u7ba1\u7406\u5458\u6743\u9650\uff0c\u8bf7\u4ee5\u7ba1\u7406\u5458\u8eab\u4efd\u8fd0\u884c\u5e94\u7528");

        zh.put("hint.installDocker", "\u8bf7\u5148\u5b89\u88c5\u5e76\u542f\u52a8 Docker Desktop");
        zh.put("hint.installGit", "\u8bf7\u5148\u5b89\u88c5 Git\uff0c\u6216\u5207\u6362\u4e3a Portable \u6a21\u5f0f");
        zh.put("hint.installNvm", "\u8bf7\u5148\u5b89\u88c5 NVM\uff0c\u7136\u540e\u91cd\u542f\u5e94\u7528");
        zh.put("hint.installPython", "\u8bf7\u5148\u5b89\u88c5 Python\uff0c\u6216\u91cd\u542f\u5e94\u7528");
        zh.put("hint.ensurePip", "\u8bf7\u786e\u4fdd pip \u5df2\u5b89\u88c5\u4e14\u5728 PATH \u4e2d");
        zh.put("verify.success", "{0} \u6821\u9a8c\u6210\u529f");
        zh.put("verify.notAvailable", "{0} \u4e0d\u53ef\u7528");

        zh.put("component.jdk", "JDK");
        zh.put("component.maven", "Maven");
        zh.put("component.mysql", "MySQL");
        zh.put("component.pg", "PostgreSQL");
        zh.put("component.git", "Git");
        zh.put("component.nvmNode", "NVM + Node");
        zh.put("component.python", "Python");
        zh.put("component.nginx", "Nginx");
        zh.put("component.redis", "Redis");
        zh.put("component.dockerDesktop", "Docker Desktop");
        zh.put("docker.label.installOption", "\u5b89\u88c5\u65b9\u5f0f");
        zh.put("docker.checkbox.silentInstall", "\u9759\u9ed8\u5b89\u88c5 (\u4e0d\u663e\u793a\u5411\u5bfc)");

        zh.put("jdk.label.env", "\u73af\u5883\u53d8\u91cf");
        zh.put("jdk.label.path", "PATH");
        zh.put("jdk.checkbox.javaHome", "\u8bbe\u7f6e JAVA_HOME");
        zh.put("jdk.checkbox.path", "PATH \u6dfb\u52a0 bin");

        zh.put("maven.label.localRepo", "\u672c\u5730\u4ed3\u5e93");
        zh.put("maven.label.mirrorUrl", "Mirror URL");
        zh.put("maven.label.env", "\u73af\u5883\u53d8\u91cf");
        zh.put("maven.label.path", "PATH");
        zh.put("maven.checkbox.mavenHome", "\u8bbe\u7f6e MAVEN_HOME");
        zh.put("maven.checkbox.path", "PATH \u6dfb\u52a0 bin");

        zh.put("mysql.label.dataDir", "\u6570\u636e\u76ee\u5f55");
        zh.put("mysql.label.port", "\u7aef\u53e3");
        zh.put("mysql.label.rootPassword", "Root \u5bc6\u7801");
        zh.put("mysql.label.registerService", "\u6ce8\u518c\u670d\u52a1");
        zh.put("mysql.label.serviceName", "\u670d\u52a1\u540d");
        zh.put("mysql.label.path", "PATH");
        zh.put("mysql.checkbox.registerService", "\u6ce8\u518c Windows \u670d\u52a1");
        zh.put("mysql.checkbox.path", "PATH \u6dfb\u52a0 bin");

        zh.put("git.label.mode", "\u5b89\u88c5\u6a21\u5f0f");
        zh.put("git.label.silentInstall", "\u5b89\u88c5\u65b9\u5f0f");
        zh.put("git.label.path", "PATH");
        zh.put("git.checkbox.silentInstall", "\u9759\u9ed8\u5b89\u88c5 (\u4e0d\u663e\u793a\u5411\u5bfc)");
        zh.put("git.checkbox.path", "PATH \u6dfb\u52a0 cmd");
        zh.put("git.mode.installer", "\u5b89\u88c5\u7248 (Installer)");
        zh.put("git.mode.portable", "\u4fbf\u643a\u7248 (Portable)");

        zh.put("python.label.pipMirror", "pip \u955c\u50cf");
        zh.put("python.label.pipMirrorUrl", "pip \u955c\u50cf URL");
        zh.put("python.label.installOption", "\u5b89\u88c5\u65b9\u5f0f");
        zh.put("python.checkbox.silentInstall", "\u9759\u9ed8\u5b89\u88c5 (\u4e0d\u663e\u793a\u5411\u5bfc)");
        zh.put("python.checkbox.pipMirror", "\u5199\u5165 pip \u955c\u50cf\u914d\u7f6e");

        zh.put("nginx.label.port", "HTTP \u7aef\u53e3");
        zh.put("nginx.label.path", "PATH");
        zh.put("nginx.label.generateConf", "\u914d\u7f6e\u6587\u4ef6");
        zh.put("nginx.checkbox.path", "PATH \u6dfb\u52a0 nginx");
        zh.put("nginx.checkbox.generateConf", "\u751f\u6210 nginx.conf");

        zh.put("redis.label.dataDir", "\u6570\u636e\u76ee\u5f55");
        zh.put("redis.label.port", "\u6620\u5c04\u7aef\u53e3");

        zh.put("nvm.label.nvmVersion", "NVM \u7248\u672c");
        zh.put("nvm.label.nvmHome", "NVM_HOME");
        zh.put("nvm.label.nvmLink", "NVM_SYMLINK");
        zh.put("nvm.label.installOption", "\u5b89\u88c5\u65b9\u5f0f");
        zh.put("nvm.checkbox.silentInstall", "\u9759\u9ed8\u5b89\u88c5 (\u4e0d\u663e\u793a\u5411\u5bfc)");
        zh.put("nvm.label.nodeVersion", "Node \u7248\u672c");
        zh.put("nvm.button.refreshNvm", "\u5237\u65b0 NVM \u7248\u672c");
        zh.put("nvm.button.installNvm", "\u5b89\u88c5 NVM");
        zh.put("nvm.button.refreshNode", "\u5237\u65b0 Node \u7248\u672c");
        zh.put("nvm.button.installNode", "\u5b89\u88c5 Node");
        zh.put("nvm.button.useNode", "\u5207\u6362 Node");
        zh.put("nvm.task.refreshNvm", "\u5237\u65b0 NVM \u7248\u672c");
        zh.put("nvm.task.installNvm", "\u5b89\u88c5 NVM");
        zh.put("nvm.task.refreshNode", "\u5237\u65b0 Node \u7248\u672c");
        zh.put("nvm.task.installNode", "\u5b89\u88c5 Node");
        zh.put("nvm.task.useNode", "\u5207\u6362 Node");

        zh.put("pg.label.dataDir", "\u6570\u636e\u76ee\u5f55");
        zh.put("pg.label.port", "\u7aef\u53e3");
        zh.put("pg.label.user", "\u8d85\u7ea7\u7528\u6237");
        zh.put("pg.label.password", "\u5bc6\u7801");
        zh.put("pg.label.serviceName", "\u670d\u52a1\u540d(\u53ef\u9009)");

        zh.put("placeholder.text", "{0} \u9762\u677f\u5f85\u5b9e\u73b0");

        Map<String, String> en = new HashMap<String, String>();
        en.put("app.title", "Swing Dev Environment Configurator");
        en.put("top.language", "Language");
        en.put("top.proxy", "Proxy");
        en.put("lang.zh", "Chinese");
        en.put("lang.en", "English");
        en.put("proxy.title", "Network Proxy");
        en.put("proxy.enabled", "Enable Proxy");
        en.put("proxy.useSystem", "Use System Proxy");
        en.put("proxy.host", "Proxy Host");
        en.put("proxy.port", "Proxy Port");
        en.put("proxy.test", "Test Connectivity");
        en.put("proxy.test.running", "Testing proxy connectivity...");
        en.put("proxy.test.task", "Test proxy connectivity");
        en.put("proxy.test.resultTitle", "Proxy Connectivity Result");
        en.put("proxy.test.failed", "Proxy connectivity test failed: {0}");
        en.put("proxy.saved", "Proxy settings saved and applied");
        en.put("proxy.saveFailed", "Failed to save proxy settings: {0}");
        en.put("proxy.error.hostRequired", "Proxy host is required");
        en.put("proxy.error.portInvalid", "Proxy port is invalid, please use 1-65535");

        en.put("tree.root", "Components");
        en.put("tree.basic", "Base Tools");
        en.put("tree.storage", "Data Storage");
        en.put("tree.gateway", "Gateway Services");
        en.put("tree.container", "Container Platform");
        en.put("tree.node.jdk", "JDK");
        en.put("tree.node.maven", "Maven");
        en.put("tree.node.git", "Git");
        en.put("tree.node.nvm", "NVM + Node");
        en.put("tree.node.python", "Python");
        en.put("tree.node.mysql", "MySQL");
        en.put("tree.node.pg", "PostgreSQL");
        en.put("tree.node.nginx", "Nginx");
        en.put("tree.node.redis", "Redis");
        en.put("tree.node.dockerDesktop", "Docker Desktop");

        en.put("button.refresh", "Refresh Versions");
        en.put("button.install", "Install");
        en.put("button.verify", "Verify");
        en.put("button.start", "Start");
        en.put("button.stop", "Stop");
        en.put("button.browse", "Browse...");

        en.put("label.version", "Version");
        en.put("label.installDir", "Install Dir");
        en.put("label.configStatus", "Config Status");
        en.put("label.status.notConfigured", "Not configured");
        en.put("label.status.configured", "Configured");
        en.put("chooser.selectDir", "Select Directory");

        en.put("task.loadVersions", "Load versions - {0}");
        en.put("task.install", "Install - {0}");
        en.put("task.verify", "Verify - {0}");
        en.put("task.start", "Start - {0}");
        en.put("task.stop", "Stop - {0}");
        en.put("log.versionCount", "Version count: {0}");
        en.put("log.status", "Status: {0}");

        en.put("dialog.selectVersion", "Please select a version first");
        en.put("error.unknown", "Unknown error");
        en.put("error.title", "{0} failed");
        en.put("error.stepFailed", "Step failed");
        en.put("error.command", "Command");
        en.put("error.exitCode", "Exit code");
        en.put("error.logTail", "Log tail");
        en.put("error.missingCommand", "Missing command: {0}");
        en.put("error.suggestion", "Suggestion");
        en.put("error.adminRequired", "{0} requires Administrator privileges. Please run the app as Administrator.");

        en.put("hint.installDocker", "Please install and start Docker Desktop first.");
        en.put("hint.installGit", "Please install Git first, or switch to Portable mode.");
        en.put("hint.installNvm", "Please install NVM first, then restart the app.");
        en.put("hint.installPython", "Please install Python first, or restart the app.");
        en.put("hint.ensurePip", "Please ensure pip is installed and available in PATH.");
        en.put("verify.success", "{0} verify success");
        en.put("verify.notAvailable", "{0} not available");

        en.put("component.jdk", "JDK");
        en.put("component.maven", "Maven");
        en.put("component.mysql", "MySQL");
        en.put("component.pg", "PostgreSQL");
        en.put("component.git", "Git");
        en.put("component.nvmNode", "NVM + Node");
        en.put("component.python", "Python");
        en.put("component.nginx", "Nginx");
        en.put("component.redis", "Redis");
        en.put("component.dockerDesktop", "Docker Desktop");
        en.put("docker.label.installOption", "Install Option");
        en.put("docker.checkbox.silentInstall", "Silent install (no wizard)");

        en.put("jdk.label.env", "Environment");
        en.put("jdk.label.path", "PATH");
        en.put("jdk.checkbox.javaHome", "Set JAVA_HOME");
        en.put("jdk.checkbox.path", "Append PATH with bin");

        en.put("maven.label.localRepo", "Local Repository");
        en.put("maven.label.mirrorUrl", "Mirror URL");
        en.put("maven.label.env", "Environment");
        en.put("maven.label.path", "PATH");
        en.put("maven.checkbox.mavenHome", "Set MAVEN_HOME");
        en.put("maven.checkbox.path", "Append PATH with bin");

        en.put("mysql.label.dataDir", "Data Dir");
        en.put("mysql.label.port", "Port");
        en.put("mysql.label.rootPassword", "Root Password");
        en.put("mysql.label.registerService", "Register Service");
        en.put("mysql.label.serviceName", "Service Name");
        en.put("mysql.label.path", "PATH");
        en.put("mysql.checkbox.registerService", "Register Windows Service");
        en.put("mysql.checkbox.path", "Append PATH with bin");

        en.put("git.label.mode", "Install Mode");
        en.put("git.label.silentInstall", "Install Option");
        en.put("git.label.path", "PATH");
        en.put("git.checkbox.silentInstall", "Silent install (no wizard)");
        en.put("git.checkbox.path", "Append PATH with cmd");
        en.put("git.mode.installer", "Installer");
        en.put("git.mode.portable", "Portable");

        en.put("python.label.pipMirror", "pip Mirror");
        en.put("python.label.pipMirrorUrl", "pip Mirror URL");
        en.put("python.label.installOption", "Install Option");
        en.put("python.checkbox.silentInstall", "Silent install (no wizard)");
        en.put("python.checkbox.pipMirror", "Write pip mirror config");

        en.put("nginx.label.port", "HTTP Port");
        en.put("nginx.label.path", "PATH");
        en.put("nginx.label.generateConf", "Config File");
        en.put("nginx.checkbox.path", "Append PATH with nginx");
        en.put("nginx.checkbox.generateConf", "Generate nginx.conf");

        en.put("redis.label.dataDir", "Data Dir");
        en.put("redis.label.port", "Mapped Port");

        en.put("nvm.label.nvmVersion", "NVM Version");
        en.put("nvm.label.nvmHome", "NVM_HOME");
        en.put("nvm.label.nvmLink", "NVM_SYMLINK");
        en.put("nvm.label.installOption", "Install Option");
        en.put("nvm.checkbox.silentInstall", "Silent install (no wizard)");
        en.put("nvm.label.nodeVersion", "Node Version");
        en.put("nvm.button.refreshNvm", "Refresh NVM Versions");
        en.put("nvm.button.installNvm", "Install NVM");
        en.put("nvm.button.refreshNode", "Refresh Node Versions");
        en.put("nvm.button.installNode", "Install Node");
        en.put("nvm.button.useNode", "Use Node");
        en.put("nvm.task.refreshNvm", "Refresh NVM versions");
        en.put("nvm.task.installNvm", "Install NVM");
        en.put("nvm.task.refreshNode", "Refresh Node versions");
        en.put("nvm.task.installNode", "Install Node");
        en.put("nvm.task.useNode", "Use Node");

        en.put("pg.label.dataDir", "Data Dir");
        en.put("pg.label.port", "Port");
        en.put("pg.label.user", "Super User");
        en.put("pg.label.password", "Password");
        en.put("pg.label.serviceName", "Service Name (Optional)");

        en.put("placeholder.text", "{0} panel not implemented");

        DICT.put(Language.ZH, zh);
        DICT.put(Language.EN, en);
    }

    private I18n() {
    }

    public static Language getLanguage() {
        return current;
    }

    public static void setLanguage(Language language) {
        if (language == null || language == current) {
            return;
        }
        current = language;
        for (LanguageChangeListener listener : new ArrayList<LanguageChangeListener>(LISTENERS)) {
            listener.onLanguageChanged(language);
        }
    }

    public static void addListener(LanguageChangeListener listener) {
        if (listener != null) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(LanguageChangeListener listener) {
        LISTENERS.remove(listener);
    }

    public static String t(String key, Object... args) {
        Map<String, String> dict = DICT.get(current);
        String template = dict == null ? null : dict.get(key);
        if (template == null) {
            template = key;
        }
        if (args == null || args.length == 0) {
            return template;
        }
        return MessageFormat.format(template, args);
    }

    public static String displayLanguage(Language language) {
        if (language == Language.EN) {
            return t("lang.en");
        }
        return t("lang.zh");
    }
}
