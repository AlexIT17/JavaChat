package ru.example.network;

import java.io.IOException;

public interface TCPConnectionListener {
    void onReceiveString(TCPConnection connection, String value);
    void onDisconnect(TCPConnection connection);
    void onException(TCPConnection connection, IOException error);
}
