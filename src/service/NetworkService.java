package service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;

public class NetworkService {

    private static final String IP_PROVIDER_URL = "https://checkip.amazonaws.com/";
    
    // Configurazione Retry
    private static final int MAX_RETRIES = 3;
    private static final int RETRY_DELAY_MS = 1000; // 1 secondo di attesa tra i tentativi

    public void init() throws model.StartupException {
        System.out.println("Verifica connettività internet...");
        if (!isInternetAvailable()) {
             throw new model.StartupException("Nessuna connessione internet rilevata.", model.AppStatus.CLIENT_OFFLINE);
        }
        System.out.println("Connessione Internet OK.");
    }

    /**
     * Ottiene l'IP Pubblico con meccanismo di RETRY automatico.
     * @return IP made of "IPv4" without port
     */
    public static String getPublicIP() {
        int attempt = 0;
        
        while (attempt < MAX_RETRIES) {
            attempt++;
            
            try {
                // 1. Setup Connessione
                URL url = URI.create(IP_PROVIDER_URL).toURL();
                HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(5000); 
                connection.setReadTimeout(5000);    

                // 2. Lettura
                try (BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
                    String ip = br.readLine();
                    if (ip != null && !ip.trim().isEmpty()) {
                        ip = ip.trim();
//                        System.out.println("[NET] Public IP: " + ip);
                        return ip; // SUCCESSO: Esce subito dal metodo
                    }
                }

            } catch (IOException | IllegalArgumentException e) {
                // 3. Gestione Fallimento
                System.err.println("[NET] Tentativo " + attempt + " fallito: " + e.getMessage());
                
                // Se non abbiamo finito i tentativi, aspettiamo un po'
                if (attempt < MAX_RETRIES) {
                    try {
                        System.out.println("[NET] Riprovo tra " + RETRY_DELAY_MS + "ms...");
                        Thread.sleep(RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt(); // Ripristina stato interrupt
                        break; // Se il thread viene interrotto, usciamo dal loop
                    }
                }
            }
        }
        
        System.err.println("[NET] Impossibile recuperare l'IP dopo " + MAX_RETRIES + " tentativi.");
        return null; // Fallimento totale
    }
    
    /**
     * Ottiene l'indirizzo IP locale (LAN) della macchina (es. 192.168.1.X).
     * Molto più affidabile di InetAddress.getLocalHost().
     */
    public static String getLocalIP() {
        try (final DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName("8.8.8.8"), 10002);
            return socket.getLocalAddress().getHostAddress();
        } catch (Exception e) {
            System.err.println("Impossibile determinare IP locale: " + e.getMessage());
            return "127.0.0.1"; // Fallback su localhost
        }
    }
    
    //

    public boolean isInternetAvailable() {
        // ... (il codice di isInternetAvailable rimane uguale) ...
        try {
            URL url = URI.create("https://www.google.com").toURL();
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("HEAD");
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            return (200 <= connection.getResponseCode() && connection.getResponseCode() <= 399);
        } catch (IOException e) {
            return false;
        }
    }
}