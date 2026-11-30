package gwint;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class BoardViewRenderTest {

    private static final class ScriptedController implements PlayerController {
        private final String name;
        private final Karta.Faction faction;
        private final int seed;

        private ScriptedController(String name, Karta.Faction faction, int seed) {
            this.name = name;
            this.faction = faction;
            this.seed = seed;
        }

        @Override public String name() { return name; }
        @Override public Karta.Faction chooseFaction(CardCatalog catalog) { return faction; }
        @Override public DeckList buildDeck(CardCatalog catalog, Karta.Faction chosen) {
            return DeckList.randomDeck(catalog, chosen, new Random(seed));
        }
        @Override public Leader chooseLeader(LeaderCatalog leaders, Karta.Faction chosen) {
            return leaders.forFaction(chosen).get(0);
        }
        @Override public List<CardInstance> chooseMulligan(List<CardInstance> hand) { return new ArrayList<>(); }
        @Override public Actions.Action chooseAction(Match match, Player self) {
            return self.getHand().isEmpty() ? new Actions.Pass() : new Actions.Play(0);
        }
    }

    @Test
    public void boardRendersVisiblePopulatedComponentsOverBackground() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());

        CardCatalog catalog = CardCatalog.load();
        LeaderCatalog leaders = LeaderCatalog.load();
        PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        Match match = new Match(catalog, leaders,
                new ScriptedController("You", Karta.Faction.KROLESTWO_POLNOCY, 1),
                new ScriptedController("AI", Karta.Faction.POTWORY, 2),
                new Random(7), out);
        Player p = match.players()[0];
        Player o = match.players()[1];
        p.setLeader(leaders.forFaction(Karta.Faction.KROLESTWO_POLNOCY).get(0));
        o.setLeader(leaders.forFaction(Karta.Faction.POTWORY).get(0));
        p.setDeck(DeckList.randomDeck(catalog, Karta.Faction.KROLESTWO_POLNOCY, new Random(1)).toInstances(new Random(11)));
        o.setDeck(DeckList.randomDeck(catalog, Karta.Faction.POTWORY, new Random(2)).toInstances(new Random(12)));
        p.draw(GameRules.HAND_SIZE);
        o.draw(GameRules.HAND_SIZE);
        // Ensure there are visible units on rows.
        for (int i = 0; i < p.getHand().size() && p.boardCards().size() < 3; i++) {
            CardInstance c = p.getHand().get(i);
            if (c.card().getRow() == Karta.Row.PRZOD && !c.card().isSpecial()) {
                p.removeFromHand(List.of(c));
                p.side().placeUnit(c, gwint.engine.BattleRow.MELEE);
                i--;
            }
        }
        for (int i = 0; i < o.getHand().size() && o.boardCards().size() < 2; i++) {
            CardInstance c = o.getHand().get(i);
            if (c.card().getRow() == Karta.Row.PRZOD && !c.card().isSpecial()) {
                o.removeFromHand(List.of(c));
                o.side().placeUnit(c, gwint.engine.BattleRow.MELEE);
                i--;
            }
        }

        GameSnapshot snapshot = GameSnapshot.of(match, "test");
        BufferedImage paint = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB);
        onEdt(() -> {
            BoardView view = new BoardView();
            try {
                view.setSize(1280, 720);
                view.addNotify();
                view.validate();
                view.getContentPane().setBounds(0, 0, 1280, 720);
                view.getContentPane().doLayout();
                view.contentPanel().setBounds(0, 0, 1280, 720);
                try {
                    java.lang.reflect.Method um = BoardView.class.getDeclaredMethod("updateMetrics");
                    um.setAccessible(true);
                    um.invoke(view);
                    java.lang.reflect.Method rm = BoardView.class.getDeclaredMethod("render", GameSnapshot.class);
                    rm.setAccessible(true);
                    rm.invoke(view, snapshot);
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
                for (int i = 0; i < 8; i++) {
                    view.getContentPane().doLayout();
                    view.contentPanel().doLayout();
                    view.validate();
                }

                for (JPanel lane : view.lanePanels()) {
                    assertTrue("lane visible", lane.isVisible());
                    assertTrue("lane width", lane.getWidth() > 0);
                    assertTrue("lane height", lane.getHeight() > 0);
                }
                assertTrue(view.playerHandPanel().isVisible());
                assertTrue(view.playerHandPanel().getWidth() > 0);
                assertTrue(view.playerHandPanel().getHeight() > 0);
                assertPanelTreeVisible(view.leftSidebar(), "left sidebar");
                assertPanelTreeVisible(view.rightSidebar(), "right sidebar");
                assertTrue(view.contentPanel().getWidth() > 0);
                assertTrue(view.contentPanel().getHeight() > 0);

                view.getContentPane().printAll(paint.createGraphics());
            } finally {
                view.dispose();
            }
        });

        BufferedImage bg = TextureLoader.get("board_background.png");
        assertTrue("background asset should load", bg != null);
        Set<Integer> bgColors = sampleColors(bg);
        boolean differs = false;
        int[] xs = {220, 320, 520, 760, 980};
        int[] ys = {140, 240, 340, 440, 560, 640};
        for (int x : xs) {
            for (int y : ys) {
                int rgb = paint.getRGB(x, y) & 0xFFFFFF;
                if (!bgColors.contains(rgb)) {
                    differs = true;
                    break;
                }
            }
            if (differs) break;
        }
        assertTrue("rendered board should differ from plain background texture", differs);
    }

    private static void assertPanelTreeVisible(Container root, String name) {
        assertTrue(name + " visible", root.isVisible());
        assertTrue(name + " width", root.getWidth() > 0);
        assertTrue(name + " height", root.getHeight() > 0);
        boolean hasVisibleChild = false;
        for (Component c : root.getComponents()) {
            if (c.isVisible() && c.getWidth() > 0 && c.getHeight() > 0) {
                hasVisibleChild = true;
            }
            if (c instanceof Container) {
                Container child = (Container) c;
                // shallow check is enough; avoid recursion noise
                if (child.isVisible() && child.getWidth() > 0 && child.getHeight() > 0) {
                    hasVisibleChild = true;
                }
            }
        }
        assertTrue(name + " should contain visible children", hasVisibleChild);
    }

    private static Set<Integer> sampleColors(BufferedImage img) {
        Set<Integer> colors = new HashSet<>();
        int w = Math.max(1, img.getWidth());
        int h = Math.max(1, img.getHeight());
        for (int x = 0; x < w; x += Math.max(1, w / 32)) {
            for (int y = 0; y < h; y += Math.max(1, h / 32)) {
                colors.add(img.getRGB(x, y) & 0xFFFFFF);
            }
        }
        return colors;
    }

    private static void onEdt(ThrowingRunnable action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
            return;
        }
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    action.run();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException && cause.getCause() instanceof Exception) {
                throw (Exception) cause.getCause();
            }
            if (cause instanceof Exception) throw (Exception) cause;
            throw e;
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
