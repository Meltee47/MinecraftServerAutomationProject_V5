package service;

import javax.swing.*;

import model.StartupException;

import java.awt.Color;
import java.io.*;
import java.util.Properties;

public class CredentialService {
    
    private static final String CREDENTIALS_FILE = "mega_secrets.properties";
    private String email = "";
    private String password = "";

    public boolean loadCredentials() throws StartupException {
        // 1. Prova a caricare da file
        File f = new File(CREDENTIALS_FILE);
        if (f.exists()) {
            try (FileInputStream in = new FileInputStream(f)) {
                Properties props = new Properties();
                props.load(in);
                this.email = props.getProperty("email");
                this.password = props.getProperty("password");
                
                if (isValid()) return true; // Trovate e valide!
            } catch (IOException e) {
                System.err.println("Errore lettura credenziali locali.");
            }
        }

        // 2. Se siamo qui, il file manca o è vuoto. CHIEDIAMO ALL'UTENTE.
        return promptUserForCredentials();
    }

    private boolean promptUserForCredentials() { return promptUserForCredentials("", false); }
    public boolean promptUserForCredentials(String again) { return promptUserForCredentials(again, false); }
    public boolean promptUserForCredentials(String again, boolean previousError) {
        // Creiamo un pannello custom con campo password mascherato
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        
        JTextField emailField = new JTextField(20);
        JPasswordField passField = new JPasswordField(20);
        JLabel errorEmail = new JLabel("should contain a \"@\" and a \".\" at least");
        errorEmail.setForeground(Color.RED);


        panel.add(new JLabel("Email MEGA:"));
        panel.add(emailField);
        if(previousError) panel.add(errorEmail);
        
        panel.add(Box.createVerticalStrut(10)); // Spaziatura
        panel.add(new JLabel("Password MEGA:"));
        panel.add(passField);


        // Mostra il Popup (Bloccante)
        int result = JOptionPane.showConfirmDialog(null, panel, 
                again.equalsIgnoreCase("again") ? "Richieste nuove credenziali MEGA" : "Credenziali MEGA richieste",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION) {
            this.email = emailField.getText().trim();
            this.password = new String(passField.getPassword()).trim();
            
            if (isValid()) {
                // OPZIONALE: Salva su file per la prossima volta
                saveCredentialsToFile(); 
                return true;
            } else {
                return promptUserForCredentials(again, true); // Riprova ricorsivamente
            }
        } else {
            // L'utente ha premuto Annulla o X
            return false;
        }
    }

    private void saveCredentialsToFile() {
        Properties props = new Properties();
        props.setProperty("email", email);
        props.setProperty("password", password);
        try (FileOutputStream out = new FileOutputStream(CREDENTIALS_FILE)) {
            props.store(out, "NON COMMITTARE SU GITHUB!");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private boolean isValid() {
        return email != null && 
        		!email.isEmpty() && 
        		email.contains("@") &&
        		email.contains(".") &&
        		//
        		password != null && 
        		!password.isEmpty()
        	;
    }

    // Getters
    public String getEmail() { return email; }
    public String getPassword() { return password; }
}