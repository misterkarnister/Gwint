package gwint;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

public class GraphicView {

    static final int W = CardPanel.W;
    static final int H = CardPanel.H;
    static final int KART_W_RZEDZIE = 5;

    private GraphicView() {
    }

    /** Otwiera okno z podanymi kartami. Konsola/gra dziala dalej normalnie. */
    public static void pokaz(List<Karta> karty) {
        SwingUtilities.invokeLater(() -> {
            JFrame okno = new JFrame("Gwint - podglad kart");
            okno.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
            panel.setBackground(UiTheme.BACKGROUND);
            int rzedy = (int) Math.ceil(karty.size() / (double) KART_W_RZEDZIE);
            panel.setPreferredSize(new Dimension(
                    KART_W_RZEDZIE * (W + 10) + 10, rzedy * (H + 10) + 10));
            for (Karta karta : karty) {
                panel.add(new CardPanel(karta));
            }
            JPanel root = new JPanel(new BorderLayout());
            root.setBackground(UiTheme.BACKGROUND);
            root.add(panel, BorderLayout.CENTER);
            okno.setContentPane(root);
            okno.pack();
            okno.setLocationRelativeTo(null);
            okno.setVisible(true);
        });
    }
}
