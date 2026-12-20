package com.example.app.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/**
 * Windows shortcuts that start Monday without Maven or VS Code: one on the desktop, and one in
 * the user's own Startup folder, which is how "Start with Windows" works.
 *
 * They run the installed Java. If update-monday.cmd has installed the everyday copy
 * (%USERPROFILE%\Monday), they always start that one, never the code that is being worked on.
 * Otherwise they use the module path this copy was started with.
 * (An own Monday.exe would be nicer, but Windows may block programs without a paid signature.)
 */
public final class Shortcuts {

    private static final Path STARTUP = Path.of(System.getProperty("monday.startup",
            System.getenv("APPDATA") + "\\Microsoft\\Windows\\Start Menu\\Programs\\Startup"), "Monday.lnk");

    private static final String MODULES = System.getProperty("jdk.module.path", "");

    /** The everyday copy that update-monday.cmd installs. */
    private static final Path INSTALLED = Path.of(System.getProperty("monday.install",
            System.getProperty("user.home") + "\\Monday"));

    private Shortcuts() {
    }

    /** False if this copy was started in an unusual way, which a shortcut couldn't repeat. */
    public static boolean areAvailable() {
        return isInstalled() || !MODULES.isEmpty();
    }

    private static boolean isInstalled() {
        return Files.exists(INSTALLED.resolve("start.args"));
    }

    public static boolean startsWithWindows() {
        return Files.exists(STARTUP);
    }

    public static void setStartWithWindows(boolean start) throws IOException {
        if (start) {
            create(STARTUP, "--tray");
        } else {
            Files.deleteIfExists(STARTUP);
        }
    }

    public static void putOnDesktop() throws IOException {
        // Windows knows where the desktop is; with OneDrive it isn't in the usual place.
        create(Path.of(System.getProperty("monday.desktop", "DESKTOP"), "Monday.lnk"), "");
    }

    private static void create(Path shortcut, String argument) throws IOException {
        Path folder = isInstalled() ? INSTALLED : StickerStorage.dataFolder();
        Files.createDirectories(folder);

        // The module path is too long for a shortcut, so java reads it from a file ("java @file").
        Path options = folder.resolve("start.args");
        if (!isInstalled()) {
            Files.writeString(options, "--enable-native-access=javafx.graphics\n"
                    + "--module-path \"" + MODULES.replace('\\', '/') + "\"\n"
                    + "--module com.example.app/com.example.app.MainApp\n",
                    Charset.forName(System.getProperty("native.encoding")));
        }
        Path icon = folder.resolve("monday.ico");
        try (InputStream picture = Shortcuts.class.getResourceAsStream("/com/example/app/ui/monday.ico")) {
            Files.copy(picture, icon, StandardCopyOption.REPLACE_EXISTING);
        }

        // Java can't write .lnk files, so Windows does it. The paths travel as environment
        // variables, which avoids any trouble with spaces or quotes in them.
        ProcessBuilder command = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                "$ErrorActionPreference = 'Stop';"
                        + "$to = $env:MONDAY_LNK -replace '^DESKTOP', [Environment]::GetFolderPath('Desktop');"
                        + "$s = (New-Object -ComObject WScript.Shell).CreateShortcut($to);"
                        + "$s.TargetPath = $env:MONDAY_JAVA; $s.Arguments = $env:MONDAY_ARGS;"
                        + "$s.IconLocation = $env:MONDAY_ICON; $s.Save()");
        command.environment().put("MONDAY_LNK", shortcut.toString());
        command.environment().put("MONDAY_JAVA", Path.of(System.getProperty("java.home"), "bin", "javaw.exe").toString());
        command.environment().put("MONDAY_ARGS", ("\"@" + options.toAbsolutePath() + "\" " + argument).strip());
        command.environment().put("MONDAY_ICON", icon.toAbsolutePath().toString());
        command.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        try {
            Process process = command.start();
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroy();
                throw new IOException("Windows took too long.");
            }
            if (process.exitValue() != 0) {
                throw new IOException("Windows did not create the shortcut.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
