package ru.example.network;

import java.util.Locale;
import java.util.regex.Pattern;

public final class ChatProtocol {
    public static final int DEFAULT_PORT = 8189;
    public static final int MAX_NAME = 32;
    public static final int MAX_MESSAGE = 4000;
    public static final String VERSION = "3";
    public static final String HELLO = "HELLO";
    public static final String WELCOME = "WELCOME";
    public static final String PRESENCE = "PRESENCE";
    public static final String REMOVE = "REMOVE";
    public static final String GROUP = "GROUP";
    public static final String DIRECT = "DIRECT";
    public static final String INVITE = "INVITE";
    public static final String FAILURE = "ERROR";
    private static final String SEPARATOR = "\t";
    private static final Pattern FIELD_SEPARATOR = Pattern.compile(SEPARATOR);

    private ChatProtocol() { }

    public enum Game {
        CS2("CS2"),
        ARENA_BREAKOUT_INFINITE("Arena Breakout: Infinite"),
        TARKOV("Escape from Tarkov"),
        RUST("Rust"),
        MINECRAFT("Minecraft"),
        PUBG("PUBG");

        private final String title;

        Game(String title) { this.title = title; }

        public String title() { return title; }

        public static Game fromCode(String code) {
            for (Game game : values()) {
                if (game.name().equals(code)) return game;
            }
            return null;
        }
    }

    public static String line(String... fields) {
        return String.join(SEPARATOR, fields);
    }

    public static String[] fields(String line) {
        return FIELD_SEPARATOR.split(line, -1);
    }

    public static String userKey(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public static boolean validName(String name) {
        return validText(name, MAX_NAME) && name.codePoints().anyMatch(Character::isLetterOrDigit);
    }

    public static boolean validMessage(String text) {
        return validText(text, MAX_MESSAGE);
    }

    private static boolean validText(String value, int limit) {
        return !value.isBlank() && value.length() <= limit
                && value.codePoints().noneMatch(character -> Character.isISOControl(character)
                        || character == '\u2028' || character == '\u2029');
    }
}
