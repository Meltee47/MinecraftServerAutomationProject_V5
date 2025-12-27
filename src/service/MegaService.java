package service;

import model.AppConfig;
import model.AppStatus;
import model.CloudConfig;
import model.StartupException;
import util.FileUtils;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MegaService {
	
	// Costante per la cartella base su MEGA
    private static final String REMOTE_ROOT = "/MinecraftServerAutomationProject";
    private static final String LOCAL_ROOT = AppConfig.LocalTemporaryFolder;
    public static final String JAR = "server.jar";
    
    private String megaBaseDir; // La cartella dove stanno i comandi (mega-login.bat, ecc.)
    private AppConfig config;

	private String email;
	private String passwd;

    public MegaService(AppConfig config) {
    	this.config = config;
    	//
    }

    /**
     * Metodo principale di inizializzazione chiamato dal Main -> Orchestrator
     */
    public void init() throws StartupException {
        System.out.println("Inizializzazione Servizi MEGA...");
        
        // Calcoliamo la cartella base partendo dall'eseguibile configurato
        // Es: C:/Users/.../AppData/Local/MEGAcmd/mega-client.exe -> C:/Users/.../AppData/Local/MEGAcmd/
//        if(config.getMegaCmdPath().substring(config.getMegaCmdPath().lastIndexOf('/')).contains(".")) {
        if(config.getMegaCmdPath().endsWith(".exe") || config.getMegaCmdPath().endsWith(".bat")) {
    		this.megaBaseDir = new File(config.getMegaCmdPath()).getParent();
    	}else {
    		if(config.getMegaCmdPath().isEmpty()) this.megaBaseDir = AppConfig.MEGACMD_DEFAULT_PATHS[0];
    		else this.megaBaseDir = config.getMegaCmdPath();
    	}

        // 1. Check Installazione
        if (!isInstalled()) {
        	if( SetupService.runMegaCheck() ) ; // runMegaCheck() may throw a StartupException()
        	else throw new StartupException("MEGAcmd non trovato in: " + megaBaseDir, AppStatus.MEGA_INSTALL_ERROR);
        }

        // 2. Check Processo Server (e avvio non bloccante)
        try {
            ensureServerRunning();
        } catch (IOException | InterruptedException e) {
            throw new StartupException("Impossibile avviare MEGAcmdServer: " + e.getMessage(), AppStatus.MEGA_INSTALL_ERROR);
        }

        // 3. Check Login
        if (!isLoggedIn()) { /// ---> can't login here, because credentials are loaded in later on by the Orchestrator's constructor
            System.out.println("Nessuna sessione attiva.");
        }
        
        System.out.println("MEGA Service pronto e connesso.");
    }
    
    // ==========================================
    // LOGICA GESTIONE PROCESSO (Il Fix del Blocco)
    // ==========================================

    protected boolean isInstalled() {
        return new File(megaBaseDir).exists();
    }

    private void ensureServerRunning() throws IOException, InterruptedException {
        if (isProcessRunning("MEGAcmdServer.exe")) {
            System.out.println("MEGAcmdServer è già in esecuzione.");
            return;
        }

        System.out.println("Server non attivo. Avvio in corso (Finestra Visibile)...");

        // IL FIX: Usiamo 'cmd /c start' per aprire una nuova finestra e NON aspettare (detach)
        // Cerchiamo MEGAcmdShell.exe o MEGAcmdServer.exe nella stessa cartella
        String serverExe = megaBaseDir + File.separator + "MEGAcmdServer.exe";
        
        // Comando: cmd /c start "Titolo" "C:\Path\To\Server.exe"
        ProcessBuilder pb = new ProcessBuilder("cmd", "/c", "start", "\"MEGA Server\"", serverExe);
        pb.start();

        // Aspettiamo un attimo che parta davvero
        Thread.sleep(3000);

        if (!isProcessRunning("MEGAcmdServer.exe")) {
            throw new IOException("Il server non si è avviato nei tempi previsti.");
        }
    }

    @SuppressWarnings("deprecation")
	private boolean isProcessRunning(String processName) {
        try {
            Process p = Runtime.getRuntime().exec("tasklist");
            BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.toLowerCase().contains(processName.toLowerCase())) {
                    return true;
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return false;
    }

    // ==========================================
    // LOGICA COMANDI (Login, Logout, Upload)
    // ==========================================

    public boolean isLoggedIn() {
        // Esegue "mega-whoami" e vede se ritorna un'email o errore
        try {
            int exitCode = runMegaCommand("mega-whoami"); 
            return exitCode == 0; // 0 = Loggato, altro = Non loggato
        } catch (Exception e) {
            return false;
        }
    }

    public boolean login() {
//    	if(!this.email.equals("balls")) throw new StartupException("\n<-- Trying to log in with this password: " + this.passwd + " -->\n", AppStatus.ERROR);
        try {
            int code = runMegaCommand("mega-login", this.email, this.passwd);
            return code == 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }
    
    public void logout() {
    	try {
    		System.out.println("[MEGA] Esecuzione logout...");
    		runMegaCommand("mega-logout");
    		// Non ci interessa molto il risultato, proviamo a uscire e basta
    	} catch (Exception e) {
    		System.err.println("Errore durante il logout MEGA: " + e.getMessage());
    	}
    }
    
    // ==========================================
    // Download and Upload logic and code
    // ==========================================
    /**
     * invokes the correct method(s) for downloading or uploading a certain file, building all necessary paths
     * @param opType only "Download" or "Upload" will be considered (regardless of case)
     * @param fileType the file type should be "CloudConfig.FILE_NAME" or "AppConfig.MCworldFileName"
     * @return true if file has been moved, false if not or if error
     */
    public boolean moveFile(String opType, String fileType) {
        // 1. Determina il nome del file in base al tipo richiesto
        String fileName;
        if (fileType.equalsIgnoreCase(CloudConfig.FILE_NAME)) {
            fileName = CloudConfig.FILE_NAME;
        } else {
            fileName = AppConfig.MCworldFileName;
        }

        // 2. Costruisci i percorsi (PATH CALCULATION)
        
        // REMOTO: Usiamo concatenazione stringhe con "/" forzato (Sicuro per MEGA)
        // Nota: Assicurati che REMOTE_ROOT non finisca già con "/" per evitare doppi slash, 
        // oppure gestiscilo qui.
        String remotePath = REMOTE_ROOT + "/" + fileName; 
        
        // LOCALE: Usiamo java.io.File per gestire correttamente i separatori dell'OS
        // (Combina la cartella temporanea locale con il nome file)
        File localFile = new File(LOCAL_ROOT, fileName);
        String localPath = localFile.getAbsolutePath();

        // 3. Esegui l'operazione (EXECUTION)
        
        if (opType.equalsIgnoreCase("Download")) {
            return downloadFile(remotePath, localPath);
            
        } else if (opType.equalsIgnoreCase("Upload")) {
            // ATTENZIONE: Qui i parametri sono (Source, Destination). 
            // Per l'upload la source è LOCALE.
            // Riferimento al bug discusso prima: correggiamo l'ordine qui.
            return uploadFile(localPath, remotePath); 
        }

        return false; // Tipo operazione sconosciuto
    }
    
    //
    
    private boolean downloadFile(String remotePath, String localDestPath) { // the paths are inclusive of the file
    	System.out.println("[MEGA] Download: " + remotePath.substring(remotePath.lastIndexOf('/') + 1));
    	
    	try {
            // Rimuovi file locale esistente per evitare conflitti/errori di mega
    		FileUtils.deleteFolderContents(new File(localDestPath).getParent());
            
            int code = runMegaCommand("mega-get", remotePath, localDestPath);
            return code == 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }
    
    private boolean uploadFile(String remotePath, String localDestPath) {
    	System.out.println("[MEGA] Upload: " + remotePath.substring(remotePath.lastIndexOf('/') + 1));
    	
    	try {
    		int code = runMegaCommand("mega-put", remotePath, localDestPath);
    		if( code != 0 ) return false;
    		
    		// delete file after upload -> new Thread
   			FileUtils.deleteFile(localDestPath);
    		
    		return true;
    		
    	}catch (Exception e) {
    		e.printStackTrace();
    		return false;
    	}
    }
    
    // Metodo specifico per rimuovere file remoti (utile per pulizia)
    public boolean removeRemote(String remoteRelativePath) {
        String fullRemotePath = REMOTE_ROOT + "/" + remoteRelativePath; /// <MancavaIlForwardSlash>
        try {
        	int code = runMegaCommand("mega-rm", fullRemotePath);
        	return code == 0;
        	
        } catch (Exception e) {
            return false;
        }
    }
    
    // ==========================================
    // Run any MEGA command Logic and code
    // ==========================================
    
    // Metodo generico per eseguire comandi .bat o .exe di Mega
    private int runMegaCommand(String command, String... args) throws IOException, InterruptedException, StartupException { // on login throws NullPointerException
        // Costruiamo il percorso completo (es: C:/.../mega-login.bat)
        // Se su Windows, spesso sono .bat.
        String cmdPath = megaBaseDir + File.separator + command + ".bat";
        File cmdFile = new File(cmdPath);
        
        // Fallback: se non c'è il .bat, prova senza estensione (magari è nel PATH o è exe)
        if (!cmdFile.exists()) {
//            cmdPath = command;
            cmdPath = new File(megaBaseDir, command).getAbsolutePath();
        }

        List<String> fullCmd = new ArrayList<>();
        // Su windows per lanciare un .bat serve cmd /c
        fullCmd.add("cmd");
        fullCmd.add("/c");
        fullCmd.add("\"" + cmdPath + "\""); // Quote per path con spazi
        fullCmd.addAll(Arrays.asList(args));

        ProcessBuilder pb = new ProcessBuilder(fullCmd);
        pb.redirectErrorStream(true); // Unisce stdout e stderr
        
        Process p = pb.start();

        // Leggiamo l'output per debug
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // Filtriamo un po' di rumore, stampiamo solo se interessante
                if(!line.trim().isEmpty()) System.out.println("[MEGA-CLI] " + line);
            }
        }

        return p.waitFor();
    }

	public void setCredentials(String email, String password) {
		this.email = email;
		this.passwd = password;
		
	}
}