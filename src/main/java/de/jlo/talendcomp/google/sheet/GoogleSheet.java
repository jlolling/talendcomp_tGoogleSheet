package de.jlo.talendcomp.google.sheet;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.jetty.auth.oauth2.LocalServerReceiver;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.HttpRequest;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.json.GenericJson;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.Clock;
import com.google.api.client.util.store.FileDataStoreFactory;
import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.Sheets.Spreadsheets;
import com.google.api.services.sheets.v4.SheetsRequest;
import com.google.api.services.sheets.v4.SheetsScopes;
import com.google.api.services.sheets.v4.model.Sheet;
import com.google.api.services.sheets.v4.model.Spreadsheet;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;


public abstract class GoogleSheet {
	
	private static Logger logger = LogManager.getLogger(GoogleSheet.class);
	private static final Map<String, GoogleSheet> clientCache = new HashMap<String, GoogleSheet>();
	private HttpTransport HTTP_TRANSPORT = null;
	private final JsonFactory JSON_FACTORY = new GsonFactory();
	private File keyFile; // JSON key file of the service account
	private String clientSecretFile = null;
	private String accountEmail;
	private String credentialFile = null;
	private String serviceAccountEmail = null;
	static final String DEFAULT_TOKEN_NAME = "user";
	private HttpRequestInitializer credential = null;
	private String applicationName = null;
	private boolean useServiceAccount = true;
	private boolean useApplicationClientID = false;
	private String credentialDataStoreDir = null;
	private long timeMillisOffsetToPast = 10000;
	private int timeoutInSeconds = 120;
	private int maxRetriesInCaseOfErrors = 1;
	private int currentAttempt = 0;
	private long innerLoopWaitInterval = 100;
	private int errorCode = 0;
	private String errorMessage = null;
	// Sheet specific members
	private String spreadsheetId = null;
	private Sheets sheetService = null;
	private Locale defaultLocale = null;
	private String sheetName = null;
	// only for tests: replaces the connection to Google, no authorization takes place
	private static HttpTransport testTransport = null;
	
	public GoogleSheet() throws Exception {
		if (testTransport != null) {
			HTTP_TRANSPORT = testTransport;
		} else {
			HTTP_TRANSPORT = GoogleNetHttpTransport.newTrustedTransport();
		}
	}
	
	/**
	 * Only for tests: all following clients send their requests to this transport instead of Google
	 * and skip the authorization. null restores the normal behaviour.
	 */
	static void setTestTransport(HttpTransport transport) {
		testTransport = transport;
	}
	
	public static void putIntoCache(String key, GoogleSheet client) {
		clientCache.put(key, client);
	}
	
	public static GoogleSheet getFromCache(String key) {
		return clientCache.get(key);
	}
	
	protected Sheets getService() {
		if (sheetService == null) {
			throw new IllegalStateException("Sheets service not initialized! Call initializeClient() before.");
		}
		return sheetService;
	}

	/**
	 * The JSON file with the credentials: the key of a service account or an OAuth client of the type Desktop app.
	 * initializeClient() detects the kind from the content.
	 */
	public void setCredentialFile(String credentialFile) {
		if (credentialFile == null || credentialFile.trim().isEmpty()) {
			throw new IllegalArgumentException("Credentials file is not set: the JSON key of a service account or the JSON file of an OAuth client (Desktop app)");
		}
		this.credentialFile = credentialFile.trim();
	}

	/**
	 * Google answers a missing share of the spreadsheet only with 403 "The caller does not have permission" (reason forbidden).
	 * Other 403 errors (API not enabled, quota) have another reason or status and keep the message of Google.
	 */
	static boolean isNoAccessError(Exception e) {
		if (e instanceof com.google.api.client.googleapis.json.GoogleJsonResponseException) {
			com.google.api.client.googleapis.json.GoogleJsonResponseException gre = (com.google.api.client.googleapis.json.GoogleJsonResponseException) e;
			if (gre.getStatusCode() == 403 && gre.getDetails() != null) {
				String message = gre.getDetails().getMessage();
				return message != null && message.startsWith("The caller does not have permission");
			}
		}
		return false;
	}

	String buildNoAccessMessage(Exception e) {
		StringBuilder sb = new StringBuilder();
		sb.append("No access to the spreadsheet ");
		sb.append(spreadsheetId != null ? spreadsheetId : "");
		if (useServiceAccount) {
			sb.append(": share it with the service account ");
			sb.append(serviceAccountEmail != null ? serviceAccountEmail : "(client_email in the credentials file)");
			sb.append(" (Viewer to read, Editor to write), or check the File ID.");
		} else {
			sb.append(" for the Google account of the OAuth login (stored token: ");
			sb.append(accountEmail != null && accountEmail.trim().isEmpty() == false ? accountEmail.trim() : DEFAULT_TOKEN_NAME);
			sb.append("): share it with this account (Viewer to read, Editor to write), or check the File ID.");
		}
		sb.append(" Google answered: 403 The caller does not have permission");
		return sb.toString();
	}

	/**
	 * A service account key has "type": "service_account", an OAuth client for desktop apps the section "installed".
	 */
	private void detectCredentialType() throws Exception {
		File f = new File(credentialFile);
		if (f.canRead() == false) {
			throw new IOException("Credentials file: " + f.getAbsolutePath() + " does not exist or is not readable");
		}
		com.google.gson.JsonObject json;
		try (Reader r = new FileReader(f)) {
			json = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
		} catch (Exception e) {
			throw new Exception("The credentials file: " + f.getAbsolutePath() + " is not a JSON file (P12 keys are no longer supported since version 7.0, create a JSON key for the service account in the Google Cloud console): " + e.getMessage(), e);
		}
		String type = json.has("type") && json.get("type").isJsonPrimitive() ? json.get("type").getAsString() : null;
		if ("service_account".equals(type)) {
			debug("Credentials file is the key of a service account");
			useServiceAccount = true;
			useApplicationClientID = false;
			keyFile = f;
			if (json.has("client_email") && json.get("client_email").isJsonPrimitive()) {
				serviceAccountEmail = json.get("client_email").getAsString();
			}
		} else if (json.has("installed")) {
			debug("Credentials file is an OAuth client (Desktop app)");
			useServiceAccount = false;
			useApplicationClientID = true;
			clientSecretFile = credentialFile;
		} else if (json.has("web")) {
			throw new Exception("The credentials file: " + f.getAbsolutePath() + " is an OAuth client of the type Web application. Create an OAuth client of the type Desktop app in the Google Cloud console.");
		} else {
			throw new Exception("The credentials file: " + f.getAbsolutePath() + " is neither the JSON key of a service account nor an OAuth client of the type Desktop app" + (type != null ? " (type: " + type + ")" : "") + ".");
		}
	}

	public void setKeyFile(String file) {
		keyFile = new File(file);
	}

	public void setAccountEmail(String email) {
		accountEmail = email;
	}

	public String getApplicationName() {
		return applicationName;
	}

	public void setApplicationName(String applicationName) {
		this.applicationName = applicationName;
	}

	/**
	 * For tests: the credential of the client, e.g. to delete a test spreadsheet with the Drive API.
	 */
	HttpRequestInitializer getCredential() {
		return credential;
	}

	public boolean isUseServiceAccount() {
		return useServiceAccount;
	}

	public void setUseServiceAccount(boolean useServiceAccount) {
		this.useServiceAccount = useServiceAccount;
	}

	public void setClientSecretFile(String clientSecretFile) {
		this.clientSecretFile = clientSecretFile;
	}
	
	private static final List<String> SCOPES = Arrays.asList(SheetsScopes.SPREADSHEETS, SheetsScopes.DRIVE_FILE, SheetsScopes.DRIVE);

	/**
	 * Only JSON keys are supported: they contain the account email. P12 keys are no longer supported since 7.0.
	 */
	private HttpRequestInitializer authorizeWithServiceAccount() throws Exception {
		debug("Authorize with service account JSON key...");
		if (keyFile == null) {
			throw new Exception("Key file of the service account is not set!");
		}
		if (keyFile.canRead() == false) {
			throw new IOException("keyFile:" + keyFile.getAbsolutePath() + " is not readable");
		}
		GoogleCredentials credentials;
		try (java.io.InputStream in = new java.io.FileInputStream(keyFile)) {
			credentials = GoogleCredentials.fromStream(in);
		} catch (IOException e) {
			throw new Exception("The key file: " + keyFile.getAbsolutePath() + " is not a JSON key of a service account (P12 keys are no longer supported since version 7.0, create a JSON key in the Google Cloud console): " + e.getMessage(), e);
		}
		if ((credentials instanceof ServiceAccountCredentials) == false) {
			throw new Exception("The key file: " + keyFile.getAbsolutePath() + " is not the JSON key of a service account. For an OAuth client use the authentication method Client-ID.");
		}
		return new HttpCredentialsAdapter(credentials.createScoped(SCOPES));
	}

	private Credential authorizeWithClientSecret() throws Exception {
		debug("Authorize with client-ID...");
		if (clientSecretFile == null) {
			throw new IllegalStateException("client secret file is not set");
		}
		File secretFile = new File(clientSecretFile);
		if (secretFile.exists() == false) {
			throw new Exception("Client secret file:" + secretFile.getAbsolutePath() + " does not exists or is not readable.");
		}
		Reader reader = new FileReader(secretFile);
		// Load client secrets.
		GoogleClientSecrets clientSecrets = GoogleClientSecrets.load(JSON_FACTORY, reader);
		try {
			reader.close();
		} catch (Throwable e) {}
		// Checks that the defaults have been replaced (Default =
		// "Enter X here").
		if (clientSecrets.getInstalled() == null) {
			throw new IllegalStateException("The credentials in the file: " + secretFile.getAbsolutePath() + " are not suitable for this component. Please take car you choose the authentication type for Desktop (formally known as Installed Applications). The authentication type for Web applications does not work here.");
		}
		String clientId = clientSecrets
				.getDetails()
				.getClientId();
		if (clientId == null) {
			throw new Exception("The secret file: " + secretFile.getAbsolutePath() + " does not contains a client_id");
		}
		String clientSecret = clientSecrets
				.getDetails()
				.getClientSecret();
		if (clientId.startsWith("Enter")
				|| (clientSecret != null && clientSecret.startsWith("Enter "))) {
			throw new Exception("The client secret file does not contains the credentials. At first you have to pass the web based authorization process!");
		}
		credentialDataStoreDir= secretFile.getParent() + "/" + clientId + "/";
		File credentialDataStoreDirFile = new File(credentialDataStoreDir);             
		if (credentialDataStoreDirFile.exists() == false && credentialDataStoreDirFile.mkdirs() == false) {
			throw new Exception("Credentedial data dir does not exists or cannot created:" + credentialDataStoreDir);
		}
		debug("Credentedial data dir: " + credentialDataStoreDirFile.getAbsolutePath());
		FileDataStoreFactory fdsf = new FileDataStoreFactory(credentialDataStoreDirFile);
		// Set up authorization code flow.
		GoogleAuthorizationCodeFlow flow = new GoogleAuthorizationCodeFlow.Builder(
				HTTP_TRANSPORT, 
				JSON_FACTORY, 
				clientSecrets, 
				SCOPES)
			.setDataStoreFactory(fdsf)
			.setClock(new Clock() {
				@Override
				public long currentTimeMillis() {
					// we must be sure, that we are always in the past from Googles point of view
					// otherwise we get an "invalid_grant" error
					return System.currentTimeMillis() - timeMillisOffsetToPast;
				}
			})
			.build();
		// Authorize.
		return new AuthorizationCodeInstalledApp(
				flow,
				new LocalServerReceiver()).authorize(accountEmail != null && accountEmail.trim().isEmpty() == false ? accountEmail.trim() : DEFAULT_TOKEN_NAME);
	}

	/**
	 * Initialize the Drive service client
	 * Depending of the settings a service account or a client-Id for native applications will be used
	 * @throws Exception
	 */
	public void initializeClient() throws Exception {
		if (credentialFile != null && (testTransport == null || new File(credentialFile).canRead())) {
			detectCredentialType();
		}
		// Authorization.
		final HttpRequestInitializer credential;
		if (testTransport != null) {
			credential = null;
		} else if (useServiceAccount) {
			credential = authorizeWithServiceAccount();
		} else if (useApplicationClientID) {
			credential = authorizeWithClientSecret();
		} else {
			throw new IllegalStateException("No authorisation method set!");
		}
		this.credential = credential;
		sheetService = new Sheets.Builder(
				HTTP_TRANSPORT, 
				JSON_FACTORY, 	
				new HttpRequestInitializer() {
  					@Override
					public void initialize(final HttpRequest httpRequest) throws IOException {
						if (credential != null) {
							credential.initialize(httpRequest);
						}
						httpRequest.setConnectTimeout(timeoutInSeconds * 1000);
						httpRequest.setReadTimeout(timeoutInSeconds * 1000);
					}
				})
	     		.setApplicationName(applicationName)
	     		.build();
	}
	
	public void info(String message) {
		logger.info(message);
	}
	
	public void debug(String message) {
		if (logger.isDebugEnabled()) {
			logger.debug(message);
		}
	}

	public void warn(String message) {
		logger.warn(message);
	}
	
	public void error(String message) {
		error(message, null);
	}

	public void error(String message, Exception e) {
		if (e != null) {
			logger.error(message, e);
		} else {
			logger.error(message);
		}
	}

	/**
	 * sets the maximum attempts to execute a request in case of errors
	 * @param maxRetriesInCaseOfErrors
	 */
	public void setMaxRetriesInCaseOfErrors(Integer maxRetriesInCaseOfErrors) {
		if (maxRetriesInCaseOfErrors != null) {
			this.maxRetriesInCaseOfErrors = maxRetriesInCaseOfErrors;
		}
	}

	public int getLastHttpStatusCode() {
		return errorCode;
	}

	public String getLastHttpStatusMessage() {
		return errorMessage;
	}

	public int getMaxRetriesInCaseOfErrors() {
		return maxRetriesInCaseOfErrors;
	}

	public boolean hasSpreadsheetId() {
		return spreadsheetId != null && spreadsheetId.trim().isEmpty() == false;
	}

	public String getSpreadsheetId() {
		if (spreadsheetId == null || spreadsheetId.trim().isEmpty()) {
			throw new IllegalStateException("spreadsheetId (or fileId) not set!");
		}
		return spreadsheetId;
	}

	private static final java.util.regex.Pattern URL_ID_PATH = java.util.regex.Pattern.compile("/d/([A-Za-z0-9_-]+)");
	private static final java.util.regex.Pattern URL_ID_PARAM = java.util.regex.Pattern.compile("[?&]id=([A-Za-z0-9_-]+)");

	/**
	 * @param spreadsheetId the ID of the spreadsheet or its URL, e.g. https://docs.google.com/spreadsheets/d/&lt;ID&gt;/edit?gid=0
	 * or https://drive.google.com/open?id=&lt;ID&gt;: the ID is taken from the URL
	 */
	public void setSpreadsheetId(String spreadsheetId) {
		if (spreadsheetId == null || spreadsheetId.trim().isEmpty()) {
			throw new IllegalArgumentException("File ID is not set: set the ID of the spreadsheet or its URL");
		}
		this.spreadsheetId = extractSpreadsheetId(spreadsheetId);
	}

	/**
	 * @return the ID: a value with "/" or "?" is taken as URL and the ID extracted from it, every other value is the ID itself
	 */
	static String extractSpreadsheetId(String value) {
		String v = value.trim();
		if (v.contains("/") == false && v.contains("?") == false) {
			return v;
		}
		java.util.regex.Matcher m = URL_ID_PATH.matcher(v);
		if (m.find()) {
			return m.group(1);
		}
		m = URL_ID_PARAM.matcher(v);
		if (m.find()) {
			return m.group(1);
		}
		throw new IllegalArgumentException("File ID: cannot find the ID in the URL: " + v + ". Expected a URL like https://docs.google.com/spreadsheets/d/<ID>/edit");
	}

	public boolean isUseApplicationClientID() {
		return useApplicationClientID;
	}

	public void setUseApplicationClientID(boolean useApplicationClientID) {
		this.useApplicationClientID = useApplicationClientID;
	}

	public int getTimeoutInSeconds() {
		return timeoutInSeconds;
	}

	/**
	 * @param timeoutInSeconds connect and read timeout of every request, 0 means no timeout, null keeps the default (120 s)
	 */
	public void setTimeoutInSeconds(Integer timeoutInSeconds) {
		if (timeoutInSeconds != null) {
			if (timeoutInSeconds < 0) {
				throw new IllegalArgumentException("Invalid timeout: " + timeoutInSeconds + " s. Use 0 for no timeout or a positive number of seconds");
			}
			this.timeoutInSeconds = timeoutInSeconds;
		}
	}

	public long getTimeMillisOffsetToPast() {
		return timeMillisOffsetToPast;
	}

	public void setTimeMillisOffsetToPast(Long timeMillisOffsetToPast) {
		if (timeMillisOffsetToPast != null) {
			this.timeMillisOffsetToPast = timeMillisOffsetToPast;
		}
	}

	protected com.google.api.client.json.GenericJson execute(SheetsRequest<?> request) throws Exception {
		try {
			Thread.sleep(innerLoopWaitInterval);
		} catch (InterruptedException e) {}
		com.google.api.client.json.GenericJson response = null;
		int waitTime = 1000;
		for (currentAttempt = 0; currentAttempt < maxRetriesInCaseOfErrors; currentAttempt++) {
			errorCode = 0;
			try {
				if (logger.isDebugEnabled()) {
					debug("Request: " + request.toString());
					debug("Request body: " + request.getJsonContent());
				}
				response = (GenericJson) request.execute();
				if (logger.isDebugEnabled()) {
					debug("Response: " + response.toString());
				}
				break;
			} catch (Exception ge) {
				warn("Got error:" + ge.getMessage());
				errorMessage = ge.getMessage();
				if (ge instanceof NullPointerException) {
					errorMessage = ge.toString();
				}
				if (ge instanceof HttpResponseException) {
					errorCode = ((HttpResponseException) ge).getStatusCode();
				}
				if (ExceptionUtil.canBeIgnored(ge) == false) {
					error("Stop processing because of the error does not allow a retry.");
					if (isNoAccessError(ge) && (request instanceof Sheets.Spreadsheets.Create) == false) {
						throw new Exception(buildNoAccessMessage(ge), ge);
					}
					throw ge;
				}
				if (currentAttempt == (maxRetriesInCaseOfErrors - 1)) {
					error("All " + maxRetriesInCaseOfErrors + " attempts of the request have been failed:" + ge.getMessage(), ge);
					throw ge;
				} else {
					// wait
					try {
						warn("Retry (attempt: " + (currentAttempt + 1) + " of " + maxRetriesInCaseOfErrors + ") request in " + waitTime + "ms");
						Thread.sleep(waitTime);
					} catch (InterruptedException ie) {}
					int random = (int) (Math.random() * 500);
					waitTime = (waitTime * 2) + random;
				}
			}
		}
		return response;
	}

	/**
	 * @param locale language or language and country: "de", "de_DE" or "de-DE"
	 */
	protected Locale createLocale(String locale) {
		return Locale.forLanguageTag(locale.trim().replace('_', '-'));
	}

	public void setDefaultLocale(String localeStr) {
		if (localeStr != null && localeStr.trim().isEmpty() == false) {
			defaultLocale = createLocale(localeStr);
		}
	}
	
	public Locale getDefaultLocale() {
		if (defaultLocale == null) {
			defaultLocale = Locale.ENGLISH;
		}
		return defaultLocale;
	}

	public String getSheetName() {
		return sheetName;
	}

	public void setSheetName(String sheetName) {
		if (CellUtil.isEmpty(sheetName) == false) {
			this.sheetName = sheetName;
		}
	}
	
	public List<Sheet> listSheets() throws Exception {
		Spreadsheets.Get reqGetSheets = getService().spreadsheets().get(getSpreadsheetId());
		reqGetSheets.setPrettyPrint(false);
		reqGetSheets.setIncludeGridData(false);
		Spreadsheet spreadSheet = (Spreadsheet) execute(reqGetSheets);
		List<Sheet> listSheets = spreadSheet.getSheets();
		return listSheets;
	}

}
