package ru.example.chat.client;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SteamLauncher {
    private static final Pattern REGISTRY_VALUE = Pattern.compile("(?im)^\\s*SteamExe\\s+REG_SZ\\s+(.+)$");

    private SteamLauncher() { }

    static void launch() throws IOException {
        Path executable = findExecutable();
        new ProcessBuilder(executable.toString()).directory(executable.getParent().toFile()).start();
    }

    static Path findExecutable() throws IOException {
        for (String folder : new String[]{"ProgramFiles(x86)", "ProgramFiles"}) {
            String root = System.getenv(folder);
            if (root == null) continue;
            Path standard = Path.of(root, "Steam", "Steam.exe");
            if (Files.isRegularFile(standard)) return standard;
        }
        Path registered = registeredExecutable();
        if (registered != null) return registered;
        throw new IOException("Steam.exe не найден");
    }

    private static Path registeredExecutable() throws IOException {
        String root = System.getenv("SystemRoot");
        if (root == null) return null;
        Path reg = Path.of(root, "System32", "reg.exe");
        Process query = new ProcessBuilder(reg.toString(), "query", "HKCU\\Software\\Valve\\Steam", "/v", "SteamExe")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (!query.waitFor(2, TimeUnit.SECONDS) || query.exitValue() != 0) return null;
            Charset charset = Charset.forName(System.getProperty("native.encoding", Charset.defaultCharset().name()));
            Matcher lookup = REGISTRY_VALUE.matcher(new String(query.getInputStream().readAllBytes(), charset));
            if (!lookup.find()) return null;
            Path candidate = Path.of(lookup.group(1).strip());
            return candidate.isAbsolute() && "Steam.exe".equalsIgnoreCase(candidate.getFileName().toString())
                    && Files.isRegularFile(candidate) ? candidate : null;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Поиск Steam прерван", error);
        } catch (InvalidPathException error) {
            return null;
        } finally {
            if (query.isAlive()) query.destroy();
        }
    }
}
