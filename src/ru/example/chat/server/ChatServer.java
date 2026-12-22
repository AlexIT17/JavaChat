package ru.example.chat.server;

import ru.example.network.TCPConnection;
import ru.example.network.TCPConnectionListener;

import static ru.example.network.ChatProtocol.*;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ChatServer implements TCPConnectionListener {
    private static final int MAX_CLIENTS = 32;
    private static final int MAX_USERS = 96;

    private final Map<TCPConnection, User> clients = new LinkedHashMap<>();
    private final Map<String, User> users = new LinkedHashMap<>();

    private static final class User {
        final String name;
        final String key;
        final String entered;
        TCPConnection connection;

        User(String name, TCPConnection connection) {
            this.name = name;
            this.key = userKey(name);
            this.entered = timestamp();
            this.connection = connection;
        }

        String presence() {
            return line(PRESENCE, name, connection == null ? "0" : "1", entered);
        }
    }

    public static void main(String[] args) {
        boolean stop = args.length > 0 && args[0].equals("--stop");
        try {
            int portIndex = stop ? 1 : 0;
            int port = args.length <= portIndex ? DEFAULT_PORT : Integer.parseInt(args[portIndex]);
            if (port < 1 || port > 65535) throw new IllegalArgumentException("Порт должен быть от 1 до 65535");
            if (stop) {
                ServerProcess.stop(port);
            } else {
                new ChatServer().run(port);
            }
        } catch (IOException | IllegalArgumentException error) {
            String action = stop ? "остановить" : "запустить";
            System.err.println("Не удалось " + action + " сервер: " + error.getMessage());
            System.exit(1);
        }
    }

    private void run(int port) throws IOException {
        try (ServerSocket server = new ServerSocket(port)) {
            server.setSoTimeout(250);
            Path stopRequest = ServerProcess.record(port);
            System.out.println("Сервер слушает TCP-порт " + port + ". Для остановки запустите Stop-server.cmd или нажмите Ctrl+C.");
            try {
                while (!Files.exists(stopRequest)) {
                    Socket socket;
                    try {
                        socket = server.accept();
                    } catch (SocketTimeoutException timeout) {
                        continue;
                    }
                    try {
                        register(socket);
                    } catch (IOException error) {
                        System.err.println("Не удалось принять клиента: " + error.getMessage());
                    }
                }
            } finally {
                closeClients();
            }
        }
    }

    private synchronized void closeClients() {
        clients.keySet().forEach(TCPConnection::close);
        clients.clear();
    }

    private synchronized void register(Socket socket) throws IOException {
        if (clients.size() >= MAX_CLIENTS) {
            socket.close();
            return;
        }
        socket.setSoTimeout(15_000);
        TCPConnection connection = new TCPConnection(this, socket);
        clients.put(connection, null);
        connection.start();
    }

    @Override
    public synchronized void onReceiveString(TCPConnection connection, String value) {
        if (!clients.containsKey(connection)) return;
        String[] parts = fields(value);
        User sender = clients.get(connection);
        if (sender == null) {
            join(connection, parts);
            return;
        }
        if (parts.length == 2 && GROUP.equals(parts[0]) && validMessage(parts[1])) {
            broadcast(line(GROUP, sender.name, timestamp(), parts[1]));
        } else if (parts.length == 3 && DIRECT.equals(parts[0]) && validMessage(parts[2])) {
            sendDirect(sender, DIRECT, parts[1], parts[2]);
        } else if (parts.length == 3 && INVITE.equals(parts[0]) && Game.fromCode(parts[2]) != null) {
            sendDirect(sender, INVITE, parts[1], parts[2]);
        } else {
            sendError(connection, "Неверная команда или недопустимый текст сообщения.");
        }
    }

    private void join(TCPConnection connection, String[] parts) {
        if (parts.length != 3 || !HELLO.equals(parts[0]) || !VERSION.equals(parts[1])) {
            sendError(connection, "Для подключения нужна обновлённая версия JavaChat.");
            return;
        }
        String name = parts[2].strip();
        if (!validName(name)) {
            sendError(connection, "Имя должно содержать букву или цифру и занимать до 32 символов.");
            return;
        }
        String key = userKey(name);
        User previous = users.get(key);
        if (previous != null && previous.connection != null) {
            sendError(connection, "Это имя уже используется. Введите другое имя.");
            return;
        }
        try {
            connection.disableReadTimeout();
        } catch (IOException error) {
            connection.close();
            return;
        }
        if (previous == null && users.size() >= MAX_USERS) removeOldestOffline();
        User user = new User(name, connection);
        users.remove(user.key);
        users.put(user.key, user);
        clients.put(connection, user);
        connection.sendString(line(WELCOME, user.name));
        users.values().forEach(other -> connection.sendString(other.presence()));
        clients.forEach((peer, current) -> {
            if (peer != connection && current != null) peer.sendString(user.presence());
        });
    }

    private void removeOldestOffline() {
        Iterator<User> iterator = users.values().iterator();
        while (iterator.hasNext()) {
            User user = iterator.next();
            if (user.connection == null) {
                iterator.remove();
                broadcast(line(REMOVE, user.name));
                return;
            }
        }
    }

    private void sendDirect(User sender, String kind, String recipientName, String value) {
        User recipient = users.get(userKey(recipientName));
        if (recipient == sender) {
            sendError(sender.connection, "Выберите другого участника.");
            return;
        }
        String item = INVITE.equals(kind) ? "Приглашение" : "Сообщение";
        if (recipient == null || recipient.connection == null) {
            sendError(sender.connection, "Участник сейчас не в сети. " + item + " не отправлено.");
            return;
        }
        String message = line(kind, sender.name, recipient.name, timestamp(), value);
        if (recipient.connection.sendString(message)) {
            sender.connection.sendString(message);
        } else {
            sendError(sender.connection, "Участник отключился. " + item + " не отправлено.");
        }
    }

    @Override
    public synchronized void onDisconnect(TCPConnection connection) {
        User user = clients.remove(connection);
        if (user == null) return;
        user.connection = null;
        broadcast(user.presence());
    }

    @Override
    public void onException(TCPConnection connection, IOException error) {
        if (!(error instanceof SocketTimeoutException)) {
            System.err.println("Ошибка соединения: " + error.getMessage());
        }
    }

    private void broadcast(String line) {
        clients.forEach((connection, user) -> {
            if (user != null) connection.sendString(line);
        });
    }

    private static void sendError(TCPConnection connection, String message) {
        connection.sendString(line(FAILURE, message));
    }

    private static String timestamp() {
        return Long.toString(Instant.now().toEpochMilli());
    }
}
