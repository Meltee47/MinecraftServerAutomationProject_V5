package ui.components;

import javax.swing.*;
import java.awt.*;

public class PlaceholderTextField extends JTextField {
	private static final long serialVersionUID = 1L;
	
	private String placeholder;

    public PlaceholderTextField(String placeholder) {
        this.placeholder = placeholder;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        if (getText().isEmpty()) { //  && !isFocusOwner()
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(Color.GRAY); // Gray text
            Insets insets = getInsets();
            FontMetrics fm = g2.getFontMetrics();
            int x = insets.left;
            int y = getHeight() / 2 + fm.getAscent() / 2 - 2;
            g2.drawString(placeholder, x, y);
            g2.dispose();
        }
    }
    //
}