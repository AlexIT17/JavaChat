package ru.example.chat.server;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class ServerProcess {
    private ServerProcess() { }

    static Path record(int port) throws IOException {
        Path target = processFile(port);
        ProcessHandle process = ProcessHandle.current();
        Instant started = process.info().startInstant()
                .orElseThrow(() -> new IOException("Не удалось определить время запуска процесса"));
        Path temporary = Files.createTempFile(target.getParent(), "chat-server-", ".tmp");
        try {
            Files.write(temporary, List.of(Long.toString(process.pid()), started.toString()));
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return stopFile(port, process.pid(), started);
    }

    static void stop(int port) throws IOException {
        List<String> identity;
        try {
            identity = Files.readAllLines(processFile(port));
        } catch (NoSuchFileException error) {
            System.out.println("Сервер на порту " + port + " не запущен из этой папки.");
            return;
        }
        if (identity.size() != 2) throw new IOException("Файл состояния сервера повреждён");
        long pid;
        Instant started;
        try {
            pid = Long.parseLong(identity.get(0));
            started = Instant.parse(identity.get(1));
        } catch (NumberFormatException | DateTimeParseException error) {
            throw new IOException("Файл состояния сервера повреждён", error);
        }
        ProcessHandle process = ProcessHandle.of(pid)
                .filter(handle -> handle.info().startInstant().filter(started::equals).isPresent())
                .orElse(null);
        if (process == null) {
            System.out.println("Сервер на порту " + port + " уже остановлен.");
            return;
        }

        Path request = stopFile(port, pid, started);
        try {
            Files.createFile(request);
        } catch (FileAlreadyExistsException ignored) {
            // Another invocation has already requested shutdown.
        }
        try {
            process.onExit().get(5, TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Ожидание остановки прервано", error);
        } catch (ExecutionException | TimeoutException error) {
            throw new IOException("Процесс не подтвердил остановку", error);
        } finally {
            if (!process.isAlive()) Files.deleteIfExists(request);
        }
        System.out.println("Сервер на порту " + port + " остановлен.");
    }

    private static Path processFile(int port) {
        Path directory = Path.of(System.getProperty("chat.home", ".")).toAbsolutePath().normalize();
        return directory.resolve(".chat-server-" + port + ".pid");
    }

    private static Path stopFile(int port, long pid, Instant started) {
        String fileName = ".chat-server-" + port + "-" + pid + "-" + started.toEpochMilli() + ".stop";
        return processFile(port).resolveSibling(fileName);
    }
}
