package model;

import java.io.PrintWriter;
import java.nio.file.*;

import util.FileUtils;

public class AppConfig {
	
	public static final String thisUser = System.getProperty("user.name");

    // Percorsi di default (Puoi modificarli o caricarli da file in futuro)
	// Default per possibili le cartelle di installazione MEGA
	public static final String[] MEGACMD_DEFAULT_PATHS = {
			"C:/Users/" + System.getProperty("user.name") + "/AppData/Local/MEGAcmd/",
			"C:/Program Files/MEGAcmd/"
	};
    private String megaCmdPath = MEGACMD_DEFAULT_PATHS + "mega-client.exe";
    private String serverJarFolder = ""; // Nella stessa cartella dell'app
    private String tempDownloadFolder = "";
    
    private String minRam = "1024M";
    private String maxRam = "2048M";
    
    public static final String LocalTemporaryFolder = "C:/Minecraft_Management_Server_App_Development/TempFolder";
	public static final String LocalServerJarFolder = "C:/Minecraft_Management_Server_App_Development/ServerJARLocation";
	public static final String LocalConfigFile = "C:/Minecraft_Management_Server_App_Development/config.txt";
	
	public static final String MCworldFileName = "world.zip";

    public AppConfig() {
    }
    
    public void init() throws StartupException {
    	FileUtils.ruleOutErrors(); // -> checks if all default folders and files exists, and if not creates them
    	//
        readLocalConfig(); // -> reads local.config file and stores eventual custom paths
    }
    
    //
    
    private void readLocalConfig() throws StartupException {
    	
    	// Check for parent directories and file to exist e be populated with default (if was empty or just created)
    	FileUtils.ensureConfigFileExists();
    	
    	// Local config.file is for custom installations of  MEGA and custom folder to put / find server.jar + this APP
		java.util.Properties props = FileUtils.readFile(LocalConfigFile);
    	// - if any value is "default" -> set it to my default = ""
		props.replaceAll((_, v) -> v.equals("default") ? "" : v);
		// - reading the values . . .
		tempDownloadFolder = props.getProperty("LocalTemporaryFolder", LocalTemporaryFolder);
		serverJarFolder = props.getProperty("LocalServerJarFolder", LocalServerJarFolder);
		megaCmdPath = props.getProperty("LocalMegaDirectory", MEGACMD_DEFAULT_PATHS[0]);
		//
    }
    
    //
    
    // --- Getters ---

    public String getMegaCmdPath() { // exclusive of the .exe / .bat
        return megaCmdPath;
    }

    public String getServerJarFolder() { // exclusive of the .jar
        return serverJarFolder;
    }
    
    public String getTempFolder() { // exclusive of any files. Just the folder
        return tempDownloadFolder;
    }
    
    public String getMinRam() { return minRam; }
    public String getMaxRam() { return maxRam; }
    
    public void setRamLimits() { this.setRamLimits("1024M", "2048M"); }
    public void setRamLimits(String... args) {
		this.minRam = args[0];
		this.maxRam = args[1];
    }
    
    /**
     * @return the inside of the config file with default values
     */
    public static String toStrings() {
    	return 
    			"LocalTemporaryFolder   =   " + LocalTemporaryFolder + "\n" +
    			"LocalServerJarFolder   =   " + LocalServerJarFolder + "\n" +
    			"LocalConfigFile   =   " + LocalConfigFile
    		;
	}
}