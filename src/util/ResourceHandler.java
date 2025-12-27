package util;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class ResourceHandler {

    /**
     * Extract a file from internal Resources and copies it to its default location.
     * @param resourceName file name inside src/resources (as: "/server.jar")
     * @param destinationPath Destination path where file should be saved (inclusive of file name)
     * @return true if extracted successfully or file already exists, false otherwise or if error
     */
    public static boolean extractResource(String resourceName, String destinationPath) {
        File destFile = new File(destinationPath);
        
        // If already exists in destination, there's nothing to be done
        if (destFile.exists()) return true;

        System.out.println("[SETUP] Estrazione risorsa: " + resourceName + "...");

        // Check for destination folder to exist
        if (destFile.getParentFile() != null) {
            destFile.getParentFile().mkdirs();
        }

        // Java Magic: getResourceAsStream checks also inside the compiled .jar
        try (InputStream is = ResourceHandler.class.getResourceAsStream(resourceName)) {
            if (is == null) {
                System.err.println("[ERRORE] Risorsa non trovata nel JAR: " + resourceName);
                return false;
            }
            
            Files.copy(is, destFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[SETUP] Estrazione completata: " + destinationPath);
            return true;
            
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }
}