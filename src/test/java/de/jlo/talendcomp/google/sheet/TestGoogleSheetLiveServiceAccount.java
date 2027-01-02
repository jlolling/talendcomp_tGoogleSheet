package de.jlo.talendcomp.google.sheet;

import static org.junit.Assume.assumeTrue;

import org.junit.BeforeClass;

/**
 * Live test with a service account (JSON key from <code>credential.file</code>).
 * A service account has no Drive storage and cannot create spreadsheets (Google answers 403 "The caller does not have permission"):
 * <code>spreadsheet.id</code> must name a spreadsheet shared with the service account as editor, otherwise the tests are skipped.
 */
public class TestGoogleSheetLiveServiceAccount extends LiveTestBase {

	@BeforeClass
	public static void setup() throws Exception {
		loadProperties();
		assumeTrue("Property credential.file missing, skip test", getOptional("credential.file") != null);
		spreadsheetId = getOptional("spreadsheet.id");
		assumeTrue("Property spreadsheet.id missing, skip test", spreadsheetId != null);
	}

	@Override
	protected <T extends GoogleSheet> T init(T client) throws Exception {
		client.setApplicationName("tGoogleSheet test");
		client.setCredentialFile(getOptional("credential.file"));
		client.setTimeoutInSeconds(getTimeout());
		client.setMaxRetriesInCaseOfErrors(3);
		client.initializeClient();
		return client;
	}

}
