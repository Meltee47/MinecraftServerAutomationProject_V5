package model;

// Estende Exception, quindi DEVE essere gestita con try-catch
public class StartupException extends Exception {
    /**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	
	private AppStatus status;

    public StartupException(String message, AppStatus status) {
        super(message);
        this.status = status;
    }

    public AppStatus getStatus() {
        return status;
    }
}