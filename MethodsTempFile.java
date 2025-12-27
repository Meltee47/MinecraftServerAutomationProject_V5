	/**Asks user for the location of fileName
     * @param fileName the name of the file, no path
     * @param destLocation the location where file will be pasted, exclusive of fileName
     * @return true if file is found, false otherwise
     * MEGAcmdSetup.exe : Will move the file (if found) to destLocation
     * server.jar :       Will move the file (if found) to destLocation
     * */
	private boolean userFoundFileAndMoved(String fileName, String destLocation) throws RuntimeException {
		// shall ask user where to find JAR file. If jar is there, save location to local_config. Else do nothing
    	String destFolder = appConfig.getServerJarFolder();
    	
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
        	if (jarField.getText().trim().isEmpty()) return false;


        	try {
        	    // === CASO 1: user entered a folder path
        		// -> convert user input to path, then iterate folder
        	    // Questo gestisce automaticamente \ su Windows e / su Linux/Mac
        	    Path path = Paths.get(jarField.getText().trim()).toAbsolutePath().normalize();

        	    if (Files.isDirectory(path)) {
        	    	
        	    	try{
        	    		Path expectedSource =  path.resolve(fileName);
        	    		if(! Files.exists(expectedSource) || !Files.isRegularFile(expectedSource) ) return false;
        	    		return FileUtils.moveFile(expectedSource.toAbsolutePath().toString(), destFolder);
        	    	} catch (InvalidPathException _) { System.out.println("Cannot find the jar path. Aborting"); return false; }
        	    } 
        	    // === CASO 2: L'utente ha inserito il FILE completo (es. C:\Minecraft\server.jar) ===
        	    else if (Files.exists(path) && Files.isRegularFile(path)) {
        	        
        	        // Controlliamo che il file si chiami davvero "server.jar"
        	        // getFileName() restituisce l'ultimo pezzo del percorso, indipendentemente dai separatori usati
        	        String realName = path.getFileName().toString();
        	        
        	        if (realName.equals(fileName)) {
        	            
        	            // TROVATO!
        	            // Attenzione: Qui l'input era il filee
        	        	return FileUtils.moveFile(path.toAbsolutePath().toString(), destFolder);
        	        }
        	    }

        	} catch (InvalidPathException | SecurityException e) {
        	    // L'utente ha scritto caratteri illegali (es. ? < > *)
        	    System.err.println("Input percorso non valido: " + jarField.getText().trim());
        	    return false;
        	}
        } // !YES_OPTION ?
        else throw new RuntimeException();
        return false;
	}