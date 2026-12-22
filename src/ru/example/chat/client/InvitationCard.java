package ru.example.chat.client;

import ru.example.network.ChatProtocol.Game;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

import static ru.example.chat.client.ChatTheme.*;

final class InvitationCard extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int WIDTH = 344;
    private static final int HEIGHT = 115;
    private static final Map<Game, ImageIcon> COVERS = loadCovers();

    InvitationCard(Game game, boolean mine, Consumer<JButton> playAction) {
        super(new BorderLayout());
        setBackground(FIELD);
        setBorder(BorderFactory.createLineBorder(BORDER));
        setAlignmentY(0.85f);
        setMaximumSize(new Dimension(WIDTH + 2, Integer.MAX_VALUE));

        JLabel cover = new JLabel(COVERS.get(game));
        cover.setOpaque(true);
        cover.setBackground(ACTIVE);
        cover.setPreferredSize(new Dimension(WIDTH, HEIGHT));
        cover.getAccessibleContext().setAccessibleName("Иллюстрация к игре " + game.title());
        add(cover, BorderLayout.NORTH);

        JPanel content = panel(new BorderLayout(10, 0), FIELD);
        content.setBorder(BorderFactory.createEmptyBorder(11, 12, 12, 12));
        JPanel copy = panel(new GridLayout(2, 1, 0, 3), FIELD);
        copy.add(label(game.title(), 15, TEXT, true));
        copy.add(label(mine ? "Вы пригласили друга сыграть." : "Присоединишься к игре?", 12, MUTED, false));
        content.add(copy, BorderLayout.CENTER);
        JButton play = button("Играть", true);
        play.setToolTipText("Запустить Steam");
        play.addActionListener(event -> playAction.accept(play));
        content.add(play, BorderLayout.EAST);
        add(content, BorderLayout.CENTER);
    }

    private static Map<Game, ImageIcon> loadCovers() {
        Map<Game, ImageIcon> covers = new EnumMap<>(Game.class);
        try (InputStream source = InvitationCard.class.getResourceAsStream("/invitation-covers.png")) {
            if (source == null) return covers;
            BufferedImage atlas = ImageIO.read(source);
            if (atlas == null) return covers;
            for (Game game : Game.values()) {
                int column = game.ordinal() % 2;
                int row = game.ordinal() / 2;
                BufferedImage tile = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = tile.createGraphics();
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.drawImage(atlas, 0, 0, WIDTH, HEIGHT,
                        column * atlas.getWidth() / 2 + 2, row * atlas.getHeight() / 3 + 2,
                        (column + 1) * atlas.getWidth() / 2 - 2, (row + 1) * atlas.getHeight() / 3 - 2, null);
                graphics.dispose();
                covers.put(game, new ImageIcon(tile));
            }
        } catch (IOException error) {
            System.err.println("Не удалось загрузить обложки приглашений: " + error.getMessage());
        }
        return covers;
    }
}
