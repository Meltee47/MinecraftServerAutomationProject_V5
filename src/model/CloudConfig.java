package model;

import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.util.Properties;

import util.FileUtils;

public class CloudConfig {
	
	public static final String FILE_NAME = "ServerStatus.txt";
	
	/*  - ServerStatus.txt
	   
	   	ip=0.0.0.0
		port=
		user=
	 * */
	
	// Campi immutabili (final) -> Una volta creata la "foto", non cambia
    private final String ip;
    private final String port;
    private final String user;
    private final long timestamp;

    // Costruttore privato: si usa il metodo factory per creare l'oggetto
    public CloudConfig(String ip, String port, String user, long timestamp) {
        this.ip = ip != null ? ip.trim() : "0.0.0.0";
        this.port = port != null ? port.trim() : "";
        this.user = user != null ? user.trim() : "";
        this.timestamp = timestamp;
    }

    /**
     * METODO FACTORY
     * Questo metodo sa come leggere il file e restituire l'oggetto.
     * L'Orchestrator chiamerà questo.
     */
    public static CloudConfig fromFile(File file) {
        Properties props = FileUtils.readFile(file);
        
        // Valori di default se il file non si apre
        String loadIp = "0.0.0.0";
        String loadPort = "";
        String loadUser = "";
        long ts = 0; // Timestamp

        if(props.isEmpty()) {
        	System.err.println("[CloudConfig] Errore lettura file, uso default: "
        				+ "\n ip = 0.0.0.0"
        				+ "\n port = "
        				+ "\n user = "
        				+ "\n timestamp = 0"
        			);
        }else {
        	// Leggiamo le proprietà (usando stringa vuota come default se manca la chiave)
            loadIp = props.getProperty("ip", "0.0.0.0");
            loadPort = props.getProperty("port", "");
            loadUser = props.getProperty("user", "");
            // Leggiamo il timestamp (default 0 se manca o errore)
            try {
                String tsStr = props.getProperty("timestamp", "0");
                ts = Long.parseLong(tsStr);
            } catch (NumberFormatException e) {
                ts = 0;
            }
            //
        }
        return new CloudConfig(loadIp, loadPort, loadUser, ts);
    }
    
    // Metodo di utilità per sapere se il server è libero
    public boolean isServerFree() {
        // È libero se l'IP è 0.0.0.0 OPPURE se l'IP è vuoto
        if( "0.0.0.0".equals(ip) || ip.isEmpty() ) return true;
        
        // Caso 2: Timeout (Safety Net)
        // 24 ore in millisecondi = 24 * 60 * 60 * 1000 = 86400000
        long twentyFourHoursMsg = 86400000L;
        long currentTime = System.currentTimeMillis();

        // Se il file è più vecchio di 24h, assumiamo sia un residuo di un crash
        if (currentTime - timestamp > twentyFourHoursMsg) {
            System.out.println("[INFO] Rilevato Lock scaduto (vecchio > 24h). Ignoro l'IP.");
            return true; 
        }

        return false;
    }

    // Getters
    public String getCompleteIp() { return (port.equals("25565") || port.equals("")) ? ip : (ip + ":" + port); }
    public String getIp() { return ip; }
    public String getPort() { return port; }
    public String getUser() { return user; }
    public long getTimestamp() { return timestamp; }
    
    private String TimeFromNow(long time) {
    	Duration diff = Duration.between(Instant.now(), Instant.ofEpochMilli(time)).abs();
    	//
    	long days = diff.toDays();
        diff = diff.minusDays(days);

        long hours = diff.toHours();
        diff = diff.minusHours(hours);

        long minutes = diff.toMinutes();
        diff = diff.minusMinutes(minutes);

        long seconds = diff.getSeconds();
    	//
    	if(days > 0) 
    		return String.format("%02d days %02d hours %02d minutes %02d seconds", days, hours, minutes, seconds);
    	else return String.format("%02d hours %02d minutes %02d seconds", hours, minutes, seconds);
    }
    
    @Override
    public String toString() {
    	String one = 
    			  "Cloud Configuration:"
    			+ "\nip = " + ip
    			+ ( ip.equals("0.0.0.0") ? "" : "\nport = " + (port.isBlank() || port.equals("default") ? "25565" : port) );
    	String two =
    			isServerFree() ? "" : "\nlocal ip = " + service.NetworkService.getLocalIP();
    	String three =
    			  "\ncurrent user = " + (user.isBlank() ? "N/A" : user)
    			+ "\ntimestamp = " + timestamp + "ms"
    			+ "\n\n -> last update: " + TimeFromNow(timestamp) + " ago";
    	return one + two + three;
    }
}