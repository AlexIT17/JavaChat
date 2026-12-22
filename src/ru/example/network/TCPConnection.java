package ru.example.network;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TCPConnection implements AutoCloseable {
    public static final int MAX_LINE_LENGTH = 4096;

    private final Socket socket;
    private final TCPConnectionListener listener;
    private final BufferedReader input;
    private final BufferedWriter output;
    private final BlockingQueue<String> outgoing = new ArrayBlockingQueue<>(128);
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Thread reader;
    private final Thread writer;

    public TCPConnection(TCPConnectionListener listener, Socket socket) throws IOException {
        this.socket = socket;
        this.listener = listener;
        try {
            input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        } catch (IOException error) {
            socket.close();
            throw error;
        }
        reader = new Thread(this::read, "chat-reader");
        writer = new Thread(this::write, "chat-writer");
    }

    public static TCPConnection connect(TCPConnectionListener listener, String host, int port) throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), 4000);
            return new TCPConnection(listener, socket);
        } catch (IOException | RuntimeException error) {
            socket.close();
            throw error;
        }
    }

    public void start() {
        writer.start();
        reader.start();
    }

    public void disableReadTimeout() throws IOException {
        socket.setSoTimeout(0);
    }

    public boolean sendString(String line) {
        if (closed.get()) return false;
        if (outgoing.offer(line)) return true;
        close();
        return false;
    }

    private void read() {
        try {
            StringBuilder line = new StringBuilder();
            int character;
            while ((character = input.read()) != -1) {
                if (character == '\n') {
                    int length = line.length();
                    if (length > 0 && line.charAt(length - 1) == '\r') line.setLength(length - 1);
                    listener.onReceiveString(this, line.toString());
                    line.setLength(0);
                    continue;
                }
                if (line.length() >= MAX_LINE_LENGTH
                        && (line.length() > MAX_LINE_LENGTH || character != '\r')) {
                    throw new IOException("Слишком длинная строка");
                }
                line.append((char) character);
            }
        } catch (IOException error) {
            if (!closed.get()) listener.onException(this, error);
        } finally {
            close();
            listener.onDisconnect(this);
        }
    }

    private void write() {
        try {
            while (!closed.get()) {
                output.write(outgoing.take());
                output.write('\n');
                output.flush();
            }
        } catch (IOException error) {
            if (!closed.get()) listener.onException(this, error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } finally {
            close();
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        writer.interrupt();
        try {
            socket.close();
        } catch (IOException error) {
            listener.onException(this, error);
        }
    }
}
