package service;

import model.AppConfig;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.*;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class MinecraftService {

    private AppConfig config;
    private Process serverProcess;
    private BufferedWriter commandWriter;
    private Thread outputReaderThread;
    
    // Flag locale per evitare stati inconsistenti
    private volatile boolean isProcessAlive = false;

    public MinecraftService(AppConfig config) {
        this.config = config;
    }
    
    // Per il callback
    private Runnable onServerStopCallback;

    public void setOnServerStopCallback(Runnable callback) {
        this.onServerStopCallback = callback;
    }

    /**
     * Tenta di avviare il server.
     * Gestisce automaticamente l'EULA.
     */
    public boolean startServer(Consumer<String> logCallback) {
        if (isRunning()) {
            logCallback.accept("[ERROR] Il server è già in esecuzione!");
            return false;
        }
        
        File jarFile = new File(config.getServerJarFolder(), "server.jar");
        File workingDir = jarFile.getParentFile(); // = localJarDir

        if (!jarFile.exists()) {
        	// If server.jar is not present, Call SetuoService.java to sort out things
//            util.ResourceHandler.extractResource("/server.jar", config.getServerJarFolder());
//            
//            // If file was not found in Resources / not extracted, prompt user for custom Path of "server.jar"
//            logCallback.accept("[ERROR] File jar non trovato: " + jarFile.getAbsolutePath());
//            if(!userFoundJarAndMoved()) return false;
        }

        // --- FIX EULA: Accettazione Automatica ---
        try {
            ensureEulaAccepted(workingDir, logCallback);
        } catch (IOException e) {
            logCallback.accept("[ERROR] Impossibile scrivere eula.txt: " + e.getMessage());
            return false;
        }

        try {
            // Costruzione comando con RAM dinamica da AppConfig
            ProcessBuilder pb = new ProcessBuilder(
                "java",
                "-Xms" + config.getMinRam(),
                "-Xmx" + config.getMaxRam(),
                "-jar",
                jarFile.getAbsolutePath(),
                "nogui"
            );

            pb.directory(workingDir);
            pb.redirectErrorStream(true);

            this.serverProcess = pb.start();
            this.isProcessAlive = true;

            // Setup input/output
            this.commandWriter = new BufferedWriter(new OutputStreamWriter(serverProcess.getOutputStream()));
            
            // Avvio lettura log
            startOutputReader(serverProcess.getInputStream(), logCallback);

            return true;

        } catch (IOException e) {
            e.printStackTrace();
            logCallback.accept("[CRASH] Errore avvio Java: " + e.getMessage());
            return false;
        }
    }

    /**
     * Invia il comando di stop e attende la chiusura.
     * Se il server si blocca, lo forza.
     */
    public void stopServer() {
        if (!isRunning()) return;

        // 1. Graceful Shutdown
        sendCommand("stop");

        // 2. Monitoraggio chiusura (opzionale ma consigliato per evitare zombie)
        // Lanciamo un thread che aspetta X secondi e poi uccide se necessario
        new Thread(() -> {
            try {
                if (serverProcess != null) {
                    // Aspetta fino a 30 secondi che il server salvi e chiuda
                    boolean closed = serverProcess.waitFor(30, TimeUnit.SECONDS);
                    
                    if (!closed) {
                        System.err.println("Server frozen during stop, forcing the stop.");
                        serverProcess.destroyForcibly();
                    }
                }
            } catch (InterruptedException e) {
                if (serverProcess != null) serverProcess.destroyForcibly();
            } finally {
                this.isProcessAlive = false;
            }
        }).start();
    }

    public void sendCommand(String command) {
        if (serverProcess != null && isProcessAlive && commandWriter != null) {
            try {
                commandWriter.write(command + "\n");
                commandWriter.flush();
            } catch (IOException e) {
                // Ignora se il server si sta chiudendo
            }
        }
    }

    /**
     * Metodo pubblico per controllare lo stato (sostituisce l'idea dell'Optional)
     */
    public boolean isRunning() {
        // Controllo doppio per sicurezza: flag locale E controllo processo OS
        return isProcessAlive && serverProcess != null && serverProcess.isAlive();
    }

    // ============================================================
    // HELPER PRIVATI
    // ============================================================

    private void ensureEulaAccepted(File dir, Consumer<String> logger) throws IOException {
        File eulaFile = new File(dir, "eula.txt");
        
        // Se non esiste, lo creiamo true. Se esiste, controlliamo se è false.
        boolean needRewrite = true;
        
        if (eulaFile.exists()) {
            // Leggiamo se è già true per evitare scritture inutili
            Properties props = new Properties();
            try (FileInputStream in = new FileInputStream(eulaFile)) {
                props.load(in);
            }
            if ("true".equalsIgnoreCase(props.getProperty("eula"))) {
                needRewrite = false;
            }
        }

        if (needRewrite) {
            logger.accept("[SYS] Accettazione automatica EULA in corso...");
            try (PrintWriter writer = new PrintWriter(eulaFile)) {
                writer.println("#By changing the setting below to TRUE you are indicating your agreement to our EULA (https://account.mojang.com/documents/minecraft_eula).");
                writer.println("eula=true");
            }
        }
    }

    private void startOutputReader(InputStream inputStream, Consumer<String> logger) {
        outputReaderThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    logger.accept(line);
                }
            } catch (IOException e) {
                // Stream chiuso
            } finally {
                this.isProcessAlive = false;
                logger.accept("--- SERVER TERMINATO ---");
                // Qui l'Orchestrator noterà che isRunning() ritorna false
                
                // avviso l'orchestator che il server è terminato
                if(onServerStopCallback != null) onServerStopCallback.run();
            }
        });
        outputReaderThread.setName("MC-Output-Reader");
        outputReaderThread.start();
    }
    
    //
    
    public static boolean isJarPresent() { return !"".equals(isJarPresent(Paths.get(AppConfig.LocalServerJarFolder).toAbsolutePath().normalize())); }
    private static String isJarPresent(Path p) {
    	
    	// Cerchiamo se dentro esiste "server.jar" -> .resolve() aggiunge automaticamente il separatore giusto (\ o /)
        Path expectedJar = p.resolve("server.jar"); 

        if (Files.exists(expectedJar) && Files.isRegularFile(expectedJar)) {
            
            // TROVATO! 
            // expectedJar already contains the "server.jar"
        	return expectedJar.toAbsolutePath().toString();
        	
        }
        return "";
    }
}