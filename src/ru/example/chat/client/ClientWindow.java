package ru.example.chat.client;

import ru.example.network.TCPConnection;
import ru.example.network.TCPConnectionListener;

import javax.swing.*;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import static ru.example.chat.client.ChatTheme.*;
import static ru.example.network.ChatProtocol.*;

public final class ClientWindow extends JFrame implements TCPConnectionListener {
    private static final long serialVersionUID = 1L;
    private static final String ROOM = "";
    private static final int MESSAGE_HISTORY = 100;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter LOGIN = DateTimeFormatter.ofPattern("dd MMM, HH:mm", Locale.forLanguageTag("ru"))
            .withZone(ZoneId.systemDefault());
    private static final String[] SMILES = {"😀", "😂", "😊", "😉", "😍", "😎", "😭", "🤔",
            "👍", "👏", "🙌", "🤝", "❤️", "✨", "🔥", "🎉", "☕", "🌙", "💬", "🚀"};

    private final JTextField host = field("127.0.0.1", 13);
    private final JTextField port = field(Integer.toString(DEFAULT_PORT), 5);
    private final JTextField nickname = field("Гость", 13);
    private final JButton connectButton = button("Подключиться", true);
    private final JButton roomButton = button("#  Общий чат", false);
    private final JButton sendButton = button("Отправить", true);
    private final JButton emojiButton = button("☺  Смайлики", false);
    private final JButton inviteButton = button("Пригласить друга", false);
    private final JLabel status = label("●  Нет подключения", 12, MUTED, false);
    private final JLabel onlineCount = label("В сети  0", 12, GREEN, true);
    private final JLabel heading = label("Общий чат", 26, TEXT, true);
    private final JLabel detail = label("Сообщение увидят все участники в сети", 13, MUTED, false);
    private final JLabel rosterEmpty = label("Участники появятся после входа", 11, MUTED, false);
    private final JLabel emptyTitle = label("Здесь пока тихо", 22, TEXT, true);
    private final JLabel emptyText = label("Подключитесь, чтобы начать общение", 14, MUTED, false);
    private final JTextPane log = new JTextPane();
    private final JTextField message = field("", 0);
    private final DefaultListModel<Person> roster = new DefaultListModel<>();
    private final JList<Person> contacts = new JList<>(roster);
    private final JPanel conversation = panel(new CardLayout(), BASE);

    private transient final Map<String, Person> people = new HashMap<>();
    private transient final Map<String, ThreadHistory> histories = new HashMap<>();
    private transient TCPConnection connection;
    private transient Timer handshake;
    private String self = ROOM;
    private String selected = ROOM;
    private String selectedName = "";
    private String failure;
    private boolean connected;
    private boolean refreshingContacts;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ClientWindow(args).setVisible(true));
    }

    private ClientWindow(String[] args) {
        super("Пульс · JavaChat");
        if (args.length > 0) host.setText(args[0]);
        if (args.length > 1) port.setText(args[1]);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (connection != null) connection.close();
            }
        });

        JPanel content = panel(new BorderLayout(), BASE);
        content.add(connectionBar(), BorderLayout.NORTH);
        content.add(sidebar(), BorderLayout.WEST);
        content.add(chatArea(), BorderLayout.CENTER);
        setContentPane(content);
        setMinimumSize(new Dimension(810, 535));
        setSize(1040, 690);
        setLocationByPlatform(true);

        connectButton.addActionListener(event -> toggleConnection());
        roomButton.addActionListener(event -> selectChat(ROOM, ""));
        contacts.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting() || refreshingContacts) return;
            Person person = contacts.getSelectedValue();
            if (person != null) selectChat(person.key, person.name);
        });
        sendButton.addActionListener(event -> send());
        message.addActionListener(event -> send());
        emojiButton.addActionListener(event -> showEmojis());
        inviteButton.addActionListener(event -> openGameInvite());
        renderChat();
    }

    private JPanel connectionBar() {
        JPanel bar = panel(new BorderLayout(12, 0), SIDE);
        bar.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                BorderFactory.createEmptyBorder(13, 20, 13, 20)));
        bar.add(label("Пульс", 23, ACCENT, true), BorderLayout.WEST);
        JPanel form = panel(new FlowLayout(FlowLayout.TRAILING, 9, 0), SIDE);
        form.add(fieldGroup("Сервер", host));
        form.add(fieldGroup("Порт", port));
        form.add(fieldGroup("Имя", nickname));
        form.add(connectButton);
        bar.add(form, BorderLayout.CENTER);
        return bar;
    }

    private static JPanel fieldGroup(String title, JTextField input) {
        JPanel panel = panel(new BorderLayout(0, 4), SIDE);
        JLabel caption = label(title, 11, MUTED, true);
        caption.setLabelFor(input);
        panel.add(caption, BorderLayout.NORTH);
        panel.add(input, BorderLayout.CENTER);
        return panel;
    }

    private JPanel sidebar() {
        JPanel side = panel(new BorderLayout(0, 12), SIDE);
        side.setPreferredSize(new Dimension(255, 0));
        side.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER),
                BorderFactory.createEmptyBorder(16, 13, 16, 13)));

        JPanel top = panel(new BorderLayout(0, 18), SIDE);
        roomButton.setHorizontalAlignment(SwingConstants.LEADING);
        top.add(roomButton, BorderLayout.NORTH);
        JPanel title = panel(new BorderLayout(), SIDE);
        title.add(label("Участники", 13, TEXT, true), BorderLayout.WEST);
        title.add(onlineCount, BorderLayout.EAST);
        top.add(title, BorderLayout.SOUTH);
        side.add(top, BorderLayout.NORTH);

        contacts.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        contacts.setFixedCellHeight(64);
        contacts.setBackground(SIDE);
        contacts.setCellRenderer(new PersonRenderer());
        contacts.getAccessibleContext().setAccessibleName("Личные диалоги и статусы участников");
        JPanel peoplePanel = panel(new BorderLayout(0, 8), SIDE);
        peoplePanel.add(rosterEmpty, BorderLayout.NORTH);
        peoplePanel.add(scroll(contacts, SIDE), BorderLayout.CENTER);
        side.add(peoplePanel, BorderLayout.CENTER);
        return side;
    }

    private JPanel chatArea() {
        JPanel area = panel(new BorderLayout(), BASE);
        JPanel header = panel(new BorderLayout(0, 4), BASE);
        header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                BorderFactory.createEmptyBorder(20, 24, 16, 24)));
        JPanel titles = panel(new BorderLayout(0, 4), BASE);
        titles.add(heading, BorderLayout.NORTH);
        titles.add(detail, BorderLayout.SOUTH);
        header.add(titles, BorderLayout.CENTER);
        JPanel invite = panel(new FlowLayout(FlowLayout.TRAILING, 0, 0), BASE);
        inviteButton.setForeground(ACCENT);
        invite.add(inviteButton);
        header.add(invite, BorderLayout.EAST);
        area.add(header, BorderLayout.NORTH);

        log.setEditable(false);
        log.setFont(BODY);
        log.setBackground(BASE);
        log.setForeground(TEXT);
        log.setSelectionColor(ACTIVE);
        log.setBorder(BorderFactory.createEmptyBorder(18, 24, 6, 24));
        log.getAccessibleContext().setAccessibleName("История выбранного диалога");
        conversation.add(scroll(log, BASE), "messages");
        JPanel empty = panel(new GridBagLayout(), BASE);
        JPanel description = panel(new GridLayout(2, 1, 0, 4), BASE);
        emptyTitle.setHorizontalAlignment(SwingConstants.CENTER);
        emptyText.setHorizontalAlignment(SwingConstants.CENTER);
        description.add(emptyTitle);
        description.add(emptyText);
        empty.add(description);
        conversation.add(empty, "empty");
        area.add(conversation, BorderLayout.CENTER);

        JPanel bottom = panel(new BorderLayout(0, 9), BASE);
        bottom.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, BORDER),
                BorderFactory.createEmptyBorder(13, 20, 13, 20)));
        JPanel composer = panel(new BorderLayout(9, 0), BASE);
        message.getAccessibleContext().setAccessibleName("Текст сообщения");
        composer.add(message, BorderLayout.CENTER);
        JPanel actions = panel(new GridLayout(1, 2, 8, 0), BASE);
        actions.add(emojiButton);
        actions.add(sendButton);
        composer.add(actions, BorderLayout.EAST);
        bottom.add(composer, BorderLayout.CENTER);
        bottom.add(status, BorderLayout.SOUTH);
        area.add(bottom, BorderLayout.SOUTH);
        return area;
    }

    private void toggleConnection() {
        if (connection != null) {
            failure = null;
            connectButton.setEnabled(false);
            connection.close();
            return;
        }
        final String address = host.getText().strip();
        final String name = nickname.getText().strip();
        final int serverPort;
        try {
            serverPort = Integer.parseInt(port.getText().strip());
            if (serverPort < 1 || serverPort > 65535) throw new NumberFormatException();
        } catch (NumberFormatException error) {
            notice("Укажите порт от 1 до 65535.", RED);
            return;
        }
        if (address.isEmpty() || !validName(name)) {
            notice("Укажите адрес и имя до 32 символов с буквой или цифрой.", RED);
            return;
        }

        setConnectionControls(true);
        connectButton.setEnabled(false);
        failure = null;
        notice("Подключение к " + address + "…", ACCENT);
        new SwingWorker<TCPConnection, Void>() {
            @Override
            protected TCPConnection doInBackground() throws IOException {
                return TCPConnection.connect(ClientWindow.this, address, serverPort);
            }

            @Override
            protected void done() {
                try {
                    connection = get();
                    connection.sendString(line(HELLO, VERSION, name));
                    connection.start();
                    handshake = new Timer(5000, event -> rejectLogin("Сервер не ответил. Проверьте версию JavaChat."));
                    handshake.setRepeats(false);
                    handshake.start();
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    setConnectionControls(false);
                    notice("Подключение прервано.", RED);
                } catch (ExecutionException error) {
                    setConnectionControls(false);
                    notice("Не удалось подключиться. Проверьте адрес, порт и запуск сервера.", RED);
                }
            }
        }.execute();
    }

    private void setConnectionControls(boolean locked) {
        host.setEditable(!locked);
        port.setEditable(!locked);
        nickname.setEditable(!locked);
        connectButton.setText(connected ? "Отключиться" : "Подключиться");
        connectButton.setEnabled(!locked || connected);
    }

    private void notice(String text, Color color) {
        status.setText("●  " + text);
        status.setForeground(color);
    }

    private void send() {
        String text = message.getText().strip();
        if (!sendAllowed() || text.isEmpty()) return;
        if (!validMessage(text)) {
            notice("Введите одну строку длиной до " + MAX_MESSAGE + " символов.", RED);
            return;
        }
        String outgoing = selected.equals(ROOM) ? line(GROUP, text) : line(DIRECT, selectedName, text);
        if (connection.sendString(outgoing)) {
            message.setText("");
            notice("В сети · " + nickname.getText().strip(), GREEN);
        }
    }

    private void showEmojis() {
        JPopupMenu popup = new JPopupMenu();
        popup.setBorder(BorderFactory.createLineBorder(BORDER));
        JPanel grid = panel(new GridLayout(4, 5, 5, 5), SIDE);
        grid.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        for (String emoji : SMILES) {
            JButton choice = button(emoji, false);
            choice.setFont(EMOJI);
            choice.setToolTipText("Вставить " + emoji);
            choice.addActionListener(event -> {
                popup.setVisible(false);
                if (sendAllowed()) {
                    message.replaceSelection(emoji);
                    message.requestFocusInWindow();
                }
            });
            grid.add(choice);
        }
        popup.add(grid);
        popup.show(emojiButton, 0, -popup.getPreferredSize().height - 5);
    }

    private void openGameInvite() {
        if (!connected) return;
        List<String> online = people.values().stream()
                .filter(person -> person.online && !self.equals(person.key))
                .map(person -> person.name)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
        if (online.isEmpty()) {
            notice("В сети пока нет других участников.", ACCENT);
            return;
        }
        Person current = people.get(selected);
        String selection = current != null && current.online ? current.name : "";
        new GameInviteDialog(this, online, selection, this::sendGameInvite).setVisible(true);
    }

    private void sendGameInvite(String name, Game game) {
        Person recipient = people.get(userKey(name));
        if (!connected || recipient == null || !recipient.online) {
            notice("Участник сейчас не в сети. Приглашение не отправлено.", RED);
            return;
        }
        if (connection.sendString(line(INVITE, recipient.name, game.name()))) {
            selectChat(recipient.key, recipient.name);
            notice("В сети · " + nickname.getText().strip(), GREEN);
        }
    }

    private void selectChat(String key, String name) {
        history(selected).draft = message.getText();
        selected = key;
        selectedName = name;
        ThreadHistory next = history(key);
        message.setText(next.draft);
        next.unread = 0;
        refreshContacts();
        renderChat();
        if (sendAllowed()) message.requestFocusInWindow();
    }

    private void refreshContacts() {
        refreshingContacts = true;
        try {
            roster.clear();
            people.values().stream().filter(person -> !self.equals(person.key))
                    .sorted(Comparator.comparing((Person person) -> !person.online)
                            .thenComparing(person -> person.name, String.CASE_INSENSITIVE_ORDER))
                    .forEach(roster::addElement);
            int current = -1;
            for (int i = 0; i < roster.size(); i++) {
                if (roster.get(i).key.equals(selected)) current = i;
            }
            contacts.setSelectedIndex(current);
        } finally {
            refreshingContacts = false;
        }
        long count = people.values().stream().filter(person -> person.online).count();
        onlineCount.setText("В сети  " + count);
        rosterEmpty.setVisible(roster.isEmpty());
        rosterEmpty.setText(connected ? "Другие участники пока не заходили" : "Участники появятся после входа");
        int unread = history(ROOM).unread;
        roomButton.setText("#  Общий чат" + (unread == 0 ? "" : "   ·   " + unread));
        roomButton.setForeground(selected.equals(ROOM) ? ACCENT : TEXT);
    }

    private ThreadHistory history(String key) {
        return histories.computeIfAbsent(key, ignored -> new ThreadHistory());
    }

    private boolean sendAllowed() {
        Person peer = people.get(selected);
        return connected && (selected.equals(ROOM) || peer != null && peer.online);
    }

    private void updateChatHeader() {
        Person peer = people.get(selected);
        boolean group = selected.equals(ROOM);
        heading.setText(group ? "Общий чат" : peer == null ? selectedName : peer.name);
        detail.setText(group ? "Сообщение увидят все участники в сети"
                : peer == null ? "Личный диалог · участник вне сети"
                : "Личный диалог · " + (peer.online ? "В сети" : "Вне сети") + " · Вход " + LOGIN.format(peer.entered));
        detail.setForeground(!group && peer != null && peer.online ? GREEN : MUTED);
        boolean canSend = sendAllowed();
        message.setEnabled(canSend);
        sendButton.setEnabled(canSend);
        emojiButton.setEnabled(canSend);
        inviteButton.setEnabled(connected);
        emptyTitle.setText(group ? "Здесь пока тихо" : "Личный диалог");
        emptyText.setText(!connected ? "Подключитесь, чтобы начать общение"
                : canSend ? "Напишите первое сообщение" : "Участник сейчас вне сети");
    }

    private void renderChat() {
        updateChatHeader();
        log.setText("");
        history(selected).messages.forEach(this::appendMessage);
        showHistory();
    }

    private void showHistory() {
        ((CardLayout) conversation.getLayout()).show(conversation,
                history(selected).messages.isEmpty() ? "empty" : "messages");
        log.setCaretPosition(log.getDocument().getLength());
    }

    private void appendMessage(ChatMessage entry) {
        StyledDocument document = log.getStyledDocument();
        boolean mine = self.equals(userKey(entry.from));
        SimpleAttributeSet name = textStyle(mine ? ACCENT : GREEN, 13, true);
        SimpleAttributeSet time = textStyle(MUTED, 12, false);
        SimpleAttributeSet body = textStyle(TEXT, 15, false);
        SimpleAttributeSet paragraphs = new SimpleAttributeSet();
        StyleConstants.setSpaceBelow(paragraphs, 14);
        try {
            document.insertString(document.getLength(), (mine ? "Вы" : entry.from) + "   ", name);
            document.insertString(document.getLength(), CLOCK.format(entry.sent) + "\n", time);
            int start = document.getLength();
            if (entry.game != null) {
                SimpleAttributeSet action = new SimpleAttributeSet();
                StyleConstants.setComponent(action, new InvitationCard(entry.game, mine, this::openSteam));
                document.insertString(start, " ", action);
                document.insertString(document.getLength(), "\n", body);
            } else {
                document.insertString(start, entry.text + "\n", body);
            }
            document.setParagraphAttributes(document.getLength() - 1, 0, paragraphs, false);
        } catch (javax.swing.text.BadLocationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void openSteam(JButton control) {
        control.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                SteamLauncher.launch();
                return null;
            }

            @Override
            protected void done() {
                control.setEnabled(true);
                try {
                    get();
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    notice("Не удалось открыть Steam. Проверьте, установлен ли он на этом компьютере.", RED);
                }
            }
        }.execute();
    }

    private static SimpleAttributeSet textStyle(Color color, int size, boolean bold) {
        SimpleAttributeSet style = new SimpleAttributeSet();
        StyleConstants.setForeground(style, color);
        StyleConstants.setFontFamily(style, Font.DIALOG);
        StyleConstants.setFontSize(style, size);
        StyleConstants.setBold(style, bold);
        return style;
    }

    private void receiveMessage(String key, ChatMessage entry) {
        ThreadHistory thread = history(key);
        boolean full = thread.messages.size() >= MESSAGE_HISTORY;
        if (full) thread.messages.removeFirst();
        thread.messages.addLast(entry);
        if (selected.equals(key)) {
            if (full) renderChat();
            else {
                appendMessage(entry);
                showHistory();
            }
        } else if (!self.equals(userKey(entry.from))) {
            if (thread.unread < 999) thread.unread++;
            if (key.equals(ROOM)) refreshContacts();
            else contacts.repaint();
        }
    }

    private void finishLogin(String name) {
        if (handshake != null) handshake.stop();
        connected = true;
        self = userKey(name);
        selected = ROOM;
        selectedName = "";
        people.clear();
        histories.clear();
        message.setText("");
        setConnectionControls(true);
        refreshContacts();
        renderChat();
        notice("В сети · " + name, GREEN);
        message.requestFocusInWindow();
    }

    private void rejectLogin(String reason) {
        failure = reason;
        if (connection != null) connection.close();
    }

    @Override
    public void onReceiveString(TCPConnection source, String value) {
        SwingUtilities.invokeLater(() -> {
            if (source != connection) return;
            String[] parts = fields(value);
            if (!connected) {
                if (parts.length == 2 && WELCOME.equals(parts[0])) finishLogin(parts[1]);
                else if (parts.length == 2 && FAILURE.equals(parts[0])) rejectLogin(parts[1]);
                else rejectLogin("Нужна обновлённая версия сервера JavaChat.");
                return;
            }
            try {
                handleServerMessage(parts);
            } catch (NumberFormatException error) {
                rejectLogin("Сервер отправил сообщение в неизвестном формате.");
            }
        });
    }

    private void handleServerMessage(String[] parts) {
        if (parts.length == 4 && PRESENCE.equals(parts[0])) {
            Person person = new Person(parts[1], "1".equals(parts[2]), time(parts[3]));
            people.put(person.key, person);
            refreshContacts();
            updateChatHeader();
        } else if (parts.length == 2 && REMOVE.equals(parts[0])) {
            String key = userKey(parts[1]);
            people.remove(key);
            if (!key.equals(selected)) histories.remove(key);
            refreshContacts();
            updateChatHeader();
        } else if (parts.length == 4 && GROUP.equals(parts[0])) {
            receiveMessage(ROOM, new ChatMessage(parts[1], time(parts[2]), parts[3]));
        } else if (parts.length == 5 && (DIRECT.equals(parts[0]) || INVITE.equals(parts[0]))) {
            String peer = self.equals(userKey(parts[1])) ? parts[2] : parts[1];
            if (DIRECT.equals(parts[0])) {
                receiveMessage(userKey(peer), new ChatMessage(parts[1], time(parts[3]), parts[4]));
            } else {
                Game game = Game.fromCode(parts[4]);
                if (game != null) {
                    receiveMessage(userKey(peer), new ChatMessage(parts[1], time(parts[3]), game.title(), game));
                }
            }
        } else if (parts.length == 2 && FAILURE.equals(parts[0])) {
            notice(parts[1], RED);
        }
    }

    @Override
    public void onDisconnect(TCPConnection source) {
        SwingUtilities.invokeLater(() -> {
            if (source != connection) return;
            if (handshake != null) handshake.stop();
            connection = null;
            if (!connected && failure == null) failure = "Сервер не принял подключение. Проверьте версию JavaChat.";
            connected = false;
            people.replaceAll((key, person) -> new Person(person.name, false, person.entered));
            setConnectionControls(false);
            refreshContacts();
            updateChatHeader();
            notice(failure == null ? "Соединение закрыто" : failure, failure == null ? MUTED : RED);
        });
    }

    @Override
    public void onException(TCPConnection source, IOException error) {
        SwingUtilities.invokeLater(() -> {
            if (source == connection) failure = "Ошибка соединения: " + error.getMessage();
        });
    }

    private static Instant time(String value) {
        return Instant.ofEpochMilli(Long.parseLong(value));
    }

    private static final class Person {
        final String name;
        final String key;
        final boolean online;
        final Instant entered;

        Person(String name, boolean online, Instant entered) {
            this.name = name;
            this.key = userKey(name);
            this.online = online;
            this.entered = entered;
        }
    }

    private static final class ThreadHistory {
        final ArrayDeque<ChatMessage> messages = new ArrayDeque<>();
        String draft = "";
        int unread;
    }

    private static final class ChatMessage {
        final String from;
        final Instant sent;
        final String text;
        final Game game;

        ChatMessage(String from, Instant sent, String text) {
            this(from, sent, text, null);
        }

        ChatMessage(String from, Instant sent, String text, Game game) {
            this.from = from;
            this.sent = sent;
            this.text = text;
            this.game = game;
        }
    }

    private final class PersonRenderer extends JPanel implements ListCellRenderer<Person> {
        private static final long serialVersionUID = 1L;
        private final JLabel dot = label("●", 12, MUTED, false);
        private final JLabel name = label("", 14, TEXT, true);
        private final JLabel time = label("", 11, MUTED, false);
        private final JLabel badge = label("", 12, ACCENT, true);
        private final JPanel words = panel(new GridLayout(2, 1, 0, 0), SIDE);

        PersonRenderer() {
            super(new BorderLayout(8, 0));
            setBorder(BorderFactory.createEmptyBorder(9, 9, 9, 8));
            words.setOpaque(false);
            words.add(name);
            words.add(time);
            add(dot, BorderLayout.WEST);
            add(words, BorderLayout.CENTER);
            add(badge, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Person> list, Person person, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            setBackground(isSelected ? ACTIVE : SIDE);
            dot.setForeground(person.online ? GREEN : MUTED);
            name.setText(person.name);
            time.setText((person.online ? "В сети · Вход " : "Вне сети · Вход ") + LOGIN.format(person.entered));
            ThreadHistory thread = histories.get(person.key);
            badge.setText(thread == null || thread.unread == 0 ? "" : Integer.toString(thread.unread));
            getAccessibleContext().setAccessibleName(person.name + ", " + time.getText());
            return this;
        }
    }
}
