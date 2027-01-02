package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.FileReader;
import java.io.Reader;

import org.junit.AfterClass;
import org.junit.BeforeClass;

import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.HttpResponse;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.gson.JsonParser;

/**
 * Live test with an OAuth client for desktop apps (client secret JSON from <code>oauth-credential.file</code>).
 * The spreadsheet is created in the Drive of the user and deleted at the end.
 * <p>
 * The first run needs the approval in the browser; afterwards the token is stored in a directory named after the client id
 * next to the client secret file. Without a stored token the test is skipped, so a build never waits for the browser:
 * run it once with <code>-Dgdrive.oauth.authorize=true</code>.
 */
public class TestGoogleSheetLiveOAuth extends LiveTestBase {

	private static String clientSecretFile;
	private static String user;
	private static GoogleSheetOutput creator;

	@BeforeClass
	public static void setup() throws Exception {
		loadProperties();
		clientSecretFile = getOptional("oauth-credential.file");
		assumeTrue("Property oauth-credential.file missing, skip test", clientSecretFile != null);
		user = props.getProperty("oauth.user", "tGoogleSheet-test").trim();
		String clientId;
		try (Reader r = new FileReader(clientSecretFile)) {
			clientId = JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("installed").get("client_id").getAsString();
		}
		File tokenStore = new File(new File(clientSecretFile).getParentFile(), clientId + "/StoredCredential");
		assumeTrue("No stored OAuth token in " + tokenStore.getParent() + ", skip test. Run once with -Dgdrive.oauth.authorize=true to approve in the browser.",
				tokenStore.exists() || Boolean.getBoolean("gdrive.oauth.authorize"));
		creator = new TestGoogleSheetLiveOAuth().init(new GoogleSheetOutput());
		creator.setDocumentTitle("tGoogleSheet test " + System.currentTimeMillis());
		creator.createSheetDocument();
		spreadsheetId = creator.getSpreadsheetId();
		System.out.println("Created spreadsheet: " + spreadsheetId);
	}

	@AfterClass
	public static void deleteSpreadsheet() throws Exception {
		if (creator != null && spreadsheetId != null) {
			HttpResponse response = new NetHttpTransport().createRequestFactory(creator.getCredential())
					.buildDeleteRequest(new GenericUrl("https://www.googleapis.com/drive/v3/files/" + spreadsheetId))
					.execute();
			assertTrue("Delete of the test spreadsheet failed: " + response.getStatusCode(), response.isSuccessStatusCode());
			System.out.println("Deleted spreadsheet: " + spreadsheetId);
			spreadsheetId = null;
		}
	}

	@Override
	protected <T extends GoogleSheet> T init(T client) throws Exception {
		client.setApplicationName("tGoogleSheet test");
		client.setCredentialFile(clientSecretFile);
		client.setAccountEmail(user);
		client.setTimeoutInSeconds(getTimeout());
		client.setMaxRetriesInCaseOfErrors(3);
		client.initializeClient();
		return client;
	}

}
