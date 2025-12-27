package util;
import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

public class WarningPopup {
	/**
	 * Shows a warning pop-up. Method is blocking
	 * @param message the message to be shown
	 * @param title the title of the window that will be opened
	 * @param timeOut time, measured in seconds, after which the window will be closed
	 * 
	 * */
    public static void showWarningPopup(String message, String title, int timeOut) {
        // Create the JOptionPane with a warning message
        JOptionPane optionPane = new JOptionPane(message, JOptionPane.WARNING_MESSAGE);
        JDialog dialog = optionPane.createDialog(title);
        dialog.setAlwaysOnTop(true); // Ensures the dialog stays on top

        // Use a Timer to close the dialog after 2 seconds (2000 milliseconds)
        Timer timer = new Timer(timeOut*1000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialog.dispose(); // Close the dialog
            }
        });
        timer.setRepeats(false); // Ensures the timer runs only once
        timer.start();

        // Make the dialog visible
        dialog.setVisible(true);
    }
    
    /**
     * shows a warning pop-up, that after 2 seconds closes. Method is blocking
     * @param message the message to be shown
     * @param title the title of the window
     * */
    public static void showWarningPopup(String message, String title) {
    	showWarningPopup(message, title, 2);
    }
}   