package ru.example.chat.client;

import ru.example.network.ChatProtocol.Game;

import javax.swing.*;
import javax.swing.plaf.basic.BasicComboBoxUI;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static ru.example.chat.client.ChatTheme.*;

final class GameInviteDialog extends JDialog {
    private static final long serialVersionUID = 1L;
    private final JComboBox<String> recipients;
    private final JButton sendButton = button("Отправить приглашение", true);
    private final transient Map<Game, JButton> choices = new EnumMap<>(Game.class);
    private transient Game selectedGame;

    GameInviteDialog(JFrame owner, List<String> online, String selectedPerson, BiConsumer<String, Game> send) {
        super(owner, "Пригласить друга", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        JPanel content = panel(new BorderLayout(0, 17), SIDE);
        content.setBorder(BorderFactory.createEmptyBorder(20, 22, 18, 22));
        JPanel recipient = panel(new BorderLayout(0, 7), SIDE);
        JLabel recipientLabel = label("Кого пригласить", 13, MUTED, true);
        recipient.add(recipientLabel, BorderLayout.NORTH);
        recipients = new JComboBox<>(online.toArray(new String[0]));
        recipients.setName("invite-recipient");
        if (online.contains(selectedPerson)) recipients.setSelectedItem(selectedPerson);
        else if (online.size() > 1) recipients.setSelectedIndex(-1);
        recipientLabel.setLabelFor(recipients);
        styleRecipients();
        recipient.add(recipients, BorderLayout.CENTER);
        content.add(recipient, BorderLayout.NORTH);

        JPanel games = panel(new BorderLayout(0, 7), SIDE);
        games.add(label("Выбрать игру", 13, MUTED, true), BorderLayout.NORTH);
        JPanel grid = panel(new GridLayout(3, 2, 8, 8), SIDE);
        for (Game game : Game.values()) {
            JButton choice = button(game.title(), false);
            choice.setHorizontalAlignment(SwingConstants.LEADING);
            choice.addActionListener(event -> choose(game));
            choices.put(game, choice);
            grid.add(choice);
        }
        games.add(grid, BorderLayout.CENTER);
        content.add(games, BorderLayout.CENTER);

        JPanel actions = panel(new FlowLayout(FlowLayout.TRAILING, 8, 0), SIDE);
        JButton cancel = button("Отмена", false);
        cancel.addActionListener(event -> dispose());
        actions.add(cancel);
        actions.add(sendButton);
        content.add(actions, BorderLayout.SOUTH);
        recipients.addActionListener(event -> updateSend());
        sendButton.addActionListener(event -> {
            String name = (String) recipients.getSelectedItem();
            if (name == null || selectedGame == null) return;
            dispose();
            send.accept(name, selectedGame);
        });
        updateSend();
        setContentPane(content);
        getRootPane().setDefaultButton(sendButton);
        getRootPane().registerKeyboardAction(event -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setLocationRelativeTo(owner);
    }

    private void styleRecipients() {
        recipients.setFont(BODY);
        recipients.setForeground(TEXT);
        recipients.setBackground(FIELD);
        recipients.setBorder(BorderFactory.createLineBorder(BORDER));
        recipients.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() { return button("▾", false); }
        });
        recipients.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                putClientProperty("html.disable", true);
                setText(value == null ? "Выберите участника в сети" : value.toString());
                setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
                setBackground(selected ? ACTIVE : FIELD);
                setForeground(value == null ? MUTED : TEXT);
                return this;
            }
        });
    }

    private void choose(Game game) {
        selectedGame = game;
        choices.forEach((value, control) -> {
            boolean selected = value == game;
            control.getModel().setSelected(selected);
            control.setForeground(selected ? ACCENT : TEXT);
        });
        updateSend();
    }

    private void updateSend() {
        sendButton.setEnabled(selectedGame != null && recipients.getSelectedIndex() >= 0);
    }
}
