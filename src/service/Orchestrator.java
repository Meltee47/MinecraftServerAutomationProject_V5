package service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import model.AppConfig;
import model.AppStatus;
import model.CloudConfig;
import model.ServerStatus;
import model.StartupException;
import ui.MainWindow;
import util.FileUtils;
import util.WarningPopup;

public class Orchestrator {

	private AppConfig appConfig;
    private NetworkService netService;
    private MegaService megaService;
    private MinecraftService mcService;
    
    private MainWindow mainWindow; 
    private CloudConfig currentCloudConfig;
    
    public static boolean isJarAvailable = false; // to know if the server.jar is available

    public Orchestrator(AppConfig config, NetworkService net, MegaService mega, MinecraftService mc) {
        this.appConfig = config;
    	this.netService = net;
        this.megaService = mega;
        this.mcService = mc;
    }

    public void setMainWindow(MainWindow window) {
        this.mainWindow = window;
    }

    /**
     * Esegue la routine di avvio iniziale (Check internet, Mega, ecc.)
     * Chiamato dal Main -> ioWorker.
     */
    public void initializeApp() throws StartupException {
    	logApp("Esecuzione logica di avvio Orchestrator...");
    	//
    	//
    	// 1. Gestione Credenziali (NUOVO)
        CredentialService credService = new CredentialService();
        if (!credService.loadCredentials()) {
            // Se ritorna false, l'utente ha premuto ANNULLA.
            // Dobbiamo chiudere l'app.
            logApp("Credenziali non fornite. Arresto.");
            shutdownApplication(false); 
            return; // Stop flow
        }

        // 2. Passiamo le credenziali fresche al MegaService
        // (Devi aggiungere un metodo setCredentials o passarle al login)
        megaService.setCredentials(credService.getEmail(), credService.getPassword());

        // 3. Controllo MEGA (Installer e Login)
        // already done at init()
        
    	//
        // 1. Ricontrollo Internet (Ridondante se Main l'ha già fatto, ma male non fa)
        if (!netService.isInternetAvailable()) {
            throw new StartupException("Connessione persa durante l'inizializzazione.", AppStatus.CLIENT_OFFLINE);
        }

        // 2. Controllo Mega (Login e verifica)
        // Nota: MegaService.init() nel Main non ha fatto login, quindi qui tocca fare login.
        if (!megaService.isLoggedIn()) {
        	boolean logged = megaService.login();
            if (!logged) {
            	//try new set of credentials which will be saved overwriting previous ones
            	credService.promptUserForCredentials("again");
            	if(!megaService.login())
            		throw new StartupException("Login MEGA fallito. Controlla credenziali.", AppStatus.MEGA_ERROR);
            }
        }
        
        // 3. Scaricamento Configurazione Cloud
        checkCloudStatus(); // Questo metodo aggiornerà la GUI se tutto va bene
        
        // 4. Controlla se la funzione di Stop funzionera' davvero
        mcService.setOnServerStopCallback(() -> { /// -------------------------------------<Triggered>-<on>-<Stop>-<Server>-----------
            // Questo codice verrà eseguito QUANDO il server muore davvero (dopo 5s, 30s, etc)
            System.out.println("Callback di stop ricevuto.");
            
            // Siccome siamo in un thread background, usiamo invokeLater se tocchiamo la GUI
            // (o se updateButtonStates lo fa già internamente va bene così)
            updateServerStatus(ServerStatus.OFF);
            
            // RIABILITIAMO LO START!
            if (mainWindow != null) {
                mainWindow.updateButtonStates(true, false); // Start=TRUE, Stop=FALSE
                mainWindow.updateIpLabel(null);
                
                // Qui scatta l'upload del mondo
                /// --------------------------------------------------------------<DEBUG>---------------------------------------------
                logApp("[DEBUG] Server Upload currently disabled");
//                if( !uploadWorldRoutine() ) logServer("[ERROR] > world upload failed");
                // E poi lo sblocco del cloud
                updateCloudStatusAsFree();
            }
        });
        
        // 5. Tutto OK
        logApp("Inizializzazione completata con successo.");
        
        // 6. Controlla se c'è il JAR nella sua cartella
        if(!MinecraftService.isJarPresent()) logServer("\"server.jar\" not found in expected folder at startup. Beware");
        else isJarAvailable = true;
    }

    // --- GESTIONE ERRORI ---
    /// <Gestito> <dal> <main>
    
    // --- GESTIONE CONFIG CLOUD ---
    
    private void checkCloudStatus() {
		// 1. Get Temp_folder location from AppConfig
        String tempPath = appConfig.getTempFolder();
        File statusFile = new File( FileUtils.correctSlashes(tempPath + File.separator + "ServerStatus.txt") );
        
        // Pulisci cartella temp (tramite FileUtils) / alternativa: statusFile.delete();
//        FileUtils.deleteFolderContents(tempPath);
        
        // 2. Download with MegaService
        logApp("Download cloud configuration...");
        boolean downloaded = megaService.moveFile("Download", CloudConfig.FILE_NAME);
        
        if (downloaded) {
        // 3. CREATE INSTANCE (Parsing made by CloudConfig)
            currentCloudConfig = CloudConfig.fromFile(statusFile);
            
            // Delete file
            FileUtils.deleteFolderContents(AppConfig.LocalTemporaryFolder);
            
            if (mainWindow != null) {
                mainWindow.setSystemReady(true);
            }
            
            // 4. Logica decisionale
            if (currentCloudConfig.isServerFree()) {
                logApp("Il server è LIBERO.");
                
                if (mainWindow != null) {
                    mainWindow.updateStatusLabel("READY", "green"); // <--- Aggiorna la scritta in alto
                    mainWindow.updateButtonStates(true, false);      // <--- Abilita START
                    mainWindow.updateIpLabel(null);                  // <--- Nasconde IP
                }
            } else if (mcService.isRunning() ) {
            	logApp("Il server è OCCUPATO da me (" + currentCloudConfig.getUser() + ")");
            	logApp("IP Attivo: " + currentCloudConfig.getIp());
            	
            	if(mainWindow != null) {
            		mainWindow.updateStatusLabel("ON", "green");
            		mainWindow.updateButtonStates(false, true);
            		mainWindow.updateIpLabel(NetworkService.getPublicIP()); // passing a fresh IP, if previous was not working
            	}
            	// if also the ip is same and status is same -> don't upload
        		if(!( 								/// <ReadFromFile> <-VS-> <AvailableLocally>
        				currentCloudConfig.getIp().equals(NetworkService.getPublicIP()) &&
        				currentCloudConfig.getUser().equals(System.getProperty("user.name"))
        			)) {
        			if(!updateCloudStatusAsBusy()) {
                    	logServer("[ERRORE] Non possibile update al cloud - stato server -> spegnimento");
                    	updateServerStatus(ServerStatus.SHUTTING_DOWN); // Label Arancione
                    	mcService.stopServer();
                    	updateServerStatus(ServerStatus.OFF); // Label Rossa
                    }
        		}
            } else {
                logApp("Il server è OCCUPATO da: " + currentCloudConfig.getUser());
                logApp("IP Attivo: " + currentCloudConfig.getIp());
                
                if (mainWindow != null) {
                    mainWindow.updateStatusLabel("BUSY (" + currentCloudConfig.getUser() + ")", "red");
                    mainWindow.updateButtonStates(false, false);
                    mainWindow.updateIpLabel(currentCloudConfig.getCompleteIp());
                }
            }
        } else {
            logApp("[ERRORE] Impossibile scaricare la configurazione cloud.");
        }
    }

    // --- AVVIO SERVER MINECRAFT ---

    private void startServerRoutine() {
        logApp("Richiesto avvio server...");
        
        // Controllo prima-di-tutto se il server.jar è disponibile
        if(!isJarAvailable) {
        	WarningPopup.showWarningPopup("No '.jar' found at default location...\nInitializing fetch procedure...", "Error JAR", 4);
        	if(!SetupService.runJarCheck()) {
            	String output = "\"server.jar\"" + " is not available. app will abort the start sequence".toUpperCase();
            	logServer(output);
            	logApp(output);
            	return; 
            }
        }
        

        // Controllo pre-volo (anche se siamo Ready, ricontrolliamo la rete)
        if (!netService.isInternetAvailable()) {
            logServer("[ERRORE] Connessione persa. Impossibile avviare.");
            updateServerStatus(ServerStatus.OFF); // Rimane rosso
            return;
        }
        
        updateServerStatus(ServerStatus.STARTING_UP); // Label Arancione
//        logApp("[DEBUG] ( line 196 orch.java ) REMOVED DOWNLOAD ZIP FOR TESTING PURPOSES\t----------------------------");
        // --- FASE 1: DOWNLOAD & UNZIP ---
        logApp("Download and unzip of \"world.zip\" is in progress...");
        boolean worldOk = downloadAndUnzipWorld();
        if( !worldOk ) {
        	logServer("[Error] Error in downloading the zip file... aborting");
        	try { Thread.sleep(750); }catch(InterruptedException e) { e.printStackTrace(); }
        	abortServer("start");
        	return;
        }
        
        // --- FASE 2: AVVIO PROCESSO ---
        
        // NUOVO: Puliamo il log del server PRIMA che inizi a parlare
        if (mainWindow != null) {
            mainWindow.clearServerLog();
        }

        // Avvio in un thread separato per non bloccare (gestito dentro mcService solitamente, 
        // ma qui coordiniamo l'aggiornamento UI)
        boolean started = mcService.startServer(msg -> logServer(msg));
        
        if (started) {
            
            if(!updateCloudStatusAsBusy()) {
            	logServer("[ERRORE] Non possibile update al cloud - stato server -> spegnimento");
            	updateServerStatus(ServerStatus.SHUTTING_DOWN); // Label Arancione
            	mcService.stopServer();
            	updateServerStatus(ServerStatus.OFF); // Label Rossa
            } else logApp("Lock acquisito correttamente. Server protetto.");
            
            if (mainWindow != null) {
                mainWindow.updateButtonStates(false, true); // Disabilita Start, Abilita Stop
                mainWindow.updateIpLabel(NetworkService.getPublicIP());
            }
        } else {
            logServer("[ERRORE] Il server non si è avviato (controlla log o RAM).");
            abortServer("start");
        }
    }
    /**
     * Tries to reset the app. If it fails to do so, it calls "shutdownApp()". 
     * Though this app cannot force stop the app, it will do almost the same as shutdownApp if called
     * @param moment a string representing the flow app was in: START / STOP (case insensitive)
     */
    private void abortServer(String moment) {
    	if("start".equalsIgnoreCase(moment)) {
    		//
    		updateServerStatus(ServerStatus.OFF); // Torna Rosso
    		if(! updateCloudStatusAsFree()) shutdownApplication(true);
    	}
    	if ("stop".equalsIgnoreCase(moment)) {
    		//
    		/// _> if it happened during stop, error is critical. Don't even bother setting serverStatus.
    		WarningPopup.showWarningPopup("App has encountered a critical failure during server stop.\n"
    				+ "Nothing will be saved cloud nor locally. Beware of possible consequences", "CRITICAL FAILURE", 5);
    		WarningPopup.showWarningPopup("App will close now", "Warning"); // 2s
    		shutdownApplication(false); // for now it will be brutal close
    	}
    }
    
    // --- STOP SERVER ---
    
    private void stopServerRoutine() {
    	// 1. Cambia stato visivo in "Sto chiudendo..."
        updateServerStatus(ServerStatus.SHUTTING_DOWN); 
        
        // 2. Disabilita tutto per evitare doppi click
        if (mainWindow != null) {
            mainWindow.updateButtonStates(false, false); // sarà compito del Thread in MinecraftService a riabilitare START
            mainWindow.updateIpLabel(null); // Nascondi IP
        }

        // 3. Invia il comando. 
        // NON fare nulla dopo. Aspetta che scatti il callback definito sopra.
        mcService.stopServer();
        
        // now it just needs to upload zip (resto is
        // done above with mcServer.setOnServerStopCallback(); )
    }
    
    // --- HELPER METODI ---
    
    private boolean downloadAndUnzipWorld() {
    	// 1. Check if folder is Empty
    	if(! FileUtils.isFolderEmpty(AppConfig.LocalTemporaryFolder))
    		FileUtils.deleteFolderContents(AppConfig.LocalTemporaryFolder);
    	
    	// 2. Download "world.zip" from MEGA
    	if(! this.megaService.moveFile("Download", AppConfig.MCworldFileName) ) return false; // mega moveFile has failed
    	
    	// 3. Unzip "world.zip" folder directly to the Server Jar Folder
    	String pathToLocalZip = new File(AppConfig.LocalTemporaryFolder, AppConfig.MCworldFileName).getAbsolutePath();
    	try {
    		FileUtils.unzip(
    				pathToLocalZip ,					// 1st file ,
    				AppConfig.LocalServerJarFolder); 	// 2nd parent
    	}catch (Exception _) { System.err.println("[ERROR] Unzipping gone wrong"); return false; }
    	
    	// 4. Clear contents of Temp folder
    	FileUtils.deleteFolderContents(AppConfig.LocalTemporaryFolder);
    	
    	return true;
    }
    
    private boolean uploadWorldRoutine() { ////////<UNFINISHED>
    	// 1. Check if folder is Empty
    	if(! FileUtils.isFolderEmpty(AppConfig.LocalTemporaryFolder))
    		FileUtils.deleteFolderContents(AppConfig.LocalTemporaryFolder);
    	
    	// 2. Move to Temp_folder, and zip "world" folder to "world.zip"
    	String pathToLocalWorld = Path.of(AppConfig.LocalServerJarFolder, AppConfig.MCworldFileName.substring(0, 5)).toString();
    	String pathToLocalZip = Path.of(AppConfig.LocalTemporaryFolder, AppConfig.MCworldFileName).toString();
    	
    	try {
    		FileUtils.zipFolder(
    				pathToLocalWorld, 
    				pathToLocalZip);
    	}catch (IOException _) { System.err.println("[Error] Issue in zipping folder"); return false; }
    	
    	// 3. Upload newly zipped file to MEGA
    	if(! this.megaService.moveFile("upload", AppConfig.MCworldFileName)) { // if upload failed
    		System.err.println("[Error] Impossible to upload file. World can't be saved on cloud.");
    		return false;
    	}
    	
    	// 4. Clear contents of the Tmep_folder
    	FileUtils.deleteFolderContents(AppConfig.LocalTemporaryFolder);
    	
    	return true;
    }
    
    private boolean updateCloudStatusAsBusy() { // 
    	// --- PHASE 1: Create ServerStatus.txt ---
    	CloudConfig cc = new CloudConfig(NetworkService.getPublicIP(), "default", AppConfig.thisUser, System.currentTimeMillis());
    	this.currentCloudConfig = cc;
    	
    	// --- PHASE 2: Filling in the ServerStatus.txt ---
//    	FileUtils.deleteFolderContents(AppConfig.LocalTemporaryFolder);
    	File statusFile = new File(AppConfig.LocalTemporaryFolder, CloudConfig.FILE_NAME);
    	try (java.io.PrintWriter writer = new java.io.PrintWriter(statusFile)){
    		
    		writer.println(
    						"ip=" + cc.getIp() + "\n" + 
    						"port=" + cc.getPort() + "\n" +
    						"user=" + cc.getUser() + "\n" +
    						"timestamp=" + System.currentTimeMillis()
    				);
    		
    	}catch(IOException e) { 
    		logApp("[ERRORE] Impossibile creare il file di lock locale: " + e.getMessage());
    		return false;
    	}
    	
    	// --- PHASE 3: Upload to MEGA ---
    	boolean uploadSuccess = this.megaService.moveFile("Upload", CloudConfig.FILE_NAME);
    	
    	// --- FINAL PHASE ---
    	FileUtils.deleteFile(statusFile.getAbsolutePath());
    	if (uploadSuccess) {
            return true;
        } else {
            logServer("[CRITICO] Upload del lock file fallito! Il server non è sicuro.");
            return false;
        }
    }
    
    private boolean updateCloudStatusAsFree() {
    	logApp("Rilascio lock cloud (Liberazione server)...");

        File statusFile = new File(appConfig.getTempFolder(), CloudConfig.FILE_NAME);

        try (java.io.PrintWriter writer = new java.io.PrintWriter(statusFile)) {
            writer.println("ip=0.0.0.0"); // "Server is free" signal
            writer.println("port=");
            writer.println("user=");
            writer.println("timestamp=" + System.currentTimeMillis()); // Update timestamp
        } catch (IOException e) {
            logServer("[ERRORE] Impossibile creare file di sblocco locale.");
            return false;
        }

        // Upload to MEGA
        boolean uploadSuccess = megaService.moveFile("Upload", CloudConfig.FILE_NAME);
        
        FileUtils.deleteFile(statusFile.getAbsolutePath());

        if (uploadSuccess) {
            logApp("Server sbloccato correttamente sul cloud.");
            return true;
        } else {
            logServer("[ERRORE] Fallito upload dello sblocco! Il server potrebbe sembrare ancora occupato.");
            return false;
        }
    }
    
    //

    public void executeCommand(String command) {
    	
    	new Thread(() -> { // Creiamo un thread "usa e getta" per ogni comando pesante
    		
    		try { Thread.sleep(500); }catch(Exception e) { e.printStackTrace(); } // waitTime after inputting every command
    		
	        String cmd = command.trim();
	        if (cmd.startsWith("cmd ")) {
	            String action = cmd.substring(4);
	            switch (action.toLowerCase()) {
	                case "start" -> startServerRoutine();
	                case "stop" -> stopServerRoutine();
	                case "info" -> { logApp("\n"); System.out.println(this.currentCloudConfig.toString()); } /// -> here was changed
	                case "status" -> { logApp("\n"); this.checkCloudStatus(); }
	                case "exit" -> this.requestExit();
	                case "logout" -> megaService.logout();
	                case "login" -> {if(!megaService.isLoggedIn()) megaService.login(); else System.out.println("[CMD] already logged in");}
	                // ... altri comandi ...
	                case "setoff" -> updateCloudStatusAsFree();
	                case "seton" -> updateCloudStatusAsBusy();
	                case "cstart" -> System.out.println("not yet coded");
	                case "cstop" -> System.out.println("not yet coded");
	                default -> System.out.println("Command not recognized. See below list for commands...\n" 
	                				+ "\"cmd info\" -> prints currently stored info" + "\n"
	                                + "\"cmd status\" -> re-downloads cloud info and prints it" + "\n"
	                                + "\"cmd start\" -> tries to start Server locally, if possible" + "\n"
	                                + "\"cmd stop\" -> tries to stop Server locally, if possible" + "\n"
	                                + "\"cmd cstart\" or \"cmd cstop\" -> see if start or stop are available" + "\n"
	                                + "\"cmd exit\" -> exit app safely and avoid corruption to MC save file" + "\n"
	                                + "\"cmd logout\" -> logs out of Mega, if already logged in" + "\n"
	                                + "\"cmd login\" -> attempts to login, if not already" + "\n"
	                                + "\"cmd seton\" -> [DEBUG] uploads an empty ServerStatus.txt - USE THIS WITH CAUTION---" + "\n"
	                                + "\"cmd setoff\" -> [DEBUG] uploads an empty ServerStatus.txt - USE THIS WITH CAUTION---"
	                );
	            }
	        } else {
	            // Pass-through a Minecraft
	            if (mcService.isRunning()) {
	                mcService.sendCommand(cmd);
	            } else {
	                logServer("[WARN] Server spento. Comando ignorato: " + cmd);
	            }
	        }
	        
    	}).start();// <--- Fa partire il thread parallelo
        
    }
    
	// Variabile di stato
	private boolean showingLocalIp = false;
	
	// Metodo chiamato dal click sull'etichetta
	public void toggleIpDisplay() {
	    // Ha senso solo se il server è acceso
	    if (!mcService.isRunning()) return;
	
	    showingLocalIp = !showingLocalIp; // Inverte lo stato
	
	    if (showingLocalIp) {
	        String local = NetworkService.getLocalIP();
	        if (mainWindow != null) mainWindow.updateIpLabel(local + " (LAN)");
	    } else {
	        String wan = NetworkService.getPublicIP(); // O usa una variabile cache se preferisci
	        if (mainWindow != null) mainWindow.updateIpLabel(wan + " (WAN)");
	    }
	}
	
    private void updateServerStatus(ServerStatus status) {
        if (mainWindow != null) {
            // Nota: uso status.getColor(status) come definito nel tuo enum
            mainWindow.updateStatusLabel(status.name(), status.getColor(status));
        }
        if (status == ServerStatus.ON) {
	        showingLocalIp = false; // Partiamo sempre con l'IP Pubblico
	    }
    }
    
    //

    private void logApp(String msg) {
        if (mainWindow != null) mainWindow.appendAppLog(msg);
        else System.out.println("[APP] " + msg);
    }

    private void logServer(String msg) {
        if (mainWindow != null) mainWindow.appendServerLog(msg);
        else System.out.println("[SERVER] " + msg);
    }

    // IL GIUDICE
	public void requestExit() {
		// Caso 1: Il server Minecraft è attivo?
	    if (mcService.isRunning()) {
	        
	        // Mostriamo un Popup di conferma (Bloccante)
	        int choice = javax.swing.JOptionPane.showConfirmDialog(
	            mainWindow, 
	            "Il server Minecraft è ancora in esecuzione!\n" +
	            "Se esci ora, il server verrà arrestato forzatamente e i progressi NON verranno salvati.\n\n" +
	            "Sei sicuro di voler uscire perdendo i dati?",
	            "Attenzione: Server in esecuzione",
	            javax.swing.JOptionPane.YES_NO_OPTION,
	            javax.swing.JOptionPane.WARNING_MESSAGE
	        );

	        if (choice == javax.swing.JOptionPane.YES_OPTION) {
	            // L'utente se ne frega e vuole uscire
	            logApp("[SHUTDOWN] Chiusura forzata richiesta dall'utente.");
	            
	            shutdownApplication(true);
	        } else {
	            // L'utente ci ha ripensato
	            logApp("[INFO] Chiusura annullata.");
	        }

	    } else {
	        // Caso 2: Server spento. Possiamo uscire tranquilli.
	        shutdownApplication(false);
	    }
		//
	}
	
	// L'ESECUTORE
    private void shutdownApplication(boolean waitForMC) {
        logApp("[SHUTDOWN] Avvio procedura di chiusura... (t > 1,5s)");
        logServer("[DEBUG] disabled logout on exit (end of orch.java)");
        mainWindow.setControlsDisabled();
        
        if (waitForMC) {
            // 1. Spegni Server
            mcService.stopServer();
            
            // 2. Upload Mondo (Futuro)
            uploadWorldRoutine();

            // 3. SBLOCCO CLOUD (Active Unlock)
            // Qui usiamo il metodo che abbiamo creato prima
            updateCloudStatusAsFree(); 
        }

        // 4. Logout e Uscita
        //if (megaService != null) megaService.logout();
        
        // Lancio in un Thread parallelo per non bloccare la UI
        new Thread( () -> {
        	
        	try{ Thread.sleep( waitForMC ? 5000 : 1500 ); }catch (Exception _) {}
        	System.exit(0); // Still closes the app, even if it is executed in a parallel Thread
        }).start();
    }
}