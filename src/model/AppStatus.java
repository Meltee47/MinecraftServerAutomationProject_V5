package model;

public enum AppStatus {
	// - all ok
	OK,
	// - error with local files
	LOCAL_FOLDER_PERM_ERROR, // - permission to access / write local folder not granted
	LOCAL_CONFIG_ERROR,		 // - could not read / find local config file
	// - error with MEGA
	MEGA_INSTALL_ERROR,	 // - could not install MEGA
	MEGA_ERROR,	 // - generic error with using mega
	// - connection error
	CLIENT_OFFLINE,			 // - could not connect to google.com
	MEGA_UNREACHABLE,		 // - could not connect to MEGA server (but to google.com YES)
	// - generic error
	ERROR;					 // - unhandled error
	
	public boolean isOK(AppStatus as) {
		return as == AppStatus.OK;
	}
}