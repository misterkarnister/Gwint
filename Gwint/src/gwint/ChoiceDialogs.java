package gwint;

import gwint.engine.BattleRow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

final class ChoiceDialogs {

    private ChoiceDialogs() {
    }

    static CardInstance chooseRevival(Component parent, List<CardInstance> options) {
        return chooseCard(parent, "Medic - choose a unit",
                "Revive one non-Hero unit from your Graveyard.", "Revive", options);
    }

    static void showDiscard(Component parent, String title, List<GameSnapshot.CardRef> cards) {
        if (cards == null || cards.isEmpty()) {
            return;
        }
        onEdt(() -> {
            JPanel body = body(title, "Graveyard contains " + cards.size() + " card(s).");
            JDialog dialog = dialog(parent, title, new Dimension(760, 520), body);
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            JPanel grid = new JPanel(new java.awt.GridLayout(0, Math.min(4, cards.size()), 8, 8));
            grid.setOpaque(false);
            for (GameSnapshot.CardRef card : cards) {
                JPanel option = new JPanel(new BorderLayout());
                option.setOpaque(false);
                option.setBorder(BorderFactory.createLineBorder(UiTheme.GOLD, 1));
                option.add(new CardPanel(card.card(), false, 86, 122), BorderLayout.CENTER);
                grid.add(option);
            }
            JScrollPane scroller = new JScrollPane(grid);
            scroller.setBorder(BorderFactory.createLineBorder(UiTheme.GOLD_DIM, 1));
            scroller.getViewport().setOpaque(true);
            scroller.getViewport().setBackground(UiTheme.PANEL);
            scroller.setOpaque(false);
            body.add(scroller, BorderLayout.CENTER);
            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            footer.setOpaque(false);
            JButton close = new JButton("Close");
            styleButton(close, UiTheme.GOLD);
            close.addActionListener(event -> dialog.dispose());
            footer.add(close);
            body.add(footer, BorderLayout.SOUTH);
            dialog.setVisible(true);
            return null;
        });
    }

    private static CardInstance chooseCard(Component parent, String title,
                                           String prompt, String action, List<CardInstance> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        return onEdt(() -> {
            AtomicReference<CardInstance> answer = new AtomicReference<>(options.get(0));
            JPanel body = body(title, escape(prompt));
            JDialog dialog = dialog(parent, title, new Dimension(760, 480), body);
            JPanel cards = new JPanel(new java.awt.GridLayout(0, Math.min(3, options.size()), 8, 8));
            cards.setOpaque(false);
            for (CardInstance option : options) {
                cards.add(cardOption(option, action, answer, dialog));
            }
            JScrollPane scroller = new JScrollPane(cards);
            scroller.setBorder(null);
            scroller.getViewport().setOpaque(false);
            body.add(scroller, BorderLayout.CENTER);
            dialog.setVisible(true);
            return answer.get();
        });
    }

    private static JPanel cardOption(CardInstance card, String action,
                                     AtomicReference<CardInstance> answer, JDialog dialog) {
        JPanel option = new JPanel(new java.awt.BorderLayout(4, 4));
        option.setOpaque(false);
        option.setBorder(BorderFactory.createLineBorder(UiTheme.GOLD, 1));
        option.add(new CardPanel(card.card(), false, 86, 122),
                BorderLayout.CENTER);
        JButton button = new JButton(action);
        styleButton(button, UiTheme.BLUE);
        button.addActionListener(event -> {
            answer.set(card);
            dialog.dispose();
        });
        option.add(button, BorderLayout.SOUTH);
        return option;
    }

    private static JPanel body(String title, String prompt) {
        JPanel body = new JPanel(new java.awt.BorderLayout(10, 10));
        body.setOpaque(false);
        JLabel heading = new JLabel(title, SwingConstants.CENTER);
        heading.setForeground(UiTheme.GOLD_LIGHT);
        heading.setFont(new Font("SansSerif", Font.BOLD, 18));
        JLabel subtitle = new JLabel("<html><div style='text-align:center'>" + prompt
                + "</div></html>", SwingConstants.CENTER);
        subtitle.setForeground(UiTheme.TEXT);
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        JPanel header = new JPanel(new java.awt.GridLayout(2, 1, 0, 4));
        header.setOpaque(false);
        header.add(heading);
        header.add(subtitle);
        body.add(header, BorderLayout.NORTH);
        return body;
    }

    private static void styleButton(JButton button, Color color) {
        button.setBackground(UiTheme.PANEL_LIGHT);
        button.setForeground(UiTheme.TEXT);
        button.setFont(new Font("SansSerif", Font.BOLD, 13));
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createLineBorder(color, 1));
    }

    private static JDialog dialog(Component parent, String title, Dimension size, JPanel body) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.setResizable(false);
        UiTheme.styleDialog(dialog, body, size);
        return dialog;
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static <T> T onEdt(Supplier<T> supplier) {
        if (SwingUtilities.isEventDispatchThread()) {
            return supplier.get();
        }
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    result.set(supplier.get());
                } catch (Throwable error) {
                    failure.set(error);
                }
            });
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while showing choice dialog", error);
        } catch (InvocationTargetException error) {
            throw new IllegalStateException("Failed to show choice dialog", error.getCause());
        }
        if (failure.get() != null) {
            throw new IllegalStateException("Failed to show choice dialog", failure.get());
        }
        return result.get();
    }
}
