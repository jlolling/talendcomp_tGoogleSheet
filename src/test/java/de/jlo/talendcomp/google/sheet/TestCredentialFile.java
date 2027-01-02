package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.After;
import org.junit.Test;

/**
 * Since 7.0 there is one credentials file, the kind of authentication is detected from its content.
 * No network needed: the fake transport is set, so no login happens after the detection.
 */
public class TestCredentialFile {

	static String writeTemp(String content) throws Exception {
		File f = File.createTempFile("credentials", ".json");
		f.deleteOnExit();
		Files.write(f.toPath(), content.getBytes("ISO-8859-1"));
		return f.getAbsolutePath();
	}

	private static GoogleSheetInput init(String content) throws Exception {
		GoogleSheet.setTestTransport(new FakeSheetsTransport());
		GoogleSheetInput client = new GoogleSheetInput();
		client.setCredentialFile(writeTemp(content));
		client.initializeClient();
		return client;
	}

	@After
	public void tearDown() {
		GoogleSheet.setTestTransport(null);
	}

	@Test
	public void testServiceAccountKeyIsDetected() throws Exception {
		GoogleSheetInput client = init("{\"type\": \"service_account\", \"client_email\": \"x@p.iam.gserviceaccount.com\"}");
		assertTrue(client.isUseServiceAccount());
	}

	@Test
	public void testOAuthDesktopClientIsDetected() throws Exception {
		GoogleSheetInput client = init("{\"installed\": {\"client_id\": \"x.apps.googleusercontent.com\"}}");
		assertFalse(client.isUseServiceAccount());
	}

	@Test
	public void testP12KeyFailsWithHint() throws Exception {
		Exception e = assertThrows(Exception.class, () -> init("0\u0082\u0003binary p12 content"));
		assertTrue(e.getMessage(), e.getMessage().contains("P12 keys are no longer supported since version 7.0"));
	}

	@Test
	public void testWebClientFailsWithHint() throws Exception {
		Exception e = assertThrows(Exception.class, () -> init("{\"web\": {\"client_id\": \"x\"}}"));
		assertTrue(e.getMessage(), e.getMessage().contains("Web application") && e.getMessage().contains("Desktop app"));
	}

	@Test
	public void testOtherJsonFailsWithHint() throws Exception {
		Exception e = assertThrows(Exception.class, () -> init("{\"type\": \"authorized_user\"}"));
		assertTrue(e.getMessage(), e.getMessage().contains("neither the JSON key of a service account nor an OAuth client") && e.getMessage().contains("authorized_user"));
	}

	@Test
	public void testMissingFile() throws Exception {
		GoogleSheetInput client = new GoogleSheetInput(); // without fake transport: the file must exist
		client.setCredentialFile("/does/not/exist.json");
		Exception e = assertThrows(Exception.class, () -> client.initializeClient());
		assertTrue(e.getMessage(), e.getMessage().contains("does not exist or is not readable"));
	}

	@Test
	public void testEmptyFileSettingFails() {
		Exception e = assertThrows(IllegalArgumentException.class, () -> new GoogleSheetInput().setCredentialFile(" "));
		assertEquals(true, e.getMessage().startsWith("Credentials file is not set"));
	}

}
