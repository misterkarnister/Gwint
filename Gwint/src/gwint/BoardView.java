package gwint;

import gwint.engine.Ability;
import gwint.engine.BattleRow;
import gwint.engine.StrengthBreakdown;
import gwint.engine.WeatherType;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.Border;

final class BoardView extends JFrame {
   private static final Color GOLD = new Color(214, 174, 96);
   private static final Color BLUE = new Color(42, 88, 150);
   private static final Color RED = new Color(150, 42, 48);
   private static final Karta.Row[] PLAYER_ROWS;
   private final JLabel statusLabel = new JLabel("Welcome to Gwent", 0);
   private final JLabel roundLabel = new JLabel("Round 1", 0);
   private final JLabel rightStatusLabel = new JLabel("Welcome to Gwent", 0);
   private final JLabel rightRoundLabel = new JLabel("Round 1", 0);
   private final JLabel eventLabel = new JLabel(" ", 0);
   private final ScoreBadgePanel opponentScore;
   private final ScoreBadgePanel playerScore;
   private final CenterOverlapLayout handLayout;
   private final JPanel playerHandPanel;
   private final DeckPilePanel opponentDeck;
   private final DeckPilePanel opponentGrave;
   private final DeckPilePanel playerDeck;
   private final DeckPilePanel playerGrave;
   private final LeaderCardPanel opponentLeaderCard;
   private final LeaderCardPanel playerLeaderCard;
   private final StatusBannerPanel opponentBanner;
   private final StatusBannerPanel playerBanner;
   private final WeatherBoxPanel weatherBox;
   private final JButton passButton;
   private final LanePanel[] lanes;
   private final Map<Integer, Karta.Row> placement;
   private final List<HandSlot> handSlots;
   private final JPanel top;
   private final JPanel board;
   private final JPanel bottom;
   private final JPanel leftPanel;
   private final JPanel rightPanel;
   private final JPanel content;
   private final Timer passHoldTimer;
   private boolean spaceHeld;
   private boolean spaceHoldConsumed;
   private volatile String pendingStatus;
   private volatile String statusOverride;
   private GameSnapshot current;
   private Consumer<Actions.Action> submit;
   private boolean awaitingHuman;
   private int selectedHandIndex;
   private int hoveredHandIndex;
   private boolean rowChoice;
   private int rowCursor;
   private CompletableFuture<Integer> pendingDecoy;
   private Set<Integer> decoyTargets;
   private String decoyPrompt;
   private CompletableFuture<Integer> pendingMedic;
   private List<CardInstance> medicOptions;
   private int medicSelectedIndex;
   private int medicScrollX;
   private final MedicOverlayPanel medicOverlay;
   private CompletableFuture<BattleRow> pendingSpecialRow;
   private Set<Karta.Row> specialRowTargets;
   private String specialRowPrompt;
   private int specialRowCursor;
   private int lastRound;
   private int boardCardW;
   private int boardCardH;
   private int handCardW;
   private int handCardH;
   private int laneH;
   private int leftW;
   private int rightW;

   BoardView() {
      super("Gwint - board");
      this.opponentScore = new ScoreBadgePanel(BoardView.Tone.RED, 56);
      this.playerScore = new ScoreBadgePanel(BoardView.Tone.BLUE, 56);
      this.handLayout = new CenterOverlapLayout(90, 135, 4, 0.42);
      this.playerHandPanel = new JPanel(this.handLayout) {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public boolean isOptimizedDrawingEnabled() {
            return false;
         }
      };
      this.opponentDeck = new DeckPilePanel(false, false);
      this.opponentGrave = new DeckPilePanel(false, true);
      this.playerDeck = new DeckPilePanel(true, false);
      this.playerGrave = new DeckPilePanel(true, true);
      this.opponentLeaderCard = new LeaderCardPanel();
      this.playerLeaderCard = new LeaderCardPanel();
      this.opponentBanner = new StatusBannerPanel(false);
      this.playerBanner = new StatusBannerPanel(true);
      this.weatherBox = new WeatherBoxPanel();
      this.passButton = new JButton("HOLD SPACE: PASS");
      this.lanes = new LanePanel[6];
      this.placement = new HashMap();
      this.handSlots = new ArrayList();
      this.passHoldTimer = new Timer(550, (var1x) -> this.submitAction(new Actions.Pass()));
      this.pendingStatus = "Welcome to Gwent";
      this.selectedHandIndex = -1;
      this.hoveredHandIndex = -1;
      this.decoyTargets = new HashSet();
      this.medicOptions = new ArrayList();
      this.medicOverlay = new MedicOverlayPanel();
      this.specialRowTargets = new HashSet();
      this.lastRound = -1;
      this.boardCardW = 62;
      this.boardCardH = 94;
      this.handCardW = 90;
      this.handCardH = 135;
      this.laneH = 90;
      this.leftW = 128;
      this.rightW = 236;
      this.setDefaultCloseOperation(0);
      this.addWindowListener(new WindowAdapter() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void windowClosing(WindowEvent var1) {
            BoardView.this.completeSpecialRowSelection((BattleRow)null);
            BoardView.this.completeMedicSelection(0);
            BoardView.this.completeDecoySelection(0);
            BoardView.this.submitAction(new Actions.Pass());
            BoardView.this.dispose();
         }
      });
      this.statusLabel.setForeground(GOLD);
      this.statusLabel.setFont(new Font("SansSerif", 1, 14));
      this.roundLabel.setForeground(Color.WHITE);
      this.rightStatusLabel.setForeground(GOLD);
      this.rightStatusLabel.setFont(new Font("SansSerif", 1, 12));
      this.rightStatusLabel.setAlignmentX(0.5F);
      this.rightRoundLabel.setForeground(Color.WHITE);
      this.rightRoundLabel.setFont(new Font("SansSerif", 1, 11));
      this.rightRoundLabel.setAlignmentX(0.5F);
      this.eventLabel.setForeground(UiTheme.TEXT_DIM);
      this.eventLabel.setFont(new Font("SansSerif", 2, 11));
      this.eventLabel.setAlignmentX(0.5F);
      this.top = new JPanel(new BorderLayout());
      this.top.setOpaque(false);
      this.top.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
      this.board = new JPanel(new GridLayout(6, 1, 3, 3));
      this.board.setOpaque(false);
      this.board.setBorder(BorderFactory.createEmptyBorder(2, 14, 2, 14));
      Karta.Row[] var1 = new Karta.Row[]{Karta.Row.TYL, Karta.Row.SRODEK, Karta.Row.PRZOD, Karta.Row.PRZOD, Karta.Row.SRODEK, Karta.Row.TYL};

      for(int var2 = 0; var2 < this.lanes.length; ++var2) {
         this.lanes[var2] = new LanePanel(var1[var2], var2 < 3);
         this.board.add(this.lanes[var2]);
      }

      this.bottom = new JPanel(new BorderLayout(10, 4));
      this.bottom.setOpaque(false);
      this.bottom.setBorder(BorderFactory.createEmptyBorder(2, 10, 6, 10));
      this.playerHandPanel.setOpaque(false);
      this.bottom.add(scrollPane(this.playerHandPanel, 31, 20), "Center");
      this.leftPanel = this.buildLeftPanel();
      this.rightPanel = this.buildRightPanel();
      this.content = new JPanel(new BorderLayout(0, 0)) {
         {
            Objects.requireNonNull(BoardView.this);
         }

         protected void paintComponent(Graphics var1) {
            BufferedImage var2 = TextureLoader.get("board_background.png");
            if (var2 != null) {
               var1.drawImage(var2, 0, 0, this.getWidth(), this.getHeight(), (ImageObserver)null);
            } else {
               super.paintComponent(var1);
            }

         }
      };
      this.content.setFocusable(true);
      this.content.addComponentListener(new ComponentAdapter() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void componentResized(ComponentEvent var1) {
            BoardView.this.updateMetrics();
         }
      });
      this.bindKeys();
      JPanel var4 = new JPanel(new BorderLayout(0, 0));
      var4.setOpaque(false);
      var4.add(this.top, "North");
      var4.add(scrollPane(this.board, 31, 20), "Center");
      var4.add(this.bottom, "South");
      this.content.add(this.leftPanel, "West");
      this.content.add(var4, "Center");
      this.content.add(this.rightPanel, "East");
      final JLayeredPane var3 = new JLayeredPane() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void doLayout() {
            int var1 = Math.max(0, this.getWidth());
            int var2 = Math.max(0, this.getHeight());
            BoardView.this.content.setBounds(0, 0, var1, var2);
            BoardView.this.medicOverlay.setBounds(0, 0, var1, var2);
            BoardView.this.content.validate();
            BoardView.this.medicOverlay.validate();
         }

         public Dimension getPreferredSize() {
            return BoardView.this.content.getPreferredSize();
         }
      };
      var3.setLayout((LayoutManager)null);
      var3.setOpaque(false);
      this.medicOverlay.setVisible(false);
      var3.add(this.content, JLayeredPane.DEFAULT_LAYER);
      var3.add(this.medicOverlay, JLayeredPane.PALETTE_LAYER);
      this.setContentPane(var3);
      UiTheme.fitToScreen(this, new Dimension(1440, 900));
      this.setMinimumSize(new Dimension(800, 560));
      this.addComponentListener(new ComponentAdapter() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void componentResized(ComponentEvent var1) {
            var3.doLayout();
            BoardView.this.updateMetrics();
            BoardView.this.content.revalidate();
            BoardView.this.content.repaint();
            BoardView.this.medicOverlay.repaint();
         }
      });
      this.passHoldTimer.setRepeats(false);
      this.passHoldTimer.addActionListener((var1x) -> this.spaceHoldConsumed = true);
   }

   private JPanel buildLeftPanel() {
      JPanel var1 = new JPanel(new GridLayout(2, 1, 0, 10));
      var1.setOpaque(false);
      var1.setBorder(BorderFactory.createEmptyBorder(10, 8, 10, 6));
      JPanel var2 = new JPanel();
      var2.setOpaque(false);
      var2.setLayout(new BoxLayout(var2, 1));
      this.opponentDeck.setAlignmentX(0.5F);
      this.opponentGrave.setAlignmentX(0.5F);
      var2.add(this.opponentDeck);
      var2.add(Box.createVerticalStrut(8));
      var2.add(this.opponentGrave);
      JPanel var3 = new JPanel();
      var3.setOpaque(false);
      var3.setLayout(new BoxLayout(var3, 1));
      this.playerDeck.setAlignmentX(0.5F);
      this.playerGrave.setAlignmentX(0.5F);
      var3.add(Box.createVerticalGlue());
      var3.add(this.playerDeck);
      var3.add(Box.createVerticalStrut(8));
      var3.add(this.playerGrave);
      var1.add(var2);
      var1.add(var3);
      return var1;
   }

   private JPanel buildRightPanel() {
      JPanel var1 = new JPanel();
      var1.setOpaque(false);
      var1.setLayout(new BoxLayout(var1, 1));
      var1.setBorder(BorderFactory.createEmptyBorder(8, 6, 8, 8));
      this.passButton.setFont(new Font("SansSerif", 1, 12));
      this.passButton.setEnabled(false);
      this.passButton.setAlignmentX(0.5F);
      this.passButton.setMaximumSize(new Dimension(220, 34));
      this.passButton.setFocusPainted(false);
      this.passButton.setBackground(new Color(36, 28, 22, 220));
      this.passButton.setForeground(GOLD);
      this.passButton.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GOLD, 1), BorderFactory.createEmptyBorder(6, 10, 6, 10)));
      this.passButton.addActionListener((var1x) -> {
         if (this.awaitingHuman) {
            this.content.requestFocusInWindow();
         }

      });
      this.opponentLeaderCard.setAlignmentX(0.5F);
      this.opponentBanner.setAlignmentX(0.5F);
      this.weatherBox.setAlignmentX(0.5F);
      this.playerBanner.setAlignmentX(0.5F);
      this.playerLeaderCard.setAlignmentX(0.5F);
      JPanel var2 = new JPanel();
      var2.setOpaque(false);
      var2.setLayout(new BoxLayout(var2, 1));
      this.rightRoundLabel.setMaximumSize(new Dimension(220, 18));
      this.rightStatusLabel.setMaximumSize(new Dimension(220, 36));
      this.eventLabel.setMaximumSize(new Dimension(220, 34));
      var2.add(this.rightRoundLabel);
      var2.add(Box.createVerticalStrut(2));
      var2.add(this.rightStatusLabel);
      var2.add(Box.createVerticalStrut(4));
      var2.add(this.eventLabel);
      var2.add(Box.createVerticalStrut(6));
      var2.add(this.weatherBox);
      var2.add(Box.createVerticalStrut(6));
      var2.add(this.passButton);
      var2.setAlignmentX(0.5F);
      var1.add(this.opponentLeaderCard);
      var1.add(Box.createVerticalStrut(6));
      var1.add(this.opponentBanner);
      var1.add(Box.createVerticalGlue());
      var1.add(var2);
      var1.add(Box.createVerticalGlue());
      var1.add(this.playerBanner);
      var1.add(Box.createVerticalStrut(6));
      var1.add(this.playerLeaderCard);
      return var1;
   }

   private void bindKeys() {
      InputMap var1 = this.content.getInputMap(2);
      ActionMap var2 = this.content.getActionMap();
      this.bind(var1, var2, 37, "hand-prev", () -> this.moveHandSelection(-1));
      this.bind(var1, var2, 39, "hand-next", () -> this.moveHandSelection(1));
      this.bind(var1, var2, 38, "row-prev", () -> this.moveRowSelection(-1));
      this.bind(var1, var2, 40, "row-next", () -> this.moveRowSelection(1));
      this.bind(var1, var2, 10, "confirm", this::activateSelection);
      this.bindSpace(var1, var2);
   }

   private void bind(InputMap var1, ActionMap var2, int var3, String var4, final Runnable var5) {
      var1.put(KeyStroke.getKeyStroke(var3, 0), var4);
      var2.put(var4, new AbstractAction() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void actionPerformed(ActionEvent var1) {
            var5.run();
         }
      });
   }

   private boolean isMedicMode() {
      return this.pendingMedic != null;
   }

   private boolean isSpecialRowMode() {
      return this.pendingSpecialRow != null;
   }

   private boolean isSpecialRowTarget(int var1) {
      return this.isSpecialRowMode() && var1 >= 3 && var1 < this.lanes.length ? this.specialRowTargets.contains(this.lanes[var1].row()) : false;
   }

   void beginSpecialRowSelection(List<BattleRow> var1, String var2, CompletableFuture<BattleRow> var3) {
      SwingUtilities.invokeLater(() -> {
         this.specialRowTargets.clear();
         if (var1 != null) {
            for(BattleRow var5 : var1) {
               if (var5 != null && var5.toKarta() != null) {
                  this.specialRowTargets.add(var5.toKarta());
               }
            }
         }

         this.pendingSpecialRow = var3;
         String var6 = var2 != null && !var2.isBlank() ? var2 : "Special card";
         this.specialRowPrompt = "Select one of your rows for " + var6 + " (Click row/slot or Up/Down + ENTER)";
         this.specialRowCursor = 0;

         for(int var7 = 0; var7 < PLAYER_ROWS.length; ++var7) {
            if (this.specialRowTargets.contains(PLAYER_ROWS[var7])) {
               this.specialRowCursor = var7;
               break;
            }
         }

         this.selectedHandIndex = -1;
         this.hoveredHandIndex = -1;
         this.rowChoice = false;
         this.setStatus(this.specialRowPrompt);
         this.passButton.setEnabled(false);
         if (this.current != null) {
            this.render(this.current);
         }

      });
   }

   private void completeSpecialRowSelection(BattleRow var1) {
      CompletableFuture var2 = this.pendingSpecialRow;
      this.pendingSpecialRow = null;
      this.specialRowTargets.clear();
      this.specialRowPrompt = null;
      if (var2 != null && !var2.isDone()) {
         var2.complete(var1);
      }

      if (this.current != null) {
         this.render(this.current);
      }

   }

   private void moveSpecialRowSelection(int var1) {
      if (this.isSpecialRowMode() && !this.specialRowTargets.isEmpty()) {
         for(int var2 = 0; var2 < PLAYER_ROWS.length; ++var2) {
            this.specialRowCursor = (this.specialRowCursor + var1 + PLAYER_ROWS.length) % PLAYER_ROWS.length;
            if (this.specialRowTargets.contains(PLAYER_ROWS[this.specialRowCursor])) {
               break;
            }
         }

         this.render(this.current);
         this.content.requestFocusInWindow();
      }
   }

   private void activateSpecialRowSelection() {
      if (this.isSpecialRowMode()) {
         Karta.Row var1 = PLAYER_ROWS[clamp(this.specialRowCursor, 0, PLAYER_ROWS.length - 1)];
         if (!this.specialRowTargets.contains(var1)) {
            for(Karta.Row var5 : PLAYER_ROWS) {
               if (this.specialRowTargets.contains(var5)) {
                  var1 = var5;
                  break;
               }
            }
         }

         this.completeSpecialRowSelection(BattleRow.fromKarta(var1));
      }
   }

   void beginMedicSelection(List<CardInstance> var1, CompletableFuture<Integer> var2) {
      SwingUtilities.invokeLater(() -> {
         this.medicOptions = var1 == null ? new ArrayList() : new ArrayList(var1);
         this.pendingMedic = var2;
         this.medicSelectedIndex = 0;
         this.medicScrollX = 0;
         this.medicOverlay.setVisible(true);
         this.medicOverlay.repaint();
         this.passButton.setEnabled(false);
         this.setStatus("Medic - Choose a unit to revive");
         this.content.requestFocusInWindow();
      });
   }

   private void completeMedicSelection(int var1) {
      CompletableFuture var2 = this.pendingMedic;
      this.pendingMedic = null;
      this.medicOptions.clear();
      this.medicSelectedIndex = 0;
      this.medicScrollX = 0;
      this.medicOverlay.setVisible(false);
      if (var2 != null && !var2.isDone()) {
         var2.complete(var1);
      }

      if (this.current != null) {
         this.render(this.current);
      }

   }

   private void moveMedicSelection(int var1) {
      if (this.isMedicMode() && !this.medicOptions.isEmpty()) {
         int var2 = this.medicOptions.size();
         this.medicSelectedIndex = (this.medicSelectedIndex + var1 + var2) % var2;
         this.medicOverlay.ensureSelectedVisible();
         this.medicOverlay.repaint();
      }
   }

   private void activateMedicSelection() {
      if (this.isMedicMode() && !this.medicOptions.isEmpty()) {
         CardInstance var1 = (CardInstance)this.medicOptions.get(clamp(this.medicSelectedIndex, 0, this.medicOptions.size() - 1));
         this.completeMedicSelection(var1 == null ? 0 : var1.uid());
      }
   }

   private void bindSpace(InputMap var1, ActionMap var2) {
      var1.put(KeyStroke.getKeyStroke(32, 0, false), "space-down");
      var2.put("space-down", new AbstractAction() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void actionPerformed(ActionEvent var1) {
            if (!BoardView.this.isMedicMode() && !BoardView.this.isSpecialRowMode() && BoardView.this.awaitingHuman && !BoardView.this.spaceHeld) {
               BoardView.this.spaceHeld = true;
               BoardView.this.spaceHoldConsumed = false;
               BoardView.this.passHoldTimer.restart();
            }
         }
      });
      var1.put(KeyStroke.getKeyStroke(32, 0, true), "space-up");
      var2.put("space-up", new AbstractAction() {
         {
            Objects.requireNonNull(BoardView.this);
         }

         public void actionPerformed(ActionEvent var1) {
            if (BoardView.this.spaceHeld) {
               BoardView.this.spaceHeld = false;
               BoardView.this.passHoldTimer.stop();
            }
         }
      });
   }

   private void resetSpaceHold() {
      this.spaceHeld = false;
      this.spaceHoldConsumed = false;
      this.passHoldTimer.stop();
   }

   void updateMetrics() {
      int var1 = this.content.getWidth();
      int var2 = this.content.getHeight();
      if (var1 <= 0 || var2 <= 0) {
         Dimension var3 = this.getSize();
         var1 = Math.max(var1, var3.width);
         var2 = Math.max(var2, var3.height);
      }

      if (var1 > 0 && var2 > 0) {
         this.leftW = clamp((int)((double)var1 * 0.22), 150, 250);
         this.rightW = clamp((int)((double)var1 * 0.24), 220, 320);
         this.leftPanel.setPreferredSize(new Dimension(this.leftW, var2));
         this.rightPanel.setPreferredSize(new Dimension(this.rightW, var2));
         int var11 = clamp((int)((double)var1 * 0.53), 360, Math.max(360, var1 - this.leftW - this.rightW));
         byte var4 = 8;
         int var5 = clamp((int)((double)var2 * 0.24), 150, 230);
         int var6 = Math.max(120, var2 - var4 - var5);
         this.laneH = Math.max(64, (var6 - 10) / 6);
         this.boardCardH = clamp((int)Math.round((double)this.laneH * 0.93), 58, 150);
         this.boardCardW = Math.max(38, (int)Math.round((double)this.boardCardH * 0.67));
         this.handCardH = clamp(var5 - 18, 110, 180);
         this.handCardW = clamp((int)Math.round((double)this.handCardH * 0.66), 72, 120);
         this.handLayout.setCardSize(this.handCardW, this.handCardH);
         this.top.setPreferredSize(new Dimension(var11, var4));
         this.bottom.setPreferredSize(new Dimension(var11, var5));
         int var7 = clamp(this.rightW - 26, 160, 230);
         int var8 = clamp((int)((double)var7 * 0.56), 86, 126);
         this.opponentLeaderCard.setCardSize(var7, var8);
         this.playerLeaderCard.setCardSize(var7, var8);
         this.opponentBanner.setPanelWidth(this.rightW - 16);
         this.playerBanner.setPanelWidth(this.rightW - 16);
         this.weatherBox.setPanelWidth(this.rightW - 16);
         int var9 = clamp(this.leftW - 20, 72, 104);
         int var10 = clamp((int)((double)var9 * 1.35), 96, 136);
         this.opponentDeck.setCardSize(var9, var10);
         this.opponentGrave.setCardSize(var9, var10);
         this.playerDeck.setCardSize(var9, var10);
         this.playerGrave.setCardSize(var9, var10);
         this.revalidate();
         this.repaint();
         if (this.current != null) {
            this.render(this.current);
         }

      }
   }

   private static int clamp(int var0, int var1, int var2) {
      return Math.max(var1, Math.min(var2, var0));
   }

   JPanel contentPanel() {
      return this.content;
   }

   JPanel[] lanePanels() {
      return this.lanes;
   }

   JPanel playerHandPanel() {
      return this.playerHandPanel;
   }

   JPanel leftSidebar() {
      return this.leftPanel;
   }

   JPanel rightSidebar() {
      return this.rightPanel;
   }

   private static JScrollPane scrollPane(JComponent var0, int var1, int var2) {
      JScrollPane var3 = new JScrollPane(var0, var2, var1);
      var3.setBorder((Border)null);
      var3.setOpaque(false);
      var3.getViewport().setOpaque(false);
      return var3;
   }

   void open() {
      SwingUtilities.invokeLater(() -> {
         this.setVisible(true);
         this.updateMetrics();
         JComponent var1 = (JComponent)this.getContentPane();
         var1.doLayout();
         var1.revalidate();
         var1.repaint();
         this.content.requestFocusInWindow();
      });
   }

   void showSnapshot(GameSnapshot var1) {
      SwingUtilities.invokeLater(() -> this.render(var1));
   }

   void refresh(Match var1) {
      GameSnapshot var2 = GameSnapshot.of(var1, "");
      SwingUtilities.invokeLater(() -> this.render(var2));
   }

   void refresh(GameSnapshot var1) {
      if (var1 != null) {
         SwingUtilities.invokeLater(() -> this.render(var1));
      }

   }

   void showEvent(String var1) {
      String var2 = var1 == null ? "" : var1.trim();
      if (!var2.isEmpty()) {
         SwingUtilities.invokeLater(() -> {
            this.eventLabel.setText("<html><center>" + escapeHtml(var2) + "</center></html>");
            this.eventLabel.setToolTipText(var2);
            Timer var2x = new Timer(3200, (var2xx) -> {
               if (var2.equals(this.eventLabel.getToolTipText())) {
                  this.eventLabel.setText(" ");
                  this.eventLabel.setToolTipText((String)null);
               }

            });
            var2x.setRepeats(false);
            var2x.start();
         });
      }
   }

   private static String escapeHtml(String var0) {
      return var0 == null ? "" : var0.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
   }

   Component parentComponent() {
      return this.content;
   }

   void beginTurn(GameSnapshot var1, Consumer<Actions.Action> var2) {
      try {
         SwingUtilities.invokeAndWait(() -> {
            this.awaitingHuman = true;
            this.submit = var2;
            this.selectedHandIndex = -1;
            this.hoveredHandIndex = -1;
            this.rowChoice = false;
            this.placement.clear();
            this.resetSpaceHold();
            this.statusOverride = null;
            this.pendingStatus = var1.status();
            this.content.requestFocusInWindow();
            this.render(var1);
         });
      } catch (InterruptedException var4) {
         Thread.currentThread().interrupt();
         throw new IllegalStateException("Interrupted while starting the human turn", var4);
      } catch (InvocationTargetException var5) {
         throw new IllegalStateException("Failed to start the human turn", var5);
      }
   }

   Karta.Row consumePlacement(int var1) {
      if (SwingUtilities.isEventDispatchThread()) {
         return (Karta.Row)this.placement.remove(var1);
      } else {
         AtomicReference var2 = new AtomicReference();

         try {
            SwingUtilities.invokeAndWait(() -> var2.set((Karta.Row)this.placement.remove(var1)));
         } catch (InterruptedException var4) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while consuming placement", var4);
         } catch (InvocationTargetException var5) {
            throw new IllegalStateException("Failed to consume placement", var5);
         }

         return (Karta.Row)var2.get();
      }
   }

   void setStatus(String var1) {
      this.statusOverride = var1 == null ? "" : var1;
      this.pendingStatus = this.statusOverride;
      String var2 = this.statusOverride;
      SwingUtilities.invokeLater(() -> {
         this.statusLabel.setText(var2);
         JLabel var10000 = this.rightStatusLabel;
         String var10001 = escapeHtml(var2);
         var10000.setText("<html><center>" + var10001 + "</center></html>");
         this.rightStatusLabel.setToolTipText(var2.isBlank() ? null : var2);
      });
   }

   void showResult(String var1) {
      this.statusOverride = var1 == null ? "" : var1;
      this.pendingStatus = this.statusOverride;
      SwingUtilities.invokeLater(() -> {
         this.completeSpecialRowSelection((BattleRow)null);
         this.completeMedicSelection(0);
         this.completeDecoySelection(0);
         this.awaitingHuman = false;
         this.submit = null;
         this.resetSpaceHold();
         this.setStatus(this.statusOverride);
         this.passButton.setEnabled(false);
      });
   }

   void render(GameSnapshot var1) {
      if (var1 != null) {
         if (var1.round() != this.lastRound) {
            this.lastRound = var1.round();
            this.placement.clear();
            this.rowChoice = false;
            this.rowCursor = 0;
            this.selectedHandIndex = -1;
            this.hoveredHandIndex = -1;
         }

         this.current = var1;
         int var10000 = var1.round();
         String var2 = "Round " + var10000 + (var1.player().active() ? " - your turn" : " - opponent turn");
         this.roundLabel.setText(var2);
         this.rightRoundLabel.setText("ROUND " + var1.round());
         this.opponentScore.setScore(var1.opponent().score());
         this.playerScore.setScore(var1.player().score());
         this.opponentLeaderCard.setLeader(var1.opponent().leaderName(), var1.opponent().faction(), var1.opponent().leaderDescription());
         this.playerLeaderCard.setLeader(var1.player().leaderName(), var1.player().faction(), var1.player().leaderDescription());
         this.opponentBanner.update(var1.opponent().name(), var1.opponent().faction(), var1.opponent().hand().size(), var1.opponent().lives(), var1.opponent().score(), var1.opponent().passed(), this.opponentScore);
         this.playerBanner.update(var1.player().name(), var1.player().faction(), var1.player().hand().size(), var1.player().lives(), var1.player().score(), var1.player().passed(), this.playerScore);
         this.opponentDeck.setCount(var1.opponent().deckCount(), (List)null);
         this.opponentGrave.setCount(var1.opponent().discard().size(), var1.opponent().discard());
         this.playerDeck.setCount(var1.player().deckCount(), (List)null);
         this.playerGrave.setCount(var1.player().discard().size(), var1.player().discard());
         this.weatherBox.setWeather(var1.weather());
         String var3 = this.statusOverride != null ? this.statusOverride : var1.status();
         if (this.isDecoyMode() && this.decoyPrompt != null) {
            var3 = this.decoyPrompt;
         } else if (this.isMedicMode()) {
            var3 = "Medic - Choose a unit to revive | ENTER/Click: Revive | Hold SPACE: Pass";
         } else if (this.isSpecialRowMode() && this.specialRowPrompt != null) {
            var3 = this.specialRowPrompt;
         }

         this.setStatus(var3.isEmpty() ? this.pendingStatus : var3);
         this.playerHandPanel.removeAll();
         this.handSlots.clear();
         final List var4 = var1.player().hand();

         for(int i = 0; i < var4.size(); ++i) {
            final int var5 = i;
            final HandSlot var7 = new HandSlot((GameSnapshot.CardRef)var4.get(var5), var5);
            var7.addMouseListener(new MouseAdapter() {
               {
                  Objects.requireNonNull(BoardView.this);
               }

               public void mouseEntered(MouseEvent var1) {
                  BoardView.this.hoveredHandIndex = var5;
                  var7.setCursor(Cursor.getPredefinedCursor(12));
                  BoardView.this.showCardTooltip((GameSnapshot.CardRef)var4.get(var5));
                  BoardView.this.updateHandVisuals();
               }

               public void mouseExited(MouseEvent var1) {
                  if (BoardView.this.hoveredHandIndex == var5) {
                     BoardView.this.hoveredHandIndex = -1;
                  }

                  var7.setCursor(Cursor.getDefaultCursor());
                  BoardView.this.clearCardTooltip(var7.card());
                  BoardView.this.updateHandVisuals();
               }

               public void mouseClicked(MouseEvent var1) {
                  BoardView.this.content.requestFocusInWindow();
                  BoardView.this.onHandClick(var5);
               }
            });
            this.handSlots.add(var7);
            this.playerHandPanel.add(var7);
         }

         this.updateHandVisuals();
         Map var13 = this.displayRows(var1.player());

         for(int var6 = 0; var6 < this.lanes.length; ++var6) {
            GameSnapshot.Side var14 = var6 < 3 ? var1.opponent() : var1.player();
            List var8 = var6 < 3 ? var14.board(this.lanes[var6].row()) : (List)var13.get(this.lanes[var6].row());
            boolean var9 = this.targetRow(var6, var4);
            int var10 = var14.rowScore(this.lanes[var6].row());
            GameSnapshot.CardRef var11 = var14.special(this.lanes[var6].row());
            String var12 = var14.rowEffects(this.lanes[var6].row());
            this.lanes[var6].setCards(var8, var11, var12, var9, var10, this.boardCardW, this.boardCardH, var1.weatherTypes());
         }

         this.passButton.setEnabled(this.awaitingHuman && !var1.finished() && !this.isDecoyMode() && !this.isMedicMode() && !this.isSpecialRowMode());
         this.revalidate();
         this.repaint();
      }
   }

   private boolean targetRow(int var1, List<GameSnapshot.CardRef> var2) {
      if (this.isSpecialRowMode()) {
         if (!this.isSpecialRowTarget(var1)) {
            return false;
         } else {
            Karta.Row var3 = this.lanes[var1].row();
            return var3 == PLAYER_ROWS[clamp(this.specialRowCursor, 0, PLAYER_ROWS.length - 1)] || this.specialRowTargets.size() == 1;
         }
      } else if (!this.isDecoyMode()) {
         if (this.awaitingHuman && var1 >= 3 && this.selectedHandIndex >= 0 && this.selectedHandIndex < var2.size()) {
            if (!this.isAgile((GameSnapshot.CardRef)var2.get(this.selectedHandIndex))) {
               return false;
            } else if (!this.rowChoice) {
               return true;
            } else {
               return PLAYER_ROWS[this.rowCursor] == this.lanes[var1].row();
            }
         } else {
            return false;
         }
      } else {
         return var1 >= 3 && var1 < this.lanes.length;
      }
   }

   private void updateHandVisuals() {
      for(int var1 = 0; var1 < this.handSlots.size(); ++var1) {
         boolean var2 = var1 == this.selectedHandIndex;
         boolean var3 = var1 == this.hoveredHandIndex;
         ((HandSlot)this.handSlots.get(var1)).setRaised(var3);
         ((HandSlot)this.handSlots.get(var1)).card().setSelected(var2 || var3);
      }

   }

   private Map<Karta.Row, List<GameSnapshot.CardRef>> displayRows(GameSnapshot.Side var1) {
      EnumMap var2 = new EnumMap(Karta.Row.class);

      for(Karta.Row var6 : Karta.Row.values()) {
         var2.put(var6, new ArrayList(var1.board(var6)));
      }

      for(Map.Entry var12 : this.placement.entrySet()) {
         GameSnapshot.CardRef var13 = null;

         for(GameSnapshot.CardRef var7 : var1.board()) {
            if (var7.uid() == (Integer)var12.getKey()) {
               var13 = var7;
               break;
            }
         }

         if (var13 != null) {
            GameSnapshot.CardRef var15 = var13;

            for(Karta.Row var10 : Karta.Row.values()) {
               ((List<GameSnapshot.CardRef>)var2.get(var10)).removeIf((var1x) -> var1x.uid() == var15.uid());
            }

            ((List)var2.get(var12.getValue())).add(var15);
         }
      }

      return var2;
   }

   private void onHandClick(int var1) {
      if (!this.isDecoyMode() && this.awaitingHuman && this.current != null && var1 >= 0 && var1 < this.current.player().hand().size()) {
         GameSnapshot.CardRef var2 = (GameSnapshot.CardRef)this.current.player().hand().get(var1);
         if (!this.isAgile(var2)) {
            this.submitAction(new Actions.Play(var1));
         } else {
            if (this.selectedHandIndex != var1) {
               this.selectedHandIndex = var1;
               this.rowChoice = false;
               this.rowCursor = this.baseRowIndex(var2.card().getRow());
            } else if (this.rowChoice) {
               this.rowChoice = false;
            } else {
               this.rowChoice = true;
            }

            this.render(this.current);
         }
      }
   }

   private void onLaneClick(int var1) {
      if (this.isSpecialRowMode()) {
         if (this.isSpecialRowTarget(var1)) {
            this.completeSpecialRowSelection(BattleRow.fromKarta(this.lanes[var1].row()));
         }

      } else if (!this.isDecoyMode() && this.awaitingHuman && this.current != null && this.selectedHandIndex >= 0 && var1 >= 3 && var1 < this.lanes.length) {
         Karta.Row var2 = this.lanes[var1].row();
         if (var2 != Karta.Row.OTHER) {
            List var3 = this.current.player().hand();
            if (this.selectedHandIndex < var3.size() && this.isAgile((GameSnapshot.CardRef)var3.get(this.selectedHandIndex))) {
               this.placement.put(((GameSnapshot.CardRef)var3.get(this.selectedHandIndex)).uid(), var2);
               this.submitAction(new Actions.Play(this.selectedHandIndex));
            }
         }
      }
   }

   private void moveHandSelection(int var1) {
      if (this.isMedicMode()) {
         this.moveMedicSelection(var1);
      } else if (!this.isSpecialRowMode() && !this.isDecoyMode() && this.awaitingHuman && this.current != null && !this.current.player().hand().isEmpty()) {
         int var2 = this.current.player().hand().size();
         if (this.selectedHandIndex < 0) {
            this.selectedHandIndex = var1 > 0 ? 0 : var2 - 1;
         } else {
            this.selectedHandIndex = (this.selectedHandIndex + var1 + var2) % var2;
         }

         this.hoveredHandIndex = -1;
         this.rowChoice = false;
         this.updateHandVisuals();
         this.render(this.current);
         this.content.requestFocusInWindow();
      }
   }

   private void moveRowSelection(int var1) {
      if (this.isSpecialRowMode()) {
         this.moveSpecialRowSelection(var1);
      } else if (!this.isDecoyMode() && this.awaitingHuman && this.rowChoice) {
         this.rowCursor = (this.rowCursor + var1 + PLAYER_ROWS.length) % PLAYER_ROWS.length;
         this.render(this.current);
         this.content.requestFocusInWindow();
      }
   }

   private void activateSelection() {
      if (this.isMedicMode()) {
         this.activateMedicSelection();
      } else if (this.isSpecialRowMode()) {
         this.activateSpecialRowSelection();
      } else if (!this.isDecoyMode() && this.awaitingHuman && this.current != null && !this.current.player().hand().isEmpty()) {
         int var1 = this.current.player().hand().size();
         if (this.selectedHandIndex < 0) {
            this.selectedHandIndex = 0;
         }

         if (this.selectedHandIndex >= var1) {
            this.selectedHandIndex = var1 - 1;
         }

         GameSnapshot.CardRef var2 = (GameSnapshot.CardRef)this.current.player().hand().get(this.selectedHandIndex);
         if (this.isAgile(var2) && !this.rowChoice) {
            this.rowChoice = true;
            this.rowCursor = this.baseRowIndex(var2.card().getRow());
            this.render(this.current);
         } else {
            if (this.rowChoice && this.isAgile(var2)) {
               this.placement.put(var2.uid(), PLAYER_ROWS[this.rowCursor]);
            }

            this.submitAction(new Actions.Play(this.selectedHandIndex));
         }
      }
   }

   private int baseRowIndex(Karta.Row var1) {
      for(int var2 = 0; var2 < PLAYER_ROWS.length; ++var2) {
         if (PLAYER_ROWS[var2] == var1) {
            return var2;
         }
      }

      return 0;
   }

   private boolean isAgile(GameSnapshot.CardRef var1) {
      return var1.card().abilities().contains(Ability.AGILE);
   }

   void beginDecoySelection(List<CardInstance> var1, CompletableFuture<Integer> var2) {
      SwingUtilities.invokeLater(() -> {
         this.decoyTargets.clear();
         if (var1 != null) {
            for(CardInstance var4 : var1) {
               if (var4 != null) {
                  this.decoyTargets.add(var4.uid());
               }
            }
         }

         this.pendingDecoy = var2;
         this.decoyPrompt = "Decoy: Click one of your non-Hero units on the board to return it to your hand";
         this.selectedHandIndex = -1;
         this.hoveredHandIndex = -1;
         this.rowChoice = false;
         this.setStatus(this.decoyPrompt);
         this.passButton.setEnabled(false);
         if (this.current != null) {
            this.render(this.current);
         }

      });
   }

   private void completeDecoySelection(int var1) {
      CompletableFuture var2 = this.pendingDecoy;
      this.pendingDecoy = null;
      this.decoyTargets.clear();
      this.decoyPrompt = null;
      if (var2 != null && !var2.isDone()) {
         var2.complete(var1);
      }

   }

   private boolean isDecoyMode() {
      return this.pendingDecoy != null;
   }

   private boolean isDecoyTarget(GameSnapshot.CardRef var1) {
      return var1 != null && this.decoyTargets.contains(var1.uid());
   }

   private void showCardTooltip(GameSnapshot.CardRef var1) {
      if (var1 != null) {
         String var2 = UiTheme.cardTooltip(var1.card(), var1.breakdown(), (String)null);
         this.statusLabel.setToolTipText(var2);
         this.rightStatusLabel.setToolTipText(var2);
      }
   }

   private void clearCardTooltip(JComponent var1) {
      if (var1 != null) {
         var1.setToolTipText((String)null);
      }

      this.statusLabel.setToolTipText((String)null);
      this.rightStatusLabel.setToolTipText(this.statusOverride != null && !this.statusOverride.isBlank() ? this.statusOverride : null);
   }

   private void submitAction(Actions.Action var1) {
      if (var1 instanceof Actions.Pass) {
         this.spaceHoldConsumed = true;
      }

      this.completeSpecialRowSelection((BattleRow)null);
      this.completeDecoySelection(0);
      Consumer var2 = this.submit;
      this.awaitingHuman = false;
      this.submit = null;
      this.selectedHandIndex = -1;
      this.hoveredHandIndex = -1;
      this.rowChoice = false;
      this.resetSpaceHold();
      this.passButton.setEnabled(false);
      if (var2 != null) {
         var2.accept(var1);
      }

   }

   static {
      PLAYER_ROWS = new Karta.Row[]{Karta.Row.PRZOD, Karta.Row.SRODEK, Karta.Row.TYL};
   }

   private static enum Tone {
      BLUE,
      RED;

      // $FF: synthetic method
      private static Tone[] $values() {
         return new Tone[]{BLUE, RED};
      }
   }

   private final class HandSlot extends JPanel {
      private final CardPanel card;
      private final GameSnapshot.CardRef ref;

      private HandSlot(GameSnapshot.CardRef var2, int var3) {
         Objects.requireNonNull(BoardView.this);
         super(new BorderLayout());
         this.ref = var2;
         this.setOpaque(false);
         this.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
         this.card = new CardPanel(var2.card(), false, BoardView.this.handCardW, BoardView.this.handCardH);
         this.card.setToolTipText(UiTheme.cardTooltip(var2.card(), var2.breakdown(), (String)null));
         this.add(this.card, "Center");
      }

      private CardPanel card() {
         return this.card;
      }

      private void setRaised(boolean var1) {
         this.setBorder(BorderFactory.createEmptyBorder(var1 ? 0 : 10, 0, 0, 0));
      }
   }

   final class LanePanel extends JPanel {
      private final Karta.Row row;
      private final boolean opponentLane;
      private final CenterOverlapLayout cardsLayout;
      private final JPanel cardsPanel;
      private final ScoreBadgePanel badge;
      private final JPanel specialSlot;
      private CardPanel specialCardPanel;
      private GameSnapshot.CardRef specialRef;
      private List<GameSnapshot.CardRef> cards;
      private boolean target;
      private boolean hornEffect;
      private boolean mardroemeEffect;
      private final EnumSet<WeatherType> activeWeather;
      private boolean stormWeather;

      private LanePanel(Karta.Row var2, final boolean var3) {
         Objects.requireNonNull(BoardView.this);
         super();
         this.cardsLayout = new CenterOverlapLayout(60, 90, 2, 0.38);
         this.cardsPanel = new JPanel(this.cardsLayout) {
            {
               Objects.requireNonNull(LanePanel.this);
            }

            public boolean isOptimizedDrawingEnabled() {
               return false;
            }
         };
         this.specialSlot = new JPanel(new BorderLayout());
         this.cards = new ArrayList();
         this.activeWeather = EnumSet.noneOf(WeatherType.class);
         this.row = var2;
         this.opponentLane = var3;
         this.badge = new ScoreBadgePanel(var3 ? BoardView.Tone.RED : BoardView.Tone.BLUE, 42);
         this.setLayout(new BorderLayout(6, 0));
         this.setOpaque(false);
         this.setPreferredSize(new Dimension(0, BoardView.this.laneH));
         JPanel var4 = new JPanel();
         var4.setOpaque(false);
         var4.setLayout(new BoxLayout(var4, 1));
         this.badge.setAlignmentX(0.5F);
         this.specialSlot.setOpaque(false);
         this.specialSlot.setPreferredSize(new Dimension(34, 52));
         this.specialSlot.setBorder(BorderFactory.createLineBorder(new Color(80, 68, 46), 1));
         this.specialSlot.setAlignmentX(0.5F);
         var4.add(this.badge);
         var4.add(Box.createVerticalStrut(2));
         var4.add(this.specialSlot);
         this.add(var4, "West");
         this.cardsPanel.setOpaque(false);
         this.add(this.cardsPanel, "Center");
         this.setBorder(BorderFactory.createLineBorder(new Color(15, 12, 10), 2));
         this.addMouseListener(new MouseAdapter() {
            {
               Objects.requireNonNull(LanePanel.this);
            }

            public void mouseClicked(MouseEvent var1) {
               BoardView.this.onLaneClick(var3 ? -1 : LanePanel.this.playerLaneIndex());
            }
         });
         this.addSpecialMouse();
      }

      private void addSpecialMouse() {
         this.specialSlot.addMouseListener(new MouseAdapter() {
            {
               Objects.requireNonNull(LanePanel.this);
            }

            public void mouseClicked(MouseEvent var1) {
               if (BoardView.this.isSpecialRowMode() && !LanePanel.this.opponentLane && BoardView.this.isSpecialRowTarget(LanePanel.this.playerLaneIndex())) {
                  BoardView.this.onLaneClick(LanePanel.this.playerLaneIndex());
               }

            }

            public void mouseEntered(MouseEvent var1) {
               if (LanePanel.this.specialRef != null) {
                  BoardView.this.showCardTooltip(LanePanel.this.specialRef);
               }

               if (BoardView.this.isSpecialRowMode() && !LanePanel.this.opponentLane && BoardView.this.isSpecialRowTarget(LanePanel.this.playerLaneIndex())) {
                  LanePanel.this.setCursor(Cursor.getPredefinedCursor(12));
               }

            }

            public void mouseExited(MouseEvent var1) {
               BoardView.this.clearCardTooltip(LanePanel.this.specialSlot);
               LanePanel.this.setCursor(Cursor.getDefaultCursor());
            }
         });
      }

      private int playerLaneIndex() {
         for(int var1 = 0; var1 < BoardView.PLAYER_ROWS.length; ++var1) {
            if (BoardView.PLAYER_ROWS[var1] == this.row) {
               return var1 + 3;
            }
         }

         return -1;
      }

      private Karta.Row row() {
         return this.row;
      }

      private void setCards(List<GameSnapshot.CardRef> var1, GameSnapshot.CardRef var2, String var3, boolean var4, int var5, int var6, int var7, Set<WeatherType> var8) {
         this.cards = new ArrayList(var1);
         this.target = var4 || BoardView.this.isSpecialRowTarget(this.opponentLane ? -1 : this.playerLaneIndex());
         this.specialRef = var2;
         this.hornEffect = var3 != null && (var3.contains("Horn") || var3.contains("×2") || var3.toLowerCase().contains("double"));
         this.mardroemeEffect = var3 != null && var3.toLowerCase().contains("mardroeme");
         this.activeWeather.clear();
         if (var8 != null) {
            for(WeatherType var10 : var8) {
               if (var10 != null && var10.affectedRow() != null && var10.affectedRow().toKarta() == this.row) {
                  this.activeWeather.add(var10);
               }
            }
         }

         this.stormWeather = var8 != null && var8.contains(WeatherType.IMPENETRABLE_FOG) && var8.contains(WeatherType.TORRENTIAL_RAIN) && (this.row == Karta.Row.SRODEK || this.row == Karta.Row.TYL);
         this.badge.setScore(var5);
         this.cardsLayout.setCardSize(var6, var7);
         this.cardsPanel.removeAll();

         for(final GameSnapshot.CardRef var14 : this.cards) {
            final CardPanel var11 = new CardPanel(var14.card(), false, var6, var7);
            var11.setStrengthState(var14.effectiveStrength(), var14.buffed(), var14.weathered(), var14.transformed());
            final boolean var12 = BoardView.this.isDecoyTarget(var14);
            var11.setTargeted(var12);
            var11.setCursor(var12 ? Cursor.getPredefinedCursor(12) : Cursor.getDefaultCursor());
            var11.addMouseListener(new MouseAdapter() {
               {
                  Objects.requireNonNull(LanePanel.this);
               }

               public void mouseClicked(MouseEvent var1) {
                  if (BoardView.this.isDecoyMode() && var12) {
                     BoardView.this.completeDecoySelection(var14.uid());
                  }

               }

               public void mouseEntered(MouseEvent var1) {
                  BoardView.this.showCardTooltip(var14);
                  var11.setSelected(var12 || BoardView.this.isSpecialRowMode() && !LanePanel.this.opponentLane && BoardView.this.isSpecialRowTarget(LanePanel.this.playerLaneIndex()));
               }

               public void mouseExited(MouseEvent var1) {
                  BoardView.this.clearCardTooltip(var11);
                  var11.setSelected(false);
               }
            });
            this.cardsPanel.add(var11);
         }

         this.updateSpecialSlot();
         this.cardsPanel.revalidate();
         this.cardsPanel.repaint();
         this.repaint();
      }

      private void updateSpecialSlot() {
         this.specialSlot.removeAll();
         if (this.specialRef != null) {
            int var1 = Math.max(32, BoardView.this.laneH - 10);
            int var2 = Math.max(22, (int)Math.round((double)var1 / (double)1.5F));
            this.specialCardPanel = new CardPanel(this.specialRef.card(), false, var2, var1);
            this.specialCardPanel.setToolTipText(UiTheme.cardTooltip(this.specialRef.card(), this.specialRef.breakdown(), (String)null));
            this.specialSlot.setBorder(BorderFactory.createLineBorder(BoardView.GOLD, 1));
            this.specialSlot.add(this.specialCardPanel, "Center");
         } else {
            this.specialCardPanel = null;
            this.specialSlot.setBorder(BorderFactory.createLineBorder(new Color(80, 68, 46), 1));
            this.specialSlot.add(new IconPanel("horn_slot.png", 28, 28), "Center");
         }

         this.specialSlot.revalidate();
         this.specialSlot.repaint();
      }

      protected void paintComponent(Graphics var1) {
         Graphics2D var2 = (Graphics2D)var1.create();
         var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         BufferedImage var3 = TextureLoader.get("row_lane.png");
         if (var3 != null) {
            var2.drawImage(var3, 0, 0, this.getWidth(), this.getHeight(), (ImageObserver)null);
         }

         this.paintWeatherEffect(var2);
         if (this.hornEffect) {
            var2.setColor(new Color(255, 210, 90, 48));
            var2.fillRoundRect(3, 3, this.getWidth() - 6, this.getHeight() - 6, 10, 10);
            var2.setColor(new Color(255, 214, 110));
            var2.setStroke(new BasicStroke(2.2F));
            var2.drawRoundRect(3, 3, this.getWidth() - 6, this.getHeight() - 6, 10, 10);
         } else if (this.mardroemeEffect) {
            var2.setColor(new Color(120, 220, 160, 44));
            var2.fillRoundRect(3, 3, this.getWidth() - 6, this.getHeight() - 6, 10, 10);
            var2.setColor(new Color(140, 235, 180));
            var2.setStroke(new BasicStroke(2.2F));
            var2.drawRoundRect(3, 3, this.getWidth() - 6, this.getHeight() - 6, 10, 10);
         }

         if (this.target || BoardView.this.isSpecialRowMode() && !this.opponentLane && BoardView.this.isSpecialRowTarget(this.playerLaneIndex())) {
            var2.setColor(new Color(255, 214, 110, 90));
            var2.setStroke(new BasicStroke(2.0F));
            var2.drawRoundRect(1, 1, this.getWidth() - 3, this.getHeight() - 3, 10, 10);
            BufferedImage var4 = TextureLoader.get("selection_highlight.png");
            if (var4 != null) {
               var2.setComposite(AlphaComposite.getInstance(3, 0.28F));
               var2.drawImage(var4, 0, 0, this.getWidth(), this.getHeight(), (ImageObserver)null);
            }
         }

         var2.dispose();
         super.paintComponent(var1);
         this.paintEffectBadges();
      }

      private void paintWeatherEffect(Graphics2D var1) {
         if (!this.activeWeather.isEmpty() || this.stormWeather) {
            if (this.activeWeather.contains(WeatherType.BITING_FROST)) {
               this.paintWeatherTint(var1, UiTheme.WEATHER_FROST_GLOW, UiTheme.WEATHER_FROST_BORDER);
            }

            if (this.activeWeather.contains(WeatherType.IMPENETRABLE_FOG)) {
               this.paintWeatherTint(var1, UiTheme.WEATHER_FOG_GLOW, UiTheme.WEATHER_FOG_BORDER);
            }

            if (this.activeWeather.contains(WeatherType.TORRENTIAL_RAIN)) {
               this.paintWeatherTint(var1, UiTheme.WEATHER_RAIN_GLOW, UiTheme.WEATHER_RAIN_BORDER);
            }

            if (this.stormWeather) {
               var1.setColor(UiTheme.WEATHER_STORM_GLOW);
               var1.fillRoundRect(4, 4, this.getWidth() - 8, this.getHeight() - 8, 8, 8);
               var1.setColor(UiTheme.WEATHER_STORM_BORDER);
               var1.setStroke(new BasicStroke(1.6F));
               var1.drawRoundRect(4, 4, this.getWidth() - 8, this.getHeight() - 8, 8, 8);
            }

         }
      }

      private void paintWeatherTint(Graphics2D var1, Color var2, Color var3) {
         var1.setColor(var2);
         var1.fillRoundRect(2, 2, this.getWidth() - 4, this.getHeight() - 4, 12, 12);
         var1.setColor(var3);
         var1.setStroke(new BasicStroke(2.6F));
         var1.drawRoundRect(2, 2, this.getWidth() - 4, this.getHeight() - 4, 12, 12);
      }

      private void paintEffectBadges() {
         ArrayList var1 = new ArrayList();
         ArrayList var2 = new ArrayList();
         if (this.hornEffect) {
            var1.add("x2 HORN");
            var2.add(new Color(255, 214, 110));
         }

         if (this.mardroemeEffect) {
            var1.add("MARDROEME");
            var2.add(new Color(140, 235, 180));
         }

         if (this.activeWeather.contains(WeatherType.BITING_FROST)) {
            var1.add("FROST");
            var2.add(UiTheme.WEATHER_FROST_BORDER);
         }

         if (this.activeWeather.contains(WeatherType.IMPENETRABLE_FOG)) {
            var1.add("FOG");
            var2.add(UiTheme.WEATHER_FOG_BORDER);
         }

         if (this.activeWeather.contains(WeatherType.TORRENTIAL_RAIN)) {
            var1.add("RAIN");
            var2.add(UiTheme.WEATHER_RAIN_BORDER);
         }

         if (this.stormWeather) {
            var1.add("STORM");
            var2.add(UiTheme.WEATHER_STORM_BORDER);
         }

         if (!var1.isEmpty()) {
            Graphics2D var3 = (Graphics2D)this.getGraphics();
            if (var3 != null) {
               try {
                  var3.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                  var3.setFont(new Font("SansSerif", 1, 11));
                  FontMetrics var4 = var3.getFontMetrics();
                  int var5 = this.getWidth() - 6;
                  byte var6 = 6;

                  for(int var7 = var1.size() - 1; var7 >= 0; --var7) {
                     String var8 = (String)var1.get(var7);
                     Color var9 = (Color)var2.get(var7);
                     int var10 = var4.stringWidth(var8) + 14;
                     byte var11 = 18;
                     var5 -= var10;
                     var3.setColor(new Color(20, 16, 12, 220));
                     var3.fillRoundRect(var5, var6, var10, var11, 8, 8);
                     var3.setColor(var9);
                     var3.drawRoundRect(var5, var6, var10, var11, 8, 8);
                     var3.drawString(var8, var5 + 7, var6 + 13);
                     var5 -= 4;
                  }
               } finally {
                  var3.dispose();
               }

            }
         }
      }
   }

   private static final class ScoreBadgePanel extends JPanel {
      private final Tone tone;
      private int score;

      private ScoreBadgePanel(Tone var1, int var2) {
         this.tone = var1;
         this.setPreferredSize(new Dimension(var2, var2));
         this.setOpaque(false);
      }

      private void setScore(int var1) {
         if (this.score != var1) {
            this.score = var1;
            this.repaint();
         }

      }

      protected void paintComponent(Graphics var1) {
         Graphics2D var2 = (Graphics2D)var1.create();
         var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         int var3 = this.getWidth();
         int var4 = this.getHeight();
         Color var5 = this.tone == BoardView.Tone.BLUE ? BoardView.BLUE : BoardView.RED;
         Color var6 = this.tone == BoardView.Tone.BLUE ? new Color(126, 176, 232) : new Color(232, 126, 126);
         var2.setColor(new Color(18, 15, 14));
         var2.fillOval(1, 1, var3 - 2, var4 - 2);
         var2.setColor(var5);
         var2.fillOval(4, 4, var3 - 8, var4 - 8);
         var2.setColor(new Color(255, 255, 255, 55));
         var2.fillOval(7, 7, var3 - 18, var4 / 2);
         var2.setColor(var6);
         var2.setStroke(new BasicStroke(2.0F));
         var2.drawOval(3, 3, var3 - 6, var4 - 6);
         var2.setColor(Color.WHITE);
         Font var7 = new Font("SansSerif", 1, Math.max(12, var4 / 2));
         var2.setFont(var7);
         FontMetrics var8 = var2.getFontMetrics();
         String var9 = String.valueOf(this.score);
         var2.drawString(var9, (var3 - var8.stringWidth(var9)) / 2, var4 / 2 + var8.getAscent() / 2 - 2);
         var2.dispose();
      }
   }

   private static final class CenterOverlapLayout implements LayoutManager {
      private int cardW;
      private int cardH;
      private int gap;
      private final double minVisible;

      private CenterOverlapLayout(int var1, int var2, int var3, double var4) {
         this.cardW = var1;
         this.cardH = var2;
         this.gap = var3;
         this.minVisible = var4;
      }

      private void setCardSize(int var1, int var2) {
         this.cardW = var1;
         this.cardH = var2;
      }

      int strideFor(int var1, int var2) {
         if (var2 <= 1) {
            return this.cardW;
         } else {
            int var3 = this.cardW + this.gap;
            int var4 = this.cardW + (var2 - 1) * var3;
            if (var4 <= var1) {
               return var3;
            } else {
               int var5 = Math.max(1, (int)Math.round((double)this.cardW * this.minVisible));
               int var6 = (var1 - this.cardW) / (var2 - 1);
               return Math.max(var5, var6);
            }
         }
      }

      public void addLayoutComponent(String var1, Component var2) {
      }

      public void removeLayoutComponent(Component var1) {
      }

      public Dimension preferredLayoutSize(Container var1) {
         int var2 = var1.getComponentCount();
         int var3 = var2 <= 0 ? 0 : this.cardW + (var2 - 1) * (this.cardW + this.gap);
         return new Dimension(var3, this.cardH);
      }

      public Dimension minimumLayoutSize(Container var1) {
         int var2 = var1.getComponentCount();
         int var3 = this.strideFor(Math.max(1, var1.getWidth()), Math.max(1, var2));
         int var4 = var2 <= 0 ? 0 : this.cardW + (var2 - 1) * var3;
         return new Dimension(var4, this.cardH);
      }

      public void layoutContainer(Container var1) {
         int var2 = var1.getComponentCount();
         if (var2 != 0) {
            int var3 = Math.max(1, var1.getWidth());
            int var4 = this.strideFor(var3, var2);
            int var5 = this.cardW + (var2 - 1) * var4;
            int var6 = Math.max(0, (var3 - var5) / 2);
            int var7 = Math.max(0, (var1.getHeight() - this.cardH) / 2);

            for(int var8 = 0; var8 < var2; ++var8) {
               Component var9 = var1.getComponent(var8);
               var9.setBounds(var6 + var8 * var4, var7, this.cardW, this.cardH);
            }

         }
      }
   }

   private static final class IconPanel extends JPanel {
      private final String file;

      private IconPanel(String var1, int var2, int var3) {
         this.file = var1;
         this.setPreferredSize(new Dimension(var2, var3));
         this.setOpaque(false);
      }

      protected void paintComponent(Graphics var1) {
         BufferedImage var2 = TextureLoader.get(this.file);
         if (var2 != null) {
            var1.drawImage(var2, 0, 0, this.getWidth(), this.getHeight(), (ImageObserver)null);
         }

      }
   }

   private final class DeckPilePanel extends JPanel {
      private final boolean player;
      private final boolean graveyard;
      private int count;
      private List<GameSnapshot.CardRef> cards;
      private int cardW;
      private int cardH;

      private DeckPilePanel(final boolean var2, final boolean var3) {
         Objects.requireNonNull(BoardView.this);
         super();
         this.cards = List.of();
         this.cardW = 72;
         this.cardH = 100;
         this.player = var2;
         this.graveyard = var3;
         this.setOpaque(false);
         this.setToolTipText(var3 ? "Open graveyard" : "Cards left in deck");
         this.addMouseListener(new MouseAdapter() {
            {
               Objects.requireNonNull(DeckPilePanel.this);
            }

            public void mouseClicked(MouseEvent var1) {
               if (var3 && !DeckPilePanel.this.cards.isEmpty()) {
                  ChoiceDialogs.showDiscard(BoardView.this, (var2 ? "Your" : "Opponent") + " Graveyard", DeckPilePanel.this.cards);
               }

            }

            public void mouseEntered(MouseEvent var1) {
               if (var3 && !DeckPilePanel.this.cards.isEmpty()) {
                  DeckPilePanel.this.setCursor(Cursor.getPredefinedCursor(12));
               }

            }

            public void mouseExited(MouseEvent var1) {
               DeckPilePanel.this.setCursor(Cursor.getDefaultCursor());
            }
         });
      }

      private void setCardSize(int var1, int var2) {
         this.cardW = var1;
         this.cardH = var2;
         this.setPreferredSize(new Dimension(var1 + 16, var2 + 28));
         this.setMaximumSize(this.getPreferredSize());
         this.revalidate();
         this.repaint();
      }

      private void setCount(int var1, List<GameSnapshot.CardRef> var2) {
         this.count = Math.max(0, var1);
         this.cards = var2 == null ? List.of() : List.copyOf(var2);
         this.repaint();
      }

      protected void paintComponent(Graphics var1) {
         Graphics2D var2 = (Graphics2D)var1.create();
         var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         int var3 = (this.getWidth() - this.cardW) / 2;
         byte var4 = 4;

         for(int var5 = 2; var5 >= 0; --var5) {
            var2.setColor(new Color(25, 22, 20, 170 - var5 * 30));
            var2.fillRoundRect(var3 - var5 * 2, var4 - var5 * 2, this.cardW, this.cardH, 8, 8);
            var2.setColor(new Color(BoardView.GOLD.getRed(), BoardView.GOLD.getGreen(), BoardView.GOLD.getBlue(), 70));
            var2.drawRoundRect(var3 - var5 * 2, var4 - var5 * 2, this.cardW, this.cardH, 8, 8);
         }

         BufferedImage var13 = null;
         if (this.graveyard && !this.cards.isEmpty()) {
            var13 = TextureLoader.get("art_placeholder.png");
         } else if (!this.graveyard || this.count == 0) {
            var13 = TextureLoader.get("card_back.png");
         }

         if (var13 != null) {
            float var6 = this.graveyard && this.cards.isEmpty() ? 0.35F : 1.0F;
            var2.setComposite(AlphaComposite.getInstance(3, var6));
            var2.drawImage(var13, var3, var4, this.cardW, this.cardH, (ImageObserver)null);
            var2.setComposite(AlphaComposite.SrcOver);
         } else {
            var2.setColor(new Color(35, 30, 26, 200));
            var2.fillRoundRect(var3, var4, this.cardW, this.cardH, 8, 8);
         }

         var2.setColor(BoardView.GOLD);
         var2.setStroke(new BasicStroke(1.6F));
         var2.drawRoundRect(var3, var4, this.cardW, this.cardH, 8, 8);
         String var14 = this.graveyard ? "GRAVE" : "DECK";
         var2.setFont(new Font("SansSerif", 1, 10));
         FontMetrics var7 = var2.getFontMetrics();
         var2.setColor(Color.WHITE);
         var2.drawString(var14, (this.getWidth() - var7.stringWidth(var14)) / 2, var4 + this.cardH + 14);
         byte var8 = 24;
         int var9 = var3 + this.cardW - var8 / 2 - 2;
         int var10 = var4 + this.cardH - var8 / 2 - 2;
         var2.setColor(new Color(16, 14, 12, 235));
         var2.fillOval(var9, var10, var8, var8);
         var2.setColor(BoardView.GOLD);
         var2.drawOval(var9, var10, var8, var8);
         String var11 = String.valueOf(this.count);
         var2.setFont(new Font("SansSerif", 1, 11));
         FontMetrics var12 = var2.getFontMetrics();
         var2.setColor(Color.WHITE);
         var2.drawString(var11, var9 + (var8 - var12.stringWidth(var11)) / 2, var10 + (var8 + var12.getAscent()) / 2 - 3);
         var2.dispose();
      }
   }

   private final class StatusBannerPanel extends JPanel {
      private final boolean player;
      private String name;
      private String faction;
      private int handCount;
      private int lives;
      private int score;
      private boolean passed;
      private ScoreBadgePanel scoreBadge;

      private StatusBannerPanel(boolean var2) {
         Objects.requireNonNull(BoardView.this);
         super();
         this.name = "";
         this.faction = "";
         this.player = var2;
         this.setOpaque(false);
      }

      private void setPanelWidth(int var1) {
         this.setPreferredSize(new Dimension(var1, 74));
         this.setMaximumSize(new Dimension(var1, 74));
         this.revalidate();
      }

      private void update(String var1, Karta.Faction var2, int var3, int var4, int var5, boolean var6, ScoreBadgePanel var7) {
         this.name = var1 == null ? "" : var1;
         this.faction = var2 == null ? "" : UiTheme.faction(var2);
         this.handCount = var3;
         this.lives = var4;
         this.score = var5;
         this.passed = var6;
         this.scoreBadge = var7;
         this.repaint();
      }

      protected void paintComponent(Graphics var1) {
         Graphics2D var2 = (Graphics2D)var1.create();
         var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         var2.setColor(new Color(18, 15, 13, 170));
         var2.fillRoundRect(0, 0, this.getWidth() - 1, this.getHeight() - 1, 10, 10);
         var2.setColor(new Color(BoardView.GOLD.getRed(), BoardView.GOLD.getGreen(), BoardView.GOLD.getBlue(), 110));
         var2.drawRoundRect(0, 0, this.getWidth() - 1, this.getHeight() - 1, 10, 10);
         var2.setColor(Color.WHITE);
         var2.setFont(new Font("SansSerif", 1, 13));
         var2.drawString(this.trim(this.name, this.getWidth() - 76, var2), 10, 20);
         var2.setColor(UiTheme.MUTED);
         var2.setFont(new Font("SansSerif", 0, 11));
         var2.drawString(this.trim(this.faction, this.getWidth() - 76, var2), 10, 36);
         byte var3 = 10;
         byte var4 = 44;
         var2.setColor(new Color(45, 38, 32, 220));
         var2.fillRoundRect(var3, var4, 52, 22, 6, 6);
         var2.setColor(BoardView.GOLD);
         var2.drawRoundRect(var3, var4, 52, 22, 6, 6);
         BufferedImage var5 = TextureLoader.get("card_back.png");
         if (var5 != null) {
            var2.drawImage(var5, var3 + 4, var4 + 3, 11, 16, (ImageObserver)null);
         }

         var2.setColor(Color.WHITE);
         var2.setFont(new Font("SansSerif", 1, 11));
         var2.drawString(String.valueOf(this.handCount), var3 + 22, var4 + 15);

         for(int var6 = 0; var6 < 2; ++var6) {
            int var7 = 70 + var6 * 20;
            boolean var8 = var6 < this.lives;
            var2.setColor(var8 ? new Color(220, 36, 44) : new Color(48, 42, 38));
            var2.fillOval(var7, var4 + 2, 16, 16);
            var2.setColor(var8 ? new Color(255, 190, 185) : BoardView.GOLD);
            var2.drawOval(var7, var4 + 2, 16, 16);
         }

         if (this.passed) {
            var2.setColor(new Color(150, 42, 48, 220));
            var2.fillRoundRect(116, 16, 58, 18, 6, 6);
            var2.setColor(Color.WHITE);
            var2.setFont(new Font("SansSerif", 1, 10));
            var2.drawString("PASSED", 122, 29);
         }

         if (this.scoreBadge != null) {
            this.scoreBadge.setScore(this.score);
            Graphics var9 = var2.create(this.getWidth() - 58, 9, 52, 52);
            this.scoreBadge.paint(var9);
            var9.dispose();
         }

         var2.dispose();
      }

      private String trim(String var1, int var2, Graphics2D var3) {
         if (var1 == null) {
            return "";
         } else {
            FontMetrics var4 = var3.getFontMetrics();
            if (var4.stringWidth(var1) <= var2) {
               return var1;
            } else {
               String var5;
               for(var5 = var1; !var5.isEmpty() && var4.stringWidth(var5 + "...") > var2; var5 = var5.substring(0, var5.length() - 1)) {
               }

               return var5 + "...";
            }
         }
      }
   }

   private final class WeatherBoxPanel extends JPanel {
      private final JPanel cards;
      private final JLabel empty;

      private WeatherBoxPanel() {
         Objects.requireNonNull(BoardView.this);
         super();
         this.cards = new JPanel(new FlowLayout(1, 4, 4));
         this.empty = new JLabel("Clear Weather", 0);
         this.setOpaque(false);
         this.setLayout(new BorderLayout(4, 4));
         this.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(BoardView.GOLD.getRed(), BoardView.GOLD.getGreen(), BoardView.GOLD.getBlue(), 120), 1), BorderFactory.createEmptyBorder(6, 6, 6, 6)));
         JLabel var2 = new JLabel("WEATHER", 0);
         var2.setForeground(BoardView.GOLD);
         var2.setFont(new Font("SansSerif", 1, 11));
         this.add(var2, "North");
         this.cards.setOpaque(false);
         this.empty.setForeground(UiTheme.MUTED);
         this.empty.setFont(new Font("SansSerif", 2, 11));
         JPanel var3 = new JPanel(new BorderLayout());
         var3.setOpaque(false);
         var3.add(this.cards, "Center");
         var3.add(this.empty, "South");
         this.add(var3, "Center");
      }

      private void setPanelWidth(int var1) {
         this.setPreferredSize(new Dimension(var1, 118));
         this.setMaximumSize(new Dimension(var1, 118));
         this.revalidate();
      }

      private void setWeather(List<GameSnapshot.WeatherRef> var1) {
         this.cards.removeAll();
         boolean var2 = var1 != null && !var1.isEmpty();
         this.empty.setVisible(!var2);
         if (var2) {
            for(GameSnapshot.WeatherRef var4 : var1) {
               CardPanel var5 = new CardPanel(var4.card().card(), false, 44, 66);
               var5.setToolTipText(UiTheme.cardTooltip(var4.card().card(), var4.card().breakdown(), (String)null));
               this.cards.add(var5);
            }
         }

         this.cards.revalidate();
         this.cards.repaint();
      }
   }

   private final class LeaderCardPanel extends JPanel {
      private String name;
      private String description;
      private Karta.Faction faction;
      private int cardW;
      private int cardH;

      private LeaderCardPanel() {
         Objects.requireNonNull(BoardView.this);
         super();
         this.name = "";
         this.description = "";
         this.cardW = 180;
         this.cardH = 100;
         this.setOpaque(false);
         this.setToolTipText("Leader");
      }

      private void setCardSize(int var1, int var2) {
         this.cardW = var1;
         this.cardH = var2;
         Dimension var3 = new Dimension(var1, var2);
         this.setPreferredSize(var3);
         this.setMaximumSize(var3);
         this.revalidate();
         this.repaint();
      }

      private void setLeader(String var1, Karta.Faction var2, String var3) {
         this.name = var1 == null ? "" : var1;
         this.faction = var2;
         this.description = var3 == null ? "" : var3;
         String var10000 = this.escapeHtml(this.name);
         String var4 = "<html><b>" + var10000 + "</b><br>" + this.escapeHtml(var2 == null ? "" : UiTheme.faction(var2)) + "<br>" + this.escapeHtml(this.description) + "</html>";
         this.setToolTipText(var4);
         this.repaint();
      }

      private String escapeHtml(String var1) {
         return var1 == null ? "" : var1.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
      }

      protected void paintComponent(Graphics var1) {
         Graphics2D var2 = (Graphics2D)var1.create();
         var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         int var3 = (this.getWidth() - this.cardW) / 2;
         int var4 = (this.getHeight() - this.cardH) / 2;
         var2.setColor(new Color(18, 15, 13, 170));
         var2.fillRoundRect(var3, var4, this.cardW, this.cardH, 10, 10);
         var2.setColor(new Color(BoardView.GOLD.getRed(), BoardView.GOLD.getGreen(), BoardView.GOLD.getBlue(), 120));
         var2.drawRoundRect(var3, var4, this.cardW, this.cardH, 10, 10);
         BufferedImage var5 = TextureLoader.get("card_back.png");
         int var6 = Math.max(44, (int)((double)this.cardH * 0.68));
         if (var5 != null) {
            var2.drawImage(var5, var3 + 8, var4 + 8, var6, this.cardH - 16, (ImageObserver)null);
         }

         int var7 = var3 + var6 + 16;
         int var8 = this.cardW - var6 - 24;
         var2.setColor(BoardView.GOLD);
         var2.setFont(new Font("SansSerif", 1, 11));
         var2.drawString(this.trim(this.faction == null ? "Leader" : UiTheme.faction(this.faction), var8, var2), var7, var4 + 24);
         var2.setColor(Color.WHITE);
         var2.setFont(new Font("SansSerif", 1, 13));
         var2.drawString(this.trim(this.name.isEmpty() ? "Leader" : this.name, var8, var2), var7, var4 + 44);
         var2.setColor(UiTheme.MUTED);
         var2.setFont(new Font("SansSerif", 0, 10));
         this.drawWrapped(var2, this.description, var7, var4 + 60, var8, 12, 3);
         var2.dispose();
      }

      private String trim(String var1, int var2, Graphics2D var3) {
         if (var1 == null) {
            return "";
         } else {
            FontMetrics var4 = var3.getFontMetrics();
            if (var4.stringWidth(var1) <= var2) {
               return var1;
            } else {
               String var5;
               for(var5 = var1; !var5.isEmpty() && var4.stringWidth(var5 + "...") > var2; var5 = var5.substring(0, var5.length() - 1)) {
               }

               return var5 + "...";
            }
         }
      }

      private void drawWrapped(Graphics2D var1, String var2, int var3, int var4, int var5, int var6, int var7) {
         if (var2 != null && !var2.isBlank()) {
            FontMetrics var8 = var1.getFontMetrics();
            StringBuilder var9 = new StringBuilder();
            int var10 = 0;

            for(String var14 : var2.split("\\s+")) {
               String var15 = var9.isEmpty() ? var14 : String.valueOf(var9) + " " + var14;
               if (var8.stringWidth(var15) > var5 && !var9.isEmpty()) {
                  var1.drawString(var9.toString(), var3, var4 + var10 * var6);
                  ++var10;
                  if (var10 >= var7) {
                     return;
                  }

                  var9.setLength(0);
                  var9.append(var14);
               } else {
                  var9.setLength(0);
                  var9.append(var15);
               }
            }

            if (var10 < var7 && !var9.isEmpty()) {
               var1.drawString(var9.toString(), var3, var4 + var10 * var6);
            }

         }
      }
   }

   private final class MedicOverlayPanel extends JPanel {
      private final List<CardPanel> cards;
      private final Rectangle stripBounds;
      private final Rectangle leftBtn;
      private final Rectangle rightBtn;
      private int hovered;

      private MedicOverlayPanel() {
         Objects.requireNonNull(BoardView.this);
         super();
         this.cards = new ArrayList();
         this.stripBounds = new Rectangle();
         this.leftBtn = new Rectangle();
         this.rightBtn = new Rectangle();
         this.hovered = -1;
         this.setOpaque(false);
         this.setVisible(false);
         this.addMouseMotionListener(new MouseAdapter() {
            {
               Objects.requireNonNull(MedicOverlayPanel.this);
            }

            public void mouseMoved(MouseEvent var1) {
               MedicOverlayPanel.this.updateHover(var1.getPoint());
            }
         });
         this.addMouseListener(new MouseAdapter() {
            {
               Objects.requireNonNull(MedicOverlayPanel.this);
            }

            public void mouseExited(MouseEvent var1) {
               if (MedicOverlayPanel.this.hovered != -1) {
                  MedicOverlayPanel.this.hovered = -1;
                  MedicOverlayPanel.this.repaint();
               }

            }

            public void mouseClicked(MouseEvent var1) {
               if (BoardView.this.isMedicMode()) {
                  Point var2 = var1.getPoint();
                  if (MedicOverlayPanel.this.leftBtn.contains(var2)) {
                     MedicOverlayPanel.this.scrollBy(-MedicOverlayPanel.this.cardStep());
                  } else if (MedicOverlayPanel.this.rightBtn.contains(var2)) {
                     MedicOverlayPanel.this.scrollBy(MedicOverlayPanel.this.cardStep());
                  } else {
                     int var3 = MedicOverlayPanel.this.cardIndexAt(var2);
                     if (var3 >= 0) {
                        BoardView.this.medicSelectedIndex = var3;
                        BoardView.this.activateMedicSelection();
                     }

                  }
               }
            }
         });
         this.addMouseWheelListener((var2) -> {
            if (BoardView.this.isMedicMode()) {
               int var3 = var2.getWheelRotation() == 0 ? (var2.getPreciseWheelRotation() > (double)0.0F ? 1 : -1) : var2.getWheelRotation();
               this.scrollBy(var3 * this.cardStep());
            }
         });
      }

      private int cardW() {
         return BoardView.clamp(this.getWidth() / 9, 130, 180);
      }

      private int cardH() {
         return (int)Math.round((double)this.cardW() * (double)1.5F);
      }

      private int gap() {
         return 18;
      }

      private int cardStep() {
         return this.cardW() + this.gap();
      }

      private void layoutStrip() {
         this.cards.clear();
         int var1 = this.cardW();
         int var2 = this.cardH();
         int var3 = BoardView.this.medicOptions.isEmpty() ? 0 : BoardView.this.medicOptions.size() * var1 + (BoardView.this.medicOptions.size() - 1) * this.gap();
         int var4 = Math.max(1, this.getWidth() - 140);
         int var5 = var3 <= var4 ? (this.getWidth() - var3) / 2 : 70 - BoardView.this.medicScrollX;
         int var6 = this.getHeight() / 2 - var2 / 2 + 20;
         this.stripBounds.setBounds(70, var6, this.getWidth() - 140, var2);

         for(int var7 = 0; var7 < BoardView.this.medicOptions.size(); ++var7) {
            CardInstance var8 = (CardInstance)BoardView.this.medicOptions.get(var7);
            CardPanel var9 = new CardPanel(var8.card(), false, var1, var2);
            var9.setBounds(var5 + var7 * this.cardStep(), var6, var1, var2);
            this.cards.add(var9);
         }

         this.clampScroll(var3, var4);
         if (var3 > var4) {
            int var10 = this.getHeight() / 2 - 24;
            this.leftBtn.setBounds(16, var10, 44, 48);
            this.rightBtn.setBounds(this.getWidth() - 60, var10, 44, 48);
         } else {
            this.leftBtn.setBounds(0, 0, 0, 0);
            this.rightBtn.setBounds(0, 0, 0, 0);
         }

      }

      private void clampScroll(int var1, int var2) {
         int var3 = Math.max(0, var1 - var2);
         BoardView.this.medicScrollX = BoardView.clamp(BoardView.this.medicScrollX, 0, var3);
      }

      private void scrollBy(int var1) {
         if (BoardView.this.isMedicMode()) {
            int var2 = this.cardW();
            int var3 = BoardView.this.medicOptions.isEmpty() ? 0 : BoardView.this.medicOptions.size() * var2 + (BoardView.this.medicOptions.size() - 1) * this.gap();
            int var4 = Math.max(1, this.getWidth() - 140);
            BoardView.this.medicScrollX = BoardView.clamp(BoardView.this.medicScrollX + var1, 0, Math.max(0, var3 - var4));
            this.repaint();
         }
      }

      void ensureSelectedVisible() {
         int var1 = this.cardW();
         int var2 = BoardView.this.medicOptions.isEmpty() ? 0 : BoardView.this.medicOptions.size() * var1 + (BoardView.this.medicOptions.size() - 1) * this.gap();
         int var3 = Math.max(1, this.getWidth() - 140);
         if (var2 <= var3) {
            BoardView.this.medicScrollX = 0;
         } else {
            int var4 = BoardView.this.medicSelectedIndex * this.cardStep();
            int var5 = var4 + var1;
            if (var4 - BoardView.this.medicScrollX < 0) {
               BoardView.this.medicScrollX = var4;
            }

            if (var5 - BoardView.this.medicScrollX > var3) {
               BoardView.this.medicScrollX = var5 - var3;
            }

            this.clampScroll(var2, var3);
         }
      }

      private int cardIndexAt(Point var1) {
         this.layoutStrip();

         for(int var2 = this.cards.size() - 1; var2 >= 0; --var2) {
            if (((CardPanel)this.cards.get(var2)).getBounds().contains(var1)) {
               return var2;
            }
         }

         return -1;
      }

      private void updateHover(Point var1) {
         int var2 = this.cardIndexAt(var1);
         if (var2 != this.hovered) {
            this.hovered = var2;
            this.setCursor(var2 < 0 && !this.leftBtn.contains(var1) && !this.rightBtn.contains(var1) ? Cursor.getDefaultCursor() : Cursor.getPredefinedCursor(12));
            this.repaint();
         }

      }

      protected void paintComponent(Graphics var1) {
         if (BoardView.this.isMedicMode()) {
            this.layoutStrip();
            Graphics2D var2 = (Graphics2D)var1.create();
            var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            var2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            var2.setColor(new Color(10, 8, 6, 210));
            var2.fillRect(0, 0, this.getWidth(), this.getHeight());
            var2.setColor(BoardView.GOLD);
            var2.setFont(new Font("Serif", 1, 34));
            String var3 = "Medic — Choose a unit to revive";
            FontMetrics var4 = var2.getFontMetrics();
            var2.drawString(var3, (this.getWidth() - var4.stringWidth(var3)) / 2, this.getHeight() / 2 - this.cardH() / 2 - 28);
            var2.setColor(new Color(230, 220, 190));
            var2.setFont(new Font("SansSerif", 0, 16));
            String var5 = "Click a card or use Left/Right arrows + ENTER";
            var2.drawString(var5, (this.getWidth() - var2.getFontMetrics().stringWidth(var5)) / 2, this.getHeight() / 2 - this.cardH() / 2 - 6);

            for(int var6 = 0; var6 < this.cards.size(); ++var6) {
               CardPanel var7 = (CardPanel)this.cards.get(var6);
               Rectangle var8 = var7.getBounds();
               boolean var9 = var6 == BoardView.this.medicSelectedIndex;
               boolean var10 = var6 == this.hovered;
               int var11 = !var9 && !var10 ? 0 : 12;
               Graphics2D var12 = (Graphics2D)var2.create(var8.x, var8.y - var11, var8.width, var8.height);
               var7.setSelected(var9 || var10);
               var7.paint(var12);
               var12.dispose();
               if (var9 || var10) {
                  var2.setColor(var9 ? BoardView.GOLD : new Color(120, 220, 255));
                  var2.setStroke(new BasicStroke(var9 ? 3.0F : 2.0F));
                  var2.drawRoundRect(var8.x - 2, var8.y - var11 - 2, var8.width + 4, var8.height + 4, 12, 12);
               }
            }

            if (this.leftBtn.width > 0) {
               this.drawEdgeButton(var2, this.leftBtn, "<", BoardView.this.medicScrollX > 0);
            }

            if (this.rightBtn.width > 0) {
               int var13 = BoardView.this.medicOptions.size() * this.cardW() + Math.max(0, BoardView.this.medicOptions.size() - 1) * this.gap();
               int var15 = Math.max(1, this.getWidth() - 140);
               this.drawEdgeButton(var2, this.rightBtn, ">", BoardView.this.medicScrollX < Math.max(0, var13 - var15));
            }

            if (this.hovered >= 0 && this.hovered < BoardView.this.medicOptions.size()) {
               CardInstance var14 = (CardInstance)BoardView.this.medicOptions.get(this.hovered);
               String var16 = UiTheme.cardTooltip(var14.card(), (StrengthBreakdown)null, (String)null);
               if (var16 != null) {
                  String var17 = var16.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
                  var2.setFont(new Font("SansSerif", 0, 13));
                  FontMetrics var18 = var2.getFontMetrics();
                  int var19 = Math.min(520, var18.stringWidth(var17) + 20);
                  int var20 = BoardView.clamp(((CardPanel)this.cards.get(this.hovered)).getX(), 20, this.getWidth() - var19 - 20);
                  int var21 = this.getHeight() / 2 + this.cardH() / 2 + 40;
                  var2.setColor(new Color(20, 16, 12, 230));
                  var2.fillRoundRect(var20, var21, var19, 28, 10, 10);
                  var2.setColor(UiTheme.GOLD_DIM);
                  var2.drawRoundRect(var20, var21, var19, 28, 10, 10);
                  var2.setColor(new Color(235, 225, 200));
                  var2.drawString(var18.stringWidth(var17) > var19 - 20 ? var17.substring(0, Math.max(0, var17.length() - 3)) + "..." : var17, var20 + 10, var21 + 18);
               }
            }

            var2.dispose();
         }
      }

      private void drawEdgeButton(Graphics2D var1, Rectangle var2, String var3, boolean var4) {
         var1.setColor(new Color(20, 16, 12, var4 ? 220 : 120));
         var1.fillRoundRect(var2.x, var2.y, var2.width, var2.height, 10, 10);
         var1.setColor(var4 ? BoardView.GOLD : UiTheme.GOLD_DIM);
         var1.setStroke(new BasicStroke(2.0F));
         var1.drawRoundRect(var2.x, var2.y, var2.width, var2.height, 10, 10);
         var1.setFont(new Font("SansSerif", 1, 28));
         FontMetrics var5 = var1.getFontMetrics();
         var1.drawString(var3, var2.x + (var2.width - var5.stringWidth(var3)) / 2, var2.y + (var2.height + var5.getAscent()) / 2 - 6);
      }
   }
}
