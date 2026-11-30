package gwint;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;
import java.util.Objects;
import javax.swing.JPanel;

final class CardPanel extends JPanel {
   static final int W = 160;
   static final int H = 240;
   private final Karta karta;
   private final boolean faceDown;
   private final int width;
   private final int height;
   private boolean selected;
   private boolean targeted;
   private Integer effectiveStrength;
   private boolean buffed;
   private boolean weathered;
   private boolean transformed;

   CardPanel(Karta var1) {
      this(var1, false, 160, 240);
   }

   CardPanel(Karta var1, boolean var2) {
      this(var1, var2, 160, 240);
   }

   CardPanel(Karta var1, boolean var2, int var3, int var4) {
      this.karta = var1;
      this.faceDown = var2;
      this.width = var3;
      this.height = var4;
      this.setPreferredSize(new Dimension(var3, var4));
      this.setOpaque(false);
   }

   void setSelected(boolean var1) {
      if (this.selected != var1) {
         this.selected = var1;
         this.repaint();
      }

   }

   void setTargeted(boolean var1) {
      if (this.targeted != var1) {
         this.targeted = var1;
         this.repaint();
      }

   }

   void setStrengthState(Integer var1, boolean var2, boolean var3, boolean var4) {
      boolean var5 = !Objects.equals(this.effectiveStrength, var1) || this.buffed != var2 || this.weathered != var3 || this.transformed != var4;
      this.effectiveStrength = var1;
      this.buffed = var2;
      this.weathered = var3;
      this.transformed = var4;
      if (var5) {
         this.repaint();
      }

   }

   protected void paintComponent(Graphics var1) {
      Graphics2D var2 = (Graphics2D)var1.create();
      var2.scale((double)this.width / (double)160.0F, (double)this.height / (double)240.0F);
      var2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      var2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      var2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      if (this.faceDown) {
         this.draw(var2, "card_back.png", 0, 0, 160, 240);
      } else {
         this.paintFace(var2);
      }

      if (this.targeted) {
         var2.setColor(new Color(116, 224, 255, 120));
         var2.setStroke(new BasicStroke(6.0F));
         var2.drawRoundRect(4, 4, 152, 232, 14, 14);
         var2.setColor(new Color(255, 214, 110, 190));
         var2.setStroke(new BasicStroke(2.5F));
         var2.drawRoundRect(6, 6, 148, 228, 12, 12);
      }

      if (this.selected) {
         this.draw(var2, "selection_highlight.png", 0, 0, 160, 240);
      }

      var2.dispose();
   }

   private void paintFace(Graphics2D var1) {
      boolean var2 = this.karta.getType() == Karta.Type.HERO;
      boolean var3 = this.karta.getType() == Karta.Type.SPECIAL;
      var1.setColor(new Color(45, 38, 32));
      var1.fillRoundRect(0, 0, 160, 240, 14, 14);
      this.draw(var1, "art_placeholder.png", 8, 8, 144, 224);
      this.draw(var1, "frame_basic.png", 0, 0, 160, 240);
      Font var4 = new Font("SansSerif", 1, 26);

      String var5;
      for(var5 = this.karta.getName() == null ? "?" : this.karta.getName(); var1.getFontMetrics(var4).stringWidth(var5) > 144 && var4.getSize() > 9; var4 = var4.deriveFont((float)var4.getSize() - 1.0F)) {
      }

      var1.setFont(var4);
      var1.setColor(Color.BLACK);
      this.center(var1, var5, 82, 212);
      var1.setColor(Color.WHITE);
      this.center(var1, var5, 80, 210);
      if (!var3) {
         this.draw(var1, var2 ? "circle_hero.png" : "circle_normal.png", 6, 6, 42, 42);
         int var6 = this.effectiveStrength == null ? this.karta.getPower() : this.effectiveStrength;
         Color var7 = Color.BLACK;
         if (this.buffed && !var2) {
            var7 = new Color(72, 170, 78);
         } else if (this.weathered && !var2) {
            var7 = new Color(170, 60, 60);
         }

         var1.setFont(new Font("SansSerif", 1, 22));
         var1.setColor(new Color(255, 255, 255, 140));
         this.center(var1, String.valueOf(var6), 28, 29);
         var1.setColor(var7);
         this.center(var1, String.valueOf(var6), 27, 28);
      }

      if (this.transformed) {
         var1.setColor(new Color(78, 58, 28, 210));
         var1.fillRoundRect(34, 10, 92, 20, 10, 10);
         var1.setColor(new Color(255, 214, 140));
         var1.setFont(new Font("SansSerif", 1, 11));
         this.center(var1, "TRANSFORMED", 80, 20);
      }

      String var8 = this.rowIcon();
      if (var8 != null) {
         this.draw(var1, var8, 10, 56, 34, 34);
      }

      if (this.hasAbility()) {
         this.draw(var1, "circle_special.png", 10, 96, 34, 34);
         var1.setFont(new Font("SansSerif", 1, 16));
         var1.setColor(Color.WHITE);
         this.center(var1, this.abilityLetter(), 27, 114);
      }

      if (var2) {
         var1.setColor(new Color(255, 200, 60));
         var1.setStroke(new BasicStroke(2.0F));
         var1.drawRoundRect(1, 1, 157, 237, 14, 14);
      }

   }

   private String rowIcon() {
      if (this.karta.getRow() == null) {
         return null;
      } else {
         String var10000;
         switch (this.karta.getRow()) {
            case PRZOD -> var10000 = "icon_melee.png";
            case SRODEK -> var10000 = "icon_range.png";
            case TYL -> var10000 = "icon_siege.png";
            case OTHER -> var10000 = "icon_special.png";
            default -> throw new MatchException((String)null, (Throwable)null);
         }

         return var10000;
      }
   }

   private String abilityLetter() {
      return UiTheme.abilityBadge(this.karta);
   }

   private boolean hasAbility() {
      return UiTheme.hasAbilityBadge(this.karta);
   }

   private void draw(Graphics2D var1, String var2, int var3, int var4, int var5, int var6) {
      BufferedImage var7 = TextureLoader.get(var2);
      if (var7 != null) {
         var1.drawImage(var7, var3, var4, var5, var6, (ImageObserver)null);
      }

   }

   private void center(Graphics2D var1, String var2, int var3, int var4) {
      FontMetrics var5 = var1.getFontMetrics();
      var1.drawString(var2, var3 - var5.stringWidth(var2) / 2, var4 + (var5.getAscent() - var5.getDescent()) / 2);
   }
}
