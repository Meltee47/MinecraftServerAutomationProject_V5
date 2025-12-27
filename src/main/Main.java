package main;

/* 
 * To be added in future:
 * upload the cloudConfig once when START is pressed and once when MCserver is started successfully
 * ^^ similar to STOP
 * ^^ What do other users (PC) see and how to display this info correctly ?
 * 
 * 
 * */

import model.AppConfig;
import model.StartupException;
import service.MegaService;
import service.MinecraftService;
import service.NetworkService;
import service.Orchestrator;
import ui.MainWindow;

import javax.swing.*;
import java.io.PrintStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main {

    // Worker per eseguire operazioni pesanti senza bloccare la GUI
    private static final ExecutorService ioWorker = Executors.newSingleThreadExecutor();
    
    // Riferimento alla finestra principale
    private static MainWindow window;

    public static void main(String[] args) {
        
        // 1. Avvia la GUI immediatamente (Vuota e disabilitata)
        SwingUtilities.invokeLater(() -> {
            // Creiamo l'Orchestrator come null inizialmente
            window = new MainWindow(null);
            
            // Reindirizziamo System.out e System.err verso la JTextArea dell'app
            redirectSystemStreams(window);

            // 2. Avvia il caricamento del Backend in background
            startBackgroundWorker();
        });
        
    }
    
    private static void startBackgroundWorker() {
    	ioWorker.submit(() -> {
        	// Dentro ioWorker.submit(() -> { ...
            try {
            	// === IL TRUCCO MAGICO ===
                // Aspettiamo 500ms (o 1000ms) per dare tempo a Swing di disegnare 
                // la finestra vuota e all'utente di vederla apparire.
                // Questo NON blocca la grafica, perché siamo nel thread ioWorker!
                Thread.sleep(1000); 
                // ========================
                
                System.out.println("Avvio applicazione...");
                AppConfig config = new AppConfig();
                config.init();

                // --- FASE 1: Creazione e Validazione Servizi ---
                
                // Rete
                NetworkService net = new NetworkService();
                net.init(); // <--- Se fallisce, salta subito al catch (StartupException)
                
                // Mega
                MegaService mega = new MegaService(config);
                mega.init(); // <--- Se fallisce, lancia StartupException
                
                // Minecraft
                MinecraftService mc = new MinecraftService(config);
//                mc.init(); // Se serve anche qui

                // --- FASE 2: Orchestrator ---
                // Se arriviamo qui, siamo sicuri che i servizi funzionano!
                Orchestrator orchestrator = new Orchestrator(config, net, mega, mc);

                if (window != null) {
                    orchestrator.setMainWindow(window);
                    window.onBackendReady(orchestrator);
                    
                    // Qui l'orchestrator può fare setup finali, ma il grosso è fatto
                    orchestrator.initializeApp(); 
                }

            } catch (StartupException e) {
                // GESTIONE ERRORI SPECIFICA (Quella che volevi tu)
//                System.err.println("Errore di avvio: " + e.getMessage());
                
                if (window != null) {
                    // Usiamo lo status contenuto nell'eccezione per colorare la label!
                    window.updateStatusLabel(e.getStatus().name(), "red");
                    window.appendAppLog("[FATAL] " + e.getMessage());
                }

            } catch (Exception e) {
                // GESTIONE ERRORI GENERICI (Bug del codice, NullPointer, ecc.)
                e.printStackTrace();
                if (window != null) {
                    window.updateStatusLabel("ERROR", "red");
                    window.appendAppLog("[CRASH] Errore imprevisto: " + e.getMessage());
                }
            }
        });
    }

    /**
     * Reindirizza System.out e System.err verso il pannello di log dell'applicazione.
     */
    private static void redirectSystemStreams(MainWindow win) {
        PrintStream guiStream = new PrintStream(new java.io.OutputStream() {
            @Override
            public void write(int b) {
                // Scrive un singolo carattere (non efficiente, ma necessario per l'Override)
                win.appendAppLog(String.valueOf((char) b));
            }
            
            @Override
            public void write(byte[] b, int off, int len) {
                // Scrive una stringa intera
                String s = new String(b, off, len);
                win.appendAppLog(s);
            }
        });

        System.setOut(guiStream);
        System.setErr(guiStream);
    }
}