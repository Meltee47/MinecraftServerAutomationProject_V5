package model;

public enum ServerStatus {
	// - somebody else is hosting
	ON_CLOUD,
	// - I am hosting
	ON,
	OFF,
	// - local state - on this very machine
//	ON_LOCAL_ONLY,
	// - startup and shutdown - launched by start() and stop()
	STARTING_UP,
	SHUTTING_DOWN;
	
	public String getColor(ServerStatus ss) {
		if(ss == ServerStatus.ON) return "green";
		if(ss == ServerStatus.OFF) return "red";
		if(ss == ServerStatus.ON_CLOUD) return "blue";
		// - if ss == STARTING_UP || ss == SHUTTING_DOWN
		return "orange";
	}
}
