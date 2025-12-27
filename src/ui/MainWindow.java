package ui;

import javax.swing.*;

import service.Orchestrator;
import ui.components.PlaceholderTextField;
import java.awt.*;

public class MainWindow extends JFrame {

    private static final long serialVersionUID = 1L;

    // Backend Reference
    private Orchestrator orch;
    
    // State Flags
    private boolean isSystemReady = false; // Blocca l'input finché non è true
    private boolean hadFatalError = false; // Non stampa [WARN] od altro se l'app s'è bloccata

    // UI Components
    private JPanel headerPanel;
    private JLabel statusLabel;	// Etichetta per info APP a sinistra
    private JLabel ipLabel;		// Etichetta per l'IP a destra
    
    private JTextArea serverLogArea;
    private JTextArea appLogArea;
    private PlaceholderTextField commandInput;

    private JButton infoButton, statusButton, startButton, stopButton, exitButton;

    public MainWindow(Orchestrator orchestrator) {
        super("Minecraft Server Console");
        this.orch = orchestrator;

        // Layout manager
        setLayout(new BorderLayout(10, 10));
        
        // 1. IMPORTANTE: Non chiudere subito l'app quando si preme la X
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        
        // 2. Aggiungi un "WindowListener" per intercettare la X
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent windowEvent) {
                askForExit(); // Chiama il nostro metodo centralizzato
            }
        });

        // ============================================================
        // 1. TOP: Header Panel (Status left, IP right)
        // ============================================================
        headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 0, 5)); // Un po' di margine

        statusLabel = new JLabel("Status: Initializing...");
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.BOLD));
        
        ipLabel = new JLabel("IP: --.--.--.--");
        ipLabel.setFont(ipLabel.getFont().deriveFont(Font.BOLD));
        ipLabel.setForeground(Color.DARK_GRAY);
        
        // Nascondi l'etichetta all'avvio
        ipLabel.setVisible(false);
        
        // Assumiamo che 'ipLabel' sia la tua JLabel che mostra l'indirizzo
        ipLabel.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR)); // Cambia cursore per far capire che è cliccabile
        ipLabel.setToolTipText("Clicca per scambiare tra IP Pubblico e Locale");

        ipLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
            	
            	/// ------------------------------------------------<DEBUG>----------------------------------------------
                // Chiama l'orchestrator
                if (orch != null) {
                	System.out.println("[DEBUG] Click sulla label IP rilevato!");
                    orch.toggleIpDisplay();
                }
            }
        });
        
        headerPanel.add(statusLabel, BorderLayout.WEST);
        headerPanel.add(ipLabel, BorderLayout.EAST);

        add(headerPanel, BorderLayout.NORTH);

        // ============================================================
        // 2. CENTER: Logs (Server + App)
        // ============================================================
        JPanel logPanel = new JPanel(new GridLayout(2, 1, 5, 5));

        serverLogArea = new JTextArea();
        serverLogArea.setEditable(false);
        // Aggiungiamo un bordo con titolo per chiarezza visiva
        JScrollPane serverScroll = new JScrollPane(serverLogArea);
        serverScroll.setBorder(BorderFactory.createTitledBorder("Minecraft Server Log"));
        logPanel.add(serverScroll);

        appLogArea = new JTextArea();
        appLogArea.setEditable(false);
        JScrollPane appScroll = new JScrollPane(appLogArea);
        appScroll.setBorder(BorderFactory.createTitledBorder("Application Log"));
        logPanel.add(appScroll);

        add(logPanel, BorderLayout.CENTER);

        // ============================================================
        // 3. BOTTOM: Commands + Buttons
        // ============================================================
        JPanel bottomPanel = new JPanel(new BorderLayout(5, 5));
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        // Command input field
        commandInput = new PlaceholderTextField(" Enter \"cmd \" for app commands, else for minecraft commands");
        bottomPanel.add(commandInput, BorderLayout.NORTH);

        // Handler per l'invio dei comandi
        commandInput.addActionListener(_ -> {
            String cmd = commandInput.getText().trim();
            commandInput.setText(""); // Pulisce sempre il campo
            
            if (cmd.isEmpty()) return;

            // Eseguiamo
            dispatchCommand(cmd);
        });

        // Buttons panel
        JPanel buttonPanel = new JPanel(new BorderLayout());

        JPanel leftButtons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        infoButton = new JButton("INFO");
        statusButton = new JButton("STATUS");
        leftButtons.add(infoButton);
        leftButtons.add(statusButton);

        JPanel centerButtons = new JPanel(new FlowLayout(FlowLayout.CENTER));
        startButton = new JButton("START");
        stopButton = new JButton("STOP");
        centerButtons.add(startButton);
        centerButtons.add(stopButton);

        JPanel rightButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        exitButton = new JButton("EXIT");
        rightButtons.add(exitButton);

        buttonPanel.add(leftButtons, BorderLayout.WEST);
        buttonPanel.add(centerButtons, BorderLayout.CENTER);
        buttonPanel.add(rightButtons, BorderLayout.EAST);

        bottomPanel.add(buttonPanel, BorderLayout.SOUTH);
        add(bottomPanel, BorderLayout.SOUTH);

        // === Button listeners ===
        // Usiamo dispatchCommand per centralizzare la logica
        infoButton.addActionListener(_ -> dispatchCommand("cmd info"));
        statusButton.addActionListener(_ -> dispatchCommand("cmd status"));
        startButton.addActionListener(_ -> dispatchCommand("cmd start"));
        stopButton.addActionListener(_ -> dispatchCommand("cmd stop"));
        exitButton.addActionListener(_ -> askForExit());

        // Disabilita i bottoni all'avvio (tranne Exit)
        setControlsDisabled();

        // Final window setup
        setSize(900, 650); // Leggermente più grande per accomodare i due log
        setLocationRelativeTo(null);
        setVisible(true);
    }

    // ============================================================
    // METODI DI GESTIONE
    // ============================================================

    /**
     * Gestisce l'invio dei comandi verso l'Orchestrator o il Server
     */
    private void dispatchCommand(String command) {
        // 1. PROTEZIONE FATALE (Priorità assoluta)
        if (hadFatalError) {
            // Se c'è stato un errore fatale, rifiutiamo qualsiasi comando silenziosamente
            // oppure stampiamo il messaggio di errore UNA volta sola.
            if (!command.contains("FATAL")) { // Evitiamo loop strani
                appLogArea.append("[BLOCCO] Sistema arrestato per errore fatale. Riavvia l'app.\n");
                appLogArea.setCaretPosition(appLogArea.getDocument().getLength());
            }
            return; // <--- STOP QUI. Non fa nient'altro.
        }

        // 2. Controllo "Sistema Pronto" (Il tuo vecchio controllo)
        if (!isSystemReady) {
            if (command.equalsIgnoreCase("cmd exit") || command.equalsIgnoreCase("exit")) { ////////////////// QUA CHIAMA SYS.EXIT(0);
                askForExit(); /// -> dovrebbe arrivare qua solo se scrivo exit (o cmd exit) - line 175
            }
            appendAppLog("[WARN] Attendere il completamento del setup...");
            return;
        }

        // 3. Esecuzione comandi normale
        appendAppLog("\n");
        appendAppLog("> " + command);
        if (orch != null) {
             orch.executeCommand(command);
        }
    }

    // === Public methods for Update UI ===

    /**
     * Chiamare questo metodo con 'true' quando l'app ha finito il caricamento iniziale
     */
    public void setSystemReady(boolean ready) {
        this.isSystemReady = ready;
        
        SwingUtilities.invokeLater(() -> {
            // Info e Status sempre abilitati visivamente (il controllo è in dispatchCommand)
            infoButton.setEnabled(true);
            statusButton.setEnabled(true);
            
            // IMPORTANTE: All'inizio del "Ready", Start e Stop partono DISABILITATI
            // Sarà l'Orchestrator a chiamare 'updateButtonStates' con la logica corretta
            // (es. se IP = 0.0.0.0 -> abilita Start)
            startButton.setEnabled(false);
            stopButton.setEnabled(false);
        });
    }
    
    /**
     * Pulisce l'area di testo del log del server.
     * Utile quando si riavvia il server per avere una console pulita.
     */
    public void clearServerLog() {
        SwingUtilities.invokeLater(() -> {
            serverLogArea.setText("");
        });
    }

    public void updateStatusLabel(String text, String color) {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText("Status: " + text);
            
            switch (color.toLowerCase()) {
                case "green" -> statusLabel.setForeground(Color.GREEN.darker());
                case "orange" -> statusLabel.setForeground(Color.ORANGE.darker());
                case "red" -> statusLabel.setForeground(Color.RED);
                case "blue" -> statusLabel.setForeground(Color.BLUE.brighter());
                default -> statusLabel.setForeground(Color.BLACK);
            }
            if(color.toLowerCase().equals("blue")) appendServerLog("[[ SERVER HOSTED REMOTELY ]]");
        });
    }

    /**
     * Aggiorna l'etichetta IP in alto a destra.
     * Passare 'null', stringa vuota o "0.0.0.0" per nascondere l'etichetta.
     */
    public void updateIpLabel(String ip) {
        SwingUtilities.invokeLater(() -> {
            if (ip == null || ip.trim().isEmpty() || ip.equalsIgnoreCase("0.0.0.0")) {
                // Se non c'è IP, nascondi il componente
                ipLabel.setVisible(false);
            } else {
                // Se c'è un IP, imposta il testo e rendi visibile
                ipLabel.setText("IP: " + ip);
                ipLabel.setVisible(true);
            }
            // Forza un ricalcolo rapido del layout per evitare glitch grafici
            // (spesso non serve, ma è una sicurezza in più con BorderLayout)
            headerPanel.revalidate();
            headerPanel.repaint();
        });
    }

    public void appendServerLog(String msg) {
        SwingUtilities.invokeLater(() -> {
        	
        	// If it detects MC server has finished starting up, please go update JLabel
        	if(msg.contains("Time elapsed:")) 
        		updateStatusLabel(model.ServerStatus.ON.name(), model.ServerStatus.ON.getColor(model.ServerStatus.ON));
        	
            serverLogArea.append(msg.trim() + "\n"); 
            serverLogArea.setCaretPosition(serverLogArea.getDocument().getLength());
        });
    }

    public void appendAppLog(String msg) {
        SwingUtilities.invokeLater(() -> {
            // Se il messaggio è vuoto o null, ignoriamo
            if (msg == null || (msg.trim().isEmpty() && !msg.equals("\n")) ) return;

            // 1. Rilevamento automatico dell'errore fatale
            if (msg.contains("[FATAL]") || msg.contains("[CRITICAL]")) {
                hadFatalError = true;
                // Disabilitiamo l'interfaccia per sicurezza visiva
                setControlsDisabled(); 
            }
            
            // 2. Stampa del messaggio
            // È meglio stampare sempre il messaggio originale per capire cosa succede.
            appLogArea.append(msg.trim() + "\n");
            appLogArea.setCaretPosition(appLogArea.getDocument().getLength());
        });
    }

    public void setControlsDisabled() {
        infoButton.setEnabled(false);
        statusButton.setEnabled(false);
        startButton.setEnabled(false);
        stopButton.setEnabled(false);
        // Exit è sempre abilitato nel costruttore, non lo tocchiamo qui
    }

    /**
     * Gestisce lo stato dei pulsanti principali.
     * Chiamare questo metodo quando cambia lo stato del server (es. da STOPPED a RUNNING).
     * * @param canStart true se il server è spento E libero (IP 0.0.0.0)
     * @param canStop  true se il server è in esecuzione locale
     */
    public void updateButtonStates(boolean canStart, boolean canStop) {
        SwingUtilities.invokeLater(() -> {
            // START abilitato solo se il sistema è pronto E il server può partire
            startButton.setEnabled(isSystemReady && canStart);
            
            // STOP abilitato solo se il sistema è pronto E il server sta girando
            stopButton.setEnabled(isSystemReady && canStop);
            
            // Info e Status restano sempre attivi
            infoButton.setEnabled(true);
            statusButton.setEnabled(true);
        });
    }

	public void onBackendReady(Orchestrator orchestrator) {
		this.orch = orchestrator;
	}
	
	// --- METODO PRIVATO NELLA CLASSE MainWindow ---

	private void askForExit() {
	    if (orch != null) {
	        orch.requestExit(); // Deleghiamo la decisione al cervello
	    } else {
	        // Se l'orchestrator non c'è (es. errore in avvio), chiudiamo brutalmente
	        System.exit(0);
	    }
	}
}