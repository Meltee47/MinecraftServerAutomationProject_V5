package service;

import javax.swing.BoxLayout;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;

import model.AppConfig;
import model.AppStatus;
import model.StartupException;
import util.FileUtils;
import util.ResourceHandler;
import util.WarningPopup;

public class SetupService {

//    private AppConfig appConfig;
//    private MegaService megaService;
//
//    public SetupService(AppConfig config, MegaService megaService) {
//        this.appConfig = config;
//        this.megaService = megaService;
//    }

    /**
     * does all checks pre-start (check for java is static, so no custom AppConfig can be used)
     * @return true if all is ready, false otherwise
     * @throws StartupException if error or user aborted setup of certain needed components
     */
    public static boolean runSystemChecks() throws StartupException {
        
        // 1. CHECK MEGA
        if (!checkAndInstallMega()) {
            return false;
        }

        // 2. CHECK SERVER JAR
        if (!ensureServerJarExists()) {
            return false;
        }

        return true;
    }
    
    /**Checks for issues regarding installation of MEGAcmd. If not present tries to install it from resources or user-inputted path
     * @return true if either MEGA was already installed or is just now installed successfully. False otherwise
     * @throws StartupException if MEGA install was aborted. (App cannot work without MEGA)
    */
    public static boolean runMegaCheck() throws StartupException { // called inside MegaService.init()
    	return checkAndInstallMega();
    }
    
    /**Checks for issues with the location of server.jar. If Jar was not present, then tries to locate it and move it to its default location
     * @return true if all is fine or jarFile has been found and moved. False if user cancelled or there was error
    */
    public static boolean runJarCheck() {
    	return ensureServerJarExists();
    }
    
    
    // --- MEGA LOGIC ---
    private static boolean checkAndInstallMega() throws StartupException {
    	
//        if (megaService.isInstalled()) return true;
        
        // Check internal Resources for file
        String pathToMegaSetup = Paths.get(AppConfig.LocalTemporaryFolder, "MEGAcmdSetup.exe").normalize().toAbsolutePath().toString();
        if(! ResourceHandler.extractResource("/MEGAcmdSetup.exe", AppConfig.LocalTemporaryFolder + "/MEGAcmdSetup.exe") ) {
        	// FAILED
        	
        	// now retry with prompt to user to enter the folder of MEGAcmdSetup.exe
        	pathToMegaSetup = userFoundFile("MEGAcmdSetup.exe");
        	if( "NOP".equals( pathToMegaSetup ))   
        		throw new StartupException("[CRITICAL] Error in finding MEGAcmd installer", AppStatus.MEGA_INSTALL_ERROR);
        }
        /// --- <INSTALL> ---
        int choice = JOptionPane.showConfirmDialog(null, 
            "MEGAcmd is not installed. Do you want to install it now", 
            "Setup Required", JOptionPane.YES_NO_OPTION);
        
        if (choice == JOptionPane.YES_OPTION) {
            return executeMegaInstall(pathToMegaSetup);
        }else {
        	WarningPopup.showWarningPopup("Mega installation aborted.\nApp will exit...", "Warning");
        	
        	throw new StartupException("[CRITICAL] Error in installing MEGAcmd - aborted by user", AppStatus.MEGA_INSTALL_ERROR);
        }
    }
    
    /**Asks user for location and executes the installer once found
     * @param path a path representation of the MEGAcmdSetup.exe file
     * @return true if setup was executed, false otherwise
     * */
    private static boolean executeMegaInstall(String path) {
    	
    	Process pr = null;
    	try {
    		pr = new ProcessBuilder(path).start();
    	}catch (Exception e) { System.err.println(e.getMessage()); pr = null; }
    	
    	// check if installer is launched. If not -> error
    	if(pr.isAlive()) {
    		WarningPopup.showWarningPopup("MegaInstaller is started. App will close.\nAfter finishing install, please re-open this app", "Warning", 5);
    		System.exit(0);
    	}
    	return false;
    }

	// --- JAR LOGIC ---
    /**
     * puts the server.jar where in AppConfig.LocalServerJarFolder if not found there
     * @return true if after this method the .jar is in its place. False otherwise, or if error
     */
    private static boolean ensureServerJarExists() {
    	
        // 1. Check defaults (static from AppConfig)
        Path currentPath = Paths.get(AppConfig.LocalServerJarFolder, MegaService.JAR).toAbsolutePath().normalize();
        if (currentPath != null && !currentPath.toString().isEmpty()) {
            File f = currentPath.getFileName().toString().contains("server") 
            		? currentPath.toFile()
            		: currentPath.resolve(MegaService.JAR).toFile()
            		;
            if (f.exists() && f.isFile()) return true; // "server.jar" is where it has to be already
        }
        File file = Paths.get(AppConfig.LocalTemporaryFolder, MegaService.JAR).toAbsolutePath().toFile();
        if(file.isFile() && file.exists()) 
        	return FileUtils.moveFile(
        			AppConfig.LocalTemporaryFolder + MegaService.JAR,
        			AppConfig.LocalServerJarFolder
        		); // "server.jar" is in tempFolder. Need just to move it

        // 2. Check internal Resources (Auto-Extract)
        if( ResourceHandler.extractResource("/" + MegaService.JAR, AppConfig.LocalServerJarFolder + "/" + MegaService.JAR) ) 
        	return true; // File Extracted successfully (or file has been already present)
        
        // 3. Check probable folders (e.g.: "Download")
        // Yet to implement
        
        // 4. Last straw: ask user for location
        return promptUserForJar(AppConfig.LocalServerJarFolder);
    }

    /**
     * Prompts user for the location of the JAR file
     * @param destFolder the folder where the found jar should be moved to (exclusive)
     * @return true if file has been found, and is moved. false otherwise, or if error
     */
    private static boolean promptUserForJar(String destFolder) {
        JOptionPane.showMessageDialog(null, "Per favore, seleziona il file " + MegaService.JAR + " di Minecraft.");
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Seleziona " + MegaService.JAR);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JAR Files", "jar"));
        
        int result = chooser.showOpenDialog(null);
        if (result == JFileChooser.APPROVE_OPTION) {
            File selectedFile = chooser.getSelectedFile();
            if (selectedFile.getName().equals(MegaService.JAR)) {
            	return FileUtils.moveFile(selectedFile.getAbsolutePath().toString(), destFolder);
            } else {
            	WarningPopup.showWarningPopup("You have to select a file named exactly \"" + MegaService.JAR + "\".", "Warning"); // blocking
                return promptUserForJar(destFolder); // Ricorsione (o ciclo)
            }
        }
        return false; // User pressed Cancel -> App will close / fail
    }
    
    // - HELPER METHODS -
    
    /**
     * Asks user for path of a file until user gives up or delivers a correct path
     * @param fileName the name of file to be found (by user via input)
     * @return a string representing the path to file, if found. Else will return "NOP" (in caps)
     */
    private static String userFoundFile(String fileName) {
    	String pathAsked;
    	do {
    		pathAsked = userAskFilePath(fileName);
    		Path p = Paths.get(pathAsked).normalize();
    		if( 
    				Files.exists(p) && 
    				p.toFile().isFile() && 
    				p.getFileName().toString().equals(fileName)
    			) return p.toAbsolutePath().toString();
    			//
    		else WarningPopup.showWarningPopup("Error in finding file. Please retry...", "No file found"); // blocking
    		//
    	}while(! pathAsked.equals("exit") );
    	return "NOP";
    }
    
    /**Prompts user for location of fileName and returns its path as a string
     * @param fileName String representing the path of file, inclusive of its name
     * @return returns a String representing the path, if found. Else will return an empty String
     */
    private static String userAskFilePath(String fileName) {
    	
    	// Creiamo un pannello custom
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        
        JTextField jarField = new JTextField(20);
    	
        panel.add(new JLabel("Location of " + fileName + ":"));
        panel.add(jarField);
        
        // Mostra il Popup (Bloccante)
        int result = JOptionPane.showConfirmDialog(null, panel, 
                "Requested location of " + fileName,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION) {
        	// Controllo base anti-vuoto
        	if (jarField.getText().trim().isEmpty()) return "";
        	
        	
        	try {
        	    // === CASE 1: user entered a folder path
        		// -> convert user input to path, then iterate folder
        	    // .normalize() automatically converts \ to / and makes it work on both Windows and Linux
        	    Path path = Paths.get(jarField.getText().trim()).toAbsolutePath().normalize();

        	    if (Files.isDirectory(path)) {
        	    	
        	    	try{
        	    		// expectedSource is the path from user backed by the fileName
        	    		Path expectedSource =  path.resolve(fileName);
        	    		if(! Files.exists(expectedSource) || !Files.isRegularFile(expectedSource) ) return "";
        	    		return expectedSource.toString();
        	    	} catch (InvalidPathException _) { return ""; } // Cannot find the jar path. Aborting
        	    } 
        	    // === CASE 2: User entered file path (e.g. C:\Minecraft\server.jar)
        	    else if (Files.exists(path) && Files.isRegularFile(path)) {
        	        
        	        // Last check if name of file user-inputted is really "server.jar"
        	        String realName = path.getFileName().toString();
        	        
        	        if (realName.equals(fileName)) {
        	            
        	            // FOUND!
        	        	// Attention: here .toAbsolutePath() is necessary, because user may have inputted a non-absolute path
        	        	return path.toAbsolutePath().toString();
        	        }
        	    }

        	} catch (InvalidPathException | SecurityException e) {
        	    // User inputted illegal Chars (e.g. ? < > *)
        	    return "";
        	}
        } // end of JOptionPane.OK_OPTION
        
        // in case user clicked on the X of window, or pressed cancel
        return "exit";
    }
}