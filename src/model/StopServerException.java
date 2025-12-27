package model;

// Estende Exception, quindi DEVE essere gestita con try-catch
public class StopServerException extends Exception {
    /**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	
	private boolean status;

    public StopServerException(boolean status) {
        super("");
        this.status = status;
    }

    public boolean getStatus() {
        return status;
    }
}