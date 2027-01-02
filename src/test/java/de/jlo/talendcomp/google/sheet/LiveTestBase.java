package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.junit.Test;

/**
 * Writes and reads a real Google Sheet. The subclasses set the authentication.
 * <p>
 * The settings are read from the file <code>gdrive_test.properties</code> in the user home directory.
 * Another file can be set with the system property <code>gdrive.test.properties</code>.
 * If the file does not exist, the tests are skipped.
 * See <code>src/test/resources/gdrive_test.properties.example</code> for the keys.
 */
public abstract class LiveTestBase {

	private static final String PROPERTIES_FILE_NAME = "gdrive_test.properties";
	private static final String PROPERTIES_FILE_SYSTEM_PROPERTY = "gdrive.test.properties";
	protected static final String SHEET_NAME = "tGoogleSheet test";
	protected static Properties props;
	protected static String spreadsheetId;

	protected static File getPropertiesFile() {
		String path = System.getProperty(PROPERTIES_FILE_SYSTEM_PROPERTY);
		if (path != null && path.trim().isEmpty() == false) {
			return new File(path.trim());
		}
		return new File(System.getProperty("user.home"), PROPERTIES_FILE_NAME);
	}

	/**
	 * Loads the properties, skips the test if the file does not exist
	 */
	protected static void loadProperties() throws Exception {
		File propertiesFile = getPropertiesFile();
		assumeTrue("Test properties file " + propertiesFile.getAbsolutePath() + " not found, skip test", propertiesFile.canRead());
		props = new Properties();
		try (InputStream in = new FileInputStream(propertiesFile)) {
			props.load(in);
		}
	}

	/**
	 * @return the value or null if missing or empty
	 */
	protected static String getOptional(String key) {
		String value = props.getProperty(key);
		if (value == null || value.trim().isEmpty()) {
			return null;
		}
		return value.trim();
	}

	protected static int getTimeout() {
		return Integer.parseInt(props.getProperty("timeout.seconds", "120").trim());
	}

	/**
	 * Sets the authentication and initializes the client
	 */
	protected abstract <T extends GoogleSheet> T init(T client) throws Exception;

	private GoogleSheetOutput output() throws Exception {
		GoogleSheetOutput out = init(new GoogleSheetOutput());
		out.setSpreadsheetId(spreadsheetId);
		out.setSheetName(SHEET_NAME);
		return out;
	}

	private static void addRow(GoogleSheetOutput out, Object... values) {
		for (Object v : values) {
			out.addValue(v, null);
		}
		out.addRow();
	}

	private List<Object[]> readAll() throws Exception {
		GoogleSheetInput in = init(new GoogleSheetInput());
		in.setSpreadsheetId(spreadsheetId);
		in.setSheetName(SHEET_NAME);
		in.setStartRowIndex(1); // header row
		in.setFindColumnByHeader(true, "Z");
		in.setDataColumnPositionByHeader(0, "name", false);
		in.setDataColumnPositionByHeader(1, "count", false);
		in.executeQuery();
		List<Object[]> rows = new ArrayList<>();
		while (in.next()) {
			if (in.isRowEmpty()) {
				rows.add(null);
			} else {
				rows.add(new Object[] {in.getStringCellValue(0, true, false, false), in.getIntegerCellValue(1, true, false)});
			}
		}
		return rows;
	}

	/**
	 * Clear, write with header, write behind the grid, delete rows, append: checks the behaviour of the real API
	 * the fake (FakeSheetsTransport) imitates.
	 */
	@Test
	public void testWriteAppendRead() throws Exception {
		GoogleSheetOutput out = output();
		out.clearSheet();
		addRow(out, "name", "count");
		addRow(out, "a", 1);
		addRow(out, "b", 2);
		out.executeUpdate();
		assertEquals(3, out.getLastRowIndex());
		out.executeDeleteRowsAfterLastWrittenRow();
		// a row far behind the grid: the grid has to grow
		out = output();
		out.setStartRowIndex(20);
		addRow(out, "far", 20);
		out.executeUpdate();
		assertEquals(20, out.getLastRowIndex());
		// remove it again, rows 4 to 19 stay empty in the grid
		out.executeDeleteRows(20, 20);
		// append has to go behind the last row with data (row 3), not behind the grid (row 19)
		out = output();
		addRow(out, "c", 3);
		addRow(out, "d", 4);
		out.executeAppend();
		System.out.println("Append updated range: " + out.getUpdatedRange());
		assertEquals(5, out.getLastRowIndex());
		List<Object[]> rows = readAll();
		assertEquals(4, rows.size());
		assertEquals("d", rows.get(3)[0]);
		assertEquals(4, rows.get(3)[1]);
	}

	@Test
	public void testUserEnteredNumbers() throws Exception {
		GoogleSheetOutput out = output();
		out.setValueInputOption("USER_ENTERED");
		addRow(out, "name", "count");
		addRow(out, "x", "42");
		addRow(out, "y", new BigDecimal("7"));
		out.executeUpdate();
		out.executeDeleteRowsAfterLastWrittenRow();
		List<Object[]> rows = readAll();
		assertEquals(2, rows.size());
		assertEquals(42, rows.get(0)[1]);
		assertEquals(7, rows.get(1)[1]);
	}

}
