package util;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import model.AppConfig;

public class FileUtils {
	
	/* Always accepts String as input, then converts it to Path or File. */
	
	private static final String defaultFileName = "[]UNDEFINED[]"; /// to be reviewed ---------------------/-/-/-/-/-//--///--
	
	//
	
	public static Path convertToPath(String pathIN) {
		String pathOUT = correctSlashes(pathIN);
		while (pathOUT.endsWith("/")) {
		    pathOUT = pathOUT.substring(0, pathOUT.length() - 1);
		}
		return Paths.get(pathOUT);
	}
	
	// readFile now will return the java.util.Properties for better Value handling
	
	public static Properties readFile(String sourceStr) { // the sourceStr has to contain the txt
		return readFile(new File(correctSlashes(sourceStr))); // or null;
	} /// -> might be better to throw an exception ?!?
	
	public static Properties readFile(File file) { // assume file is representatio of file and not folder
		Properties props = new Properties();
		
		if(file.exists() && file.isFile() && file.getAbsolutePath().endsWith(".txt")) {
			try (FileInputStream in = new FileInputStream(file)) {
				//
				props.load(in);
				//
			}catch (IOException io) { 
				io.getLocalizedMessage();
				System.out.println("[FileUtils] Error in reading file");
			}
			//
		} else System.out.println("[FileUtils] Error in reading file. No file selected:\n -> " + file.getAbsolutePath());
		return props;
	}
	
	//
	
	public static Map<String, String> readFileOld(String sourceStr) throws IOException {
		Path path = convertToPath(sourceStr);
		// - Made by ChatGPT
		Map<String, String> map = new HashMap<>();
		
		for (String line : Files.readAllLines(path)) {
	        int index = line.indexOf("=");
	        if (index != -1) {
	            String key = line.substring(0, index).trim();
	            String value = line.substring(index + 1).trim();
	            map.put(key, value);
	        }
	    }
		// - end of GPT
        return map;
	}
	
	public static boolean checkIfLocalFileAvailable(String file) { return checkIfLocalFileAvailable(file, 5); }
	public static boolean checkIfLocalFileAvailable(String file, int seconds) throws IllegalAccessError {
		correctSlashes(file);
		
		// - check if the folder for worlds does already contain a world.zip
		File directory = new File(file);
		if (directory.exists() && directory.isDirectory()) {
			File[] files = directory.listFiles();
            if (files == null || files.length == 0) {
                System.out.println("The directory is empty, no need to worry about losing worlds ;-)");
                return false;
            } else {
                System.out.println("The directory already contains " + defaultFileName + ". Beware when downloading");
                System.out.print("You have " + seconds + " to stop the app, otherwise, overwriting will happen");
                try { Thread.sleep(seconds*1000); }catch (InterruptedException e) { e.printStackTrace(); }
                System.out.println(" - TIME IS OVER");
                return true;
            }
		} else {
			throw new IllegalAccessError("The specified path is not a valid directory. If you see this, things are terribly wrong"
					+ "\nThe path is: " + file);
		}
	}
	
	// static methods to zip, unzip, delete folders
	
	// --- ZIP ---
    public static void zipFolder(String sourceDirS, String zipPathS) throws IOException {
        Path sourceDir = convertToPath(sourceDirS); /// Deve essere <SOLO> la cartella da comprimere
        Path zipPath = convertToPath(zipPathS);     /// Deve essere il Percorso Completo <INCLUSO> il nome del file
        
        // Crea la cartella genitore dello zip se non esiste
        if (zipPath.getParent() != null) Files.createDirectories(zipPath.getParent());

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            Files.walk(sourceDir).filter(p -> !Files.isDirectory(p)).forEach(path -> {
                // Usa '/' come separatore standard nello zip, indipendentemente dall'OS
                String zipEntryName = sourceDir.relativize(path).toString().replace("\\", "/");
                ZipEntry zipEntry = new ZipEntry(zipEntryName);
                try {
                    zos.putNextEntry(zipEntry);
                    Files.copy(path, zos);
                    zos.closeEntry();
                } catch (IOException e) {
                    // Wrap in RuntimeException per uscire dal lambda, verrà catchata fuori
                    throw new RuntimeException(e);
                }
            });
        } catch (RuntimeException e) {
            // Se la causa era IOException, rilanciamo quella per coerenza
            if (e.getCause() instanceof IOException) {
                throw (IOException) e.getCause();
            }
            throw e;
        }
    }
	
	//
	
 // --- UNZIP ---
    /**
     * Unzips a file and moves the newly created one to the destination folder, as specified in parameters
     * @param zipPathS the source path, inclusive of the fileName.zip
     * @param destDirS the folder where extracted files should be pasted into, exclusive of any fileName(s)
     * @throws IOException if any errors occured while moving files
     * @throws ZipException if any errors occured while unzipping
     */
    public static void unzip(String zipPathS, String destDirS) throws IOException, ZipException {
        Path zipPath = convertToPath(zipPathS); /// Deve essere il Percorso Completo <INCLUSO> il nome del file
        Path destDir = convertToPath(destDirS); /// Deve essere <SOLO> la Cartella dove vuoi che finiscano i file
        
        // Assicuriamoci che la destinazione esista
        Files.createDirectories(destDir);

        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path newPath = destDir.resolve(entry.getName()).normalize();

                // === SECURITY CHECK (Zip Slip) ===
                if (!newPath.startsWith(destDir)) {
                    throw new IOException("Zip entry illegale (fuori target): " + entry.getName());
                }
                // =================================

                if (entry.isDirectory()) {
                    Files.createDirectories(newPath);
                } else {
                    if (newPath.getParent() != null) Files.createDirectories(newPath.getParent());
                    Files.copy(zis, newPath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
        }
    }
	
	//
	
	public static void deleteFolderContents(String s) { // Should be the folder which contents are to be erased
		Path sourcePath = convertToPath(s);

		if (Files.isDirectory(sourcePath)) {
		    try (Stream<Path> paths = Files.list(sourcePath)) {
		        paths.forEach(path -> {
		            try {
		                Files.walk(path)
		                    .sorted(Comparator.reverseOrder())
		                    .map(Path::toFile)
		                    .forEach(File::delete);
		            } catch (IOException e) {
		                System.err.println("Failed to delete: " + path + " -> " + e.getMessage()); // was →
		            }
		        });
		        System.out.println("Cleared contents of folder: " + s);
		    } catch (IOException e1) { e1.printStackTrace(); }
		}

	}
	
	//
	
	public static void deleteFolder(String src) throws IOException { // never used 
		Path srcPath = convertToPath(src);
		
		Files.walk(srcPath)
        .sorted(Comparator.reverseOrder())
        .map(Path::toFile)
        .forEach(File::delete);
        System.out.println("Deleted folder: " + src);
	}
	
	public static void deleteFile(String src) {
//		// 1. Converti in Path (gestisce i separatori corretti per l'OS in uso)
	    Path path = java.nio.file.Paths.get(src);
	    
	    if(Files.isDirectory(path)) { System.out.println("Could not delete because it's a directory."); return; }

	    try {
	        // 2. deleteIfExists ritorna true se ha cancellato, false se non c'era nulla
	        boolean deleted = java.nio.file.Files.deleteIfExists(path);
	        
	        // 3. path.getFileName() ti dà il nome senza fare substring manuali rischiose
	        if (deleted) {
	            System.out.println("Deleted: " + path.getFileName());
	        } else {
	            System.out.println("File not found (nothing to delete): " + path.getFileName());
	        }

	    } catch (java.nio.file.DirectoryNotEmptyException e) {
	        System.err.println("Errore: Il path è una cartella non vuota.");
	    } catch (java.io.IOException e) {
	        // Questo cattura errori di permessi o file bloccato (Lock)
	        System.err.println("Impossibile cancellare il file (Lock o Permessi): " + e.getMessage());
	    }
	}
	
	//
	
	public static String correctSlashes(String source) {
		return source.replace("\\", "/");
	}
	
	// <-> \\
	
	/**
	 * Checks and creates default directories and files needed for the app to work
	 */
	 public static void ruleOutErrors() {
		ensureFolderExists(AppConfig.LocalTemporaryFolder);
		ensureFolderExists(AppConfig.LocalServerJarFolder);
		ensureConfigFileExists(AppConfig.LocalConfigFile);
	}
	
	private static boolean ensureFolderExists(String input) {
		// - this will create the directory and any missing parents if they don't exist.
        
		Path tempDir = Paths.get(input);
        try {
            Files.createDirectories(tempDir);
            //            System.out.println("Directory exists or was successfully created: " + tempDir);
            return true;
        } catch (IOException e) {
            System.err.println("Failed to create directory: " + tempDir
            		+ ".\nThe directory probably exists as a file.");
            e.printStackTrace();
            return false;
        }
    }
	
	public static void ensureConfigFileExists() { ensureConfigFileExists(AppConfig.LocalConfigFile); }
	private static void ensureConfigFileExists(String source) {
		
		// Check if local config exists (and any parent dirs) and creates them if not
    	try {
	    	Path fp = Paths.get(source);
	    	if(Files.notExists(fp)) {
	    		Files.createDirectories(fp.getParent());
	    		Files.writeString(fp, AppConfig.toStrings());
	    	}
    	}catch (java.io.IOException e) { System.err.println("[Error] Issue in create file or directories."); }
	}
	
	/**move a file from one place to another (sourceFile shall not be available after)
	 * @param sourceFile inclusive of the file name
	 * @param destFolder exclusive of the file name, just the directory where it should be moved to
	 * @return true if moved successfully, false otherwise
	 * */
	public static boolean moveFile(String sourceFile, String destFolder) { // source inclusive of file name, dest exclusive
		
		// Convertiamo le stringhe in oggetti Path
	    Path sourcePath = Paths.get(sourceFile);
	    Path destDirPath = Paths.get(destFolder);

	    // Verifichiamo che il file sorgente esista
	    if (!Files.exists(sourcePath)) {
	        System.err.println("[MOVE] Errore: Il file sorgente non esiste -> " + sourceFile);
	        return false;
	    }

	    try {
	        // 1. Assicuriamoci che la cartella di destinazione esista
	        // (Se non esiste, la crea. Se esiste, non fa nulla)
	        Files.createDirectories(destDirPath);

	        // 2. Calcoliamo il percorso finale del file
	        // Esempio: "C:/Dest" + "file.txt" = "C:/Dest/file.txt"
	        Path finalDestPath = destDirPath.resolve(sourcePath.getFileName());

	        // 3. Eseguiamo lo spostamento
	        // REPLACE_EXISTING: Se c'è già un file con quel nome lì, lo sovrascrive.
	        // ATOMIC_MOVE: (Opzionale) Garantisce che lo spostamento sia istantaneo (utile per file di lock), 
	        // ma spesso fallisce tra drive diversi, meglio usare solo REPLACE per uso generico.
	        Files.move(sourcePath, finalDestPath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

	        System.out.println("[MOVE] Spostato: " + sourcePath.getFileName());
	        return true;

	    } catch (IOException e) {
	        System.err.println("[MOVE] Errore critico durante lo spostamento: " + e.getMessage());
	        e.printStackTrace();
	        return false;
	    }
	}

	/**
	 * Checks if a folder is empty
	 * @param source the folder to be checked
	 * @return true if parameter was folder and that was empty. False if not a folder or not empty
	 * @throws IOException 
	 */
	public static boolean isFolderEmpty(String source) {
		Path sourcePath = convertToPath(source);
		//
		try (Stream<Path> stream = Files.list(sourcePath)) {
		    return !stream.findAny().isPresent();
		} catch (IOException e) { e.printStackTrace(); return false; }
	}
	
	//
}
