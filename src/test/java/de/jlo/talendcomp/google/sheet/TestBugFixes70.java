package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import de.jlo.talendcomp.javajet.mock.FakeMetadataTable;
import de.jlo.talendcomp.javajet.mock.FakeNode;

/**
 * Bugs of version 6.2 fixed in 7.0, and the column numbers starting with 1 (1 = A) since 7.0.
 */
public class TestBugFixes70 extends GeneratedJobTestBase {

	private final Map<String, Object> globalMap = new HashMap<>();

	private static final Object[][] DATA = {
		{"name", "count", "price"},
		{"a", 1, 1.5},
		{"b", 2, 2.25},
		{" c ", 3, null}
	};

	private static FakeMetadataTable schema() {
		return new FakeMetadataTable("s")
				.addColumn("name", "id_String", true)
				.addColumn("count", "id_Integer", true)
				.addColumn("price", "id_Double", true);
	}

	private FakeSheetsTransport.FakeSheet sheet(Object[]... rows) {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeSheetsTransport.fill(s, 1, "A", rows);
		return s;
	}

	private FakeNode input(FakeMetadataTable schema) {
		FakeNode node = createNode("tGoogleSheetInput", schema);
		node.setParam("FILE_ID", "\"ss1\"");
		return node;
	}

	private List<Object[]> read(FakeNode node, FakeMetadataTable schema) throws Exception {
		return inputJob(node, schema).apply(null, globalMap);
	}

	private FakeSheetsTransport.FakeSheet existing() {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeSheetsTransport.fill(s, 1, "A", row("old1", 1), row("old2", 2), row("old3", 3), row("old4", 4));
		return s;
	}

	private static FakeMetadataTable outSchema() {
		return new FakeMetadataTable("s").addColumn("name", "id_String", true).addColumn("count", "id_Integer", true);
	}

	private FakeNode output() {
		FakeNode node = createNode("tGoogleSheetOutput", outSchema());
		node.setParam("CREATE_NEW_FILE", "false");
		node.setParam("FILE_ID", "\"ss1\"");
		return node;
	}

	private void write(FakeNode node, List<Object[]> rows) throws Exception {
		outputJob(node, outSchema()).apply(rows, globalMap);
	}

	private static final List<Object[]> TWO_ROWS = Arrays.asList(row("x", 10), row("y", 20));

	// ---------------- tGoogleSheetInput

	/** B1: the default settings (header names, start row 1) fail: the header row would be row 0 */
	@Test
	public void testB1DefaultSettingsWork() throws Exception {
		sheet(DATA);
		assertEquals(3, read(input(schema()), schema()).size());
	}

	/** B2: without header the limit delivers one row too many */
	@Test
	public void testB2LimitWithoutHeader() throws Exception {
		sheet(DATA);
		FakeNode node = input(schema());
		node.setParam("CONFIG_COLUMN_POS", "false");
		node.setParam("START_ROW_INDEX", "2");
		node.setParam("LIMIT", "1");
		assertEquals(1, read(node, schema()).size());
	}

	/** B3: Trim all columns and the trim table have no effect */
	@Test
	public void testB3Trim() throws Exception {
		sheet(DATA);
		FakeNode node = input(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setParam("TRIMALL", "true");
		assertEquals("c", read(node, schema()).get(2)[0]);
		google = new FakeSheetsTransport();
		GoogleSheet.setTestTransport(google);
		sheet(DATA);
		node = input(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setSchemaTableValue("TRIMSELECT", "name", "TRIM", "true");
		assertEquals("c", read(node, schema()).get(2)[0]);
	}

	/** B4: Ignore if missing aborts with "No sheetColumnIndex found" instead of delivering null */
	@Test
	public void testB4IgnoreIfMissing() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("name", "id_String", true).addColumn("missing", "id_String", true);
		FakeNode node = input(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setSchemaTableValue("FIELD_CONFIG", "missing", "IGNORE_IF_MISSING", "true");
		List<Object[]> rows = read(node, schema);
		assertArrayEquals(new Object[] {"a", null}, rows.get(0));
	}

	/** B5: an empty start row does not compile (&amp;&amp; instead of || in the template) */
	@Test
	public void testB5EmptyStartRowCompiles() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("a", "id_String", true).addColumn("b", "id_String", true);
		FakeNode node = input(schema);
		node.setParam("CONFIG_COLUMN_POS", "false");
		node.setParam("START_ROW_INDEX", "");
		node.setParam("START_COLUMN_INDEX", "");
		List<Object[]> rows = read(node, schema);
		assertEquals(4, rows.size()); // from row 1, column A
		assertArrayEquals(new Object[] {"name", "count"}, rows.get(0));
	}

	/** B6: the hidden start column shifts the configured column positions */
	@Test
	public void testB6HiddenStartColumnHasNoEffect() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("count", "id_Integer", true).addColumn("price", "id_Double", true);
		FakeNode node = input(schema);
		node.setParam("CONFIG_COLUMN_POS_BY_HEADER", "false");
		node.setParam("START_ROW_INDEX", "2");
		node.setParam("START_COLUMN_INDEX", "\"B\""); // hidden by CONFIG_COLUMN_POS
		node.setSchemaTableValue("FIELD_CONFIG", "count", "COLUMN_INDEX", "\"B\"");
		node.setSchemaTableValue("FIELD_CONFIG", "price", "COLUMN_INDEX", "\"C\"");
		assertArrayEquals(new Object[] {1, 1.5}, read(node, schema).get(0));
	}

	/**
	 * B7: with header positions a value is lost if the row ends before the schema position (Google cuts empty cells at the end).
	 * Here all values get lost, the row counts as empty and Stop at empty row ends the reading.
	 */
	@Test
	public void testB7ShortRowWithOtherColumnOrder() throws Exception {
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a"});
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("price", "id_Double", true).addColumn("count", "id_Integer", true).addColumn("name", "id_String", true);
		FakeNode node = input(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		assertArrayEquals(new Object[] {null, null, "a"}, read(node, schema).get(0));
	}

	/** B8: with header names an empty sheet fails instead of delivering no rows */
	@Test
	public void testB8EmptySheetWithHeader() throws Exception {
		sheet();
		FakeNode node = input(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		assertEquals(0, read(node, schema()).size());
	}

	/** B9: NB_LINE counts the empty row at which reading stops and the skipped rows */
	@Test
	public void testB9NbLineCountsDeliveredRows() throws Exception {
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a", 1, 1.5}, new Object[] {}, new Object[] {"b", 2, 2.25});
		FakeNode node = input(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		assertEquals(1, read(node, schema()).size());
		assertEquals(1, globalMap.get("tGoogleSheetInput_1_NB_LINE"));
	}

	/** B10: a locale with country ("de_DE") gets the country "_DE" */
	@Test
	public void testB10LocaleWithCountry() throws Exception {
		assertEquals("DE", new GoogleSheetInput().createLocale("de_DE").getCountry());
	}

	// ---------------- tGoogleSheetOutput

	/** B11: "Remove all rows in this sheet before writing" did nothing, now the write mode CLEAR_AND_WRITE */
	@Test
	public void testB11ClearSheet() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		FakeNode node = output();
		node.setParam("WRITE_MODE", "CLEAR_AND_WRITE");
		node.setParam("DELETE_ROWS_AFTER_LAST_WRITTEN_ROW", "false");
		write(node, TWO_ROWS);
		assertEquals(2, s.lastDataRow());
	}

	/**
	 * B13: Append rows writes after the end of the grid instead of after the last row with data,
	 * a sheet with 1000 rows (default of a new sheet) gets empty rows between.
	 * Google appends after the "table" found in the given range; the component passes a range behind the grid.
	 */
	@Test
	public void testB13AppendAfterLastDataRow() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		FakeNode node = output();
		node.setParam("WRITE_MODE", "APPEND");
		write(node, TWO_ROWS);
		assertEquals(Arrays.asList("x", new BigDecimal(10)), s.row(5));
		assertEquals(6, s.lastDataRow());
		assertEquals(6, globalMap.get("tGoogleSheetOutput_1_LAST_ROW_INDEX"));
	}

	/** B14: without input rows "Delete rows after last written row" leaves the old first row */
	@Test
	public void testB14NoRowsClearsTheOldData() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		write(output(), Arrays.asList());
		assertEquals(0, s.lastDataRow());
	}

	/** B15: without Die on error the error of the following step overwrites the real cause in ERROR_MESSAGE */
	@Test
	public void testB15ErrorMessageKeepsTheCause() throws Exception {
		existing();
		FakeNode node = output();
		node.setParam("FILE_ID", "\"other\"");
		node.setParam("DIE_ON_ERROR", "false");
		write(node, TWO_ROWS);
		String message = String.valueOf(globalMap.get("tGoogleSheetOutput_1_ERROR_MESSAGE"));
		assertTrue(message, message.contains("404"));
	}

	/** B17: a single column with several rows failed, the range was a single cell */
	@Test
	public void testB17SingleColumn() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("name", "id_String", true);
		FakeNode node = createNode("tGoogleSheetOutput", schema);
		node.setParam("CREATE_NEW_FILE", "false");
		node.setParam("FILE_ID", "\"ss1\"");
		outputJob(node, schema).apply(Arrays.asList(row("x"), row("y"), row("z")), globalMap);
		assertEquals(Arrays.asList("z", new BigDecimal(3)), s.row(3));
		assertEquals(3, s.lastDataRow());
	}

	/** B18: a start row outside the grid appended and wrote the rows again, now the grid grows */
	@Test
	public void testB18StartRowOutsideGrid() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		s.rowCount = 10;
		FakeNode node = output();
		node.setParam("START_ROW_INDEX", "9");
		node.setParam("DELETE_ROWS_AFTER_LAST_WRITTEN_ROW", "false");
		write(node, Arrays.asList(row("x", 1), row("y", 2), row("z", 3)));
		assertEquals(11, s.rowCount);
		assertEquals(Arrays.asList("z", new BigDecimal(3)), s.row(11));
		assertEquals(11, s.lastDataRow());
		assertEquals(11, globalMap.get("tGoogleSheetOutput_1_LAST_ROW_INDEX"));
	}

	/** B19: Language for number and date formats was read from the settings but never used */
	@Test
	public void testB19LocaleForDates() throws Exception {
		sheet(new Object[] {"d"}, new Object[] {"25. Dezember 2024"});
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn(
				new de.jlo.talendcomp.javajet.mock.FakeMetadataColumn("d", "id_Date").nullable(true).pattern("\"dd. MMMM yyyy\""));
		FakeNode node = input(schema);
		node.setParam("DEFAULT_LOCALE", "\"de_DE\"");
		assertEquals(new java.text.SimpleDateFormat("yyyy-MM-dd").parse("2024-12-25"), read(node, schema).get(0)[0]);
	}

	/** B20: 429 quota errors of the Sheets API (without error list) were not retried */
	@Test
	public void testB20QuotaErrorIsRetried() throws Exception {
		sheet(DATA);
		FakeNode node = input(schema());
		node.setParam("START_ROW_INDEX", "1");
		node.setParam("MAX_ATTEMPTS", "3");
		google.failNextRequestsWithQuotaError(2);
		assertEquals(3, read(node, schema()).size());
		assertEquals(2, java.util.Collections.frequency(google.getRequestLog(), "429"));
	}

	@Test
	public void testTimeoutSetting() throws Exception {
		existing();
		FakeNode node = output();
		node.setParam("TIMEOUT_IN_SEC", "7");
		write(node, java.util.Collections.singletonList(row("x", 1)));
		assertEquals(7, ((GoogleSheet) globalMap.get("tGoogleSheetOutput_1")).getTimeoutInSeconds());
		sheet(DATA);
		FakeNode in = input(schema());
		in.setParam("START_ROW_INDEX", "1");
		read(in, schema()); // default
		assertEquals(120, ((GoogleSheet) globalMap.get("tGoogleSheetInput_1")).getTimeoutInSeconds());
	}

	/** 403 of a spreadsheet not shared with the account: the message says what to do */
	@Test
	public void testNoAccessWithServiceAccount() throws Exception {
		sheet(DATA);
		google.denyAccess();
		FakeNode node = input(schema());
		node.setParam("CLIENT_SECRET_FILE", "\"" + TestCredentialFile.writeTemp("{\"type\":\"service_account\",\"client_email\":\"job@p.iam.gserviceaccount.com\"}") + "\"");
		Exception e = org.junit.Assert.assertThrows(Exception.class, () -> read(node, schema()));
		String message = rootMessage(e, "No access");
		assertTrue(message, message.startsWith("No access to the spreadsheet ss1: share it with the service account job@p.iam.gserviceaccount.com"));
	}

	@Test
	public void testNoAccessWithOAuthWithoutDieOnError() throws Exception {
		existing();
		google.denyAccess();
		FakeNode node = output();
		node.setParam("CLIENT_SECRET_FILE", "\"" + TestCredentialFile.writeTemp("{\"installed\":{\"client_id\":\"x\"}}") + "\"");
		node.setParam("USER_ACCOUNT_EMAIL", "\"someone@gmail.com\"");
		node.setParam("DIE_ON_ERROR", "false");
		write(node, java.util.Collections.singletonList(row("x", 1)));
		String message = (String) globalMap.get("tGoogleSheetOutput_1_ERROR_MESSAGE");
		assertTrue(message, message.contains("No access to the spreadsheet ss1 for the Google account of the OAuth login (stored token: someone@gmail.com)"));
	}

	private static String rootMessage(Throwable t, String start) {
		while (t != null) {
			if (t.getMessage() != null && t.getMessage().contains(start)) {
				return t.getMessage();
			}
			t = t.getCause();
		}
		return "";
	}

	// ---------------- column numbers start with 1 (1 = A) since 7.0

	@Test
	public void testInputColumnNumbers() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("price", "id_Double", true).addColumn("count", "id_Integer", true);
		FakeNode node = input(schema);
		node.setParam("CONFIG_COLUMN_POS_BY_HEADER", "false");
		node.setParam("START_ROW_INDEX", "2");
		node.setSchemaTableValue("FIELD_CONFIG", "price", "COLUMN_INDEX", "3");
		node.setSchemaTableValue("FIELD_CONFIG", "count", "COLUMN_INDEX", "\"2\"");
		assertArrayEquals(new Object[] {1.5, 1}, read(node, schema).get(0));
	}

	@Test
	public void testInputStartColumnNumber() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("price", "id_Double", true);
		FakeNode node = input(schema);
		node.setParam("CONFIG_COLUMN_POS", "false");
		node.setParam("START_ROW_INDEX", "2");
		node.setParam("START_COLUMN_INDEX", "3"); // C
		assertArrayEquals(new Object[] {1.5}, read(node, schema).get(0));
	}

	@Test
	public void testColumnNumberZeroFailsWithHint() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("name", "id_String", true);
		FakeNode node = input(schema);
		node.setParam("CONFIG_COLUMN_POS_BY_HEADER", "false");
		node.setSchemaTableValue("FIELD_CONFIG", "name", "COLUMN_INDEX", "0");
		RuntimeException e = org.junit.Assert.assertThrows(RuntimeException.class, () -> read(node, schema));
		assertTrue(e.getMessage(), e.getMessage().contains("Column numbers start with 1 (1 = A), since version 7.0"));
	}

	@Test
	public void testHeaderInRow3() throws Exception {
		sheet(new Object[] {"report"}, new Object[] {}, DATA[0], DATA[1], DATA[2]);
		FakeNode node = input(schema());
		node.setParam("START_ROW_INDEX", "3");
		node.setParam("STOP_AT_EMPTY_ROW", "false");
		List<Object[]> rows = read(node, schema());
		assertEquals(2, rows.size());
		assertArrayEquals(new Object[] {"a", 1, 1.5}, rows.get(0));
	}

	@Test
	public void testCellUtilColumns() {
		assertEquals(0, CellUtil.toColumnIndex("A"));
		assertEquals(0, CellUtil.toColumnIndex("1"));
		assertEquals(27, CellUtil.toColumnIndex("AB"));
		assertEquals(27, CellUtil.toColumnIndex(28));
		org.junit.Assert.assertThrows(IllegalArgumentException.class, () -> CellUtil.toColumnIndex("A1"));
		assertEquals("'Data 2024'!A1:C", CellUtil.buildRange("Data 2024", "A", 2, 1, null));
		assertEquals("Sheet1!B2:B5", CellUtil.buildRange("Sheet1", "B", 1, 2, 5));
	}

	// ---------------- library

	/** B16: every debug message goes to System.out if debug logging is off */
	@Test
	public void testB16NoDebugOutputToStdout() throws Exception {
		PrintStream original = System.out;
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		System.setOut(new PrintStream(buffer, true));
		try {
			new GoogleSheetInput().debug("some debug message");
		} finally {
			System.setOut(original);
		}
		assertEquals("", buffer.toString());
	}

}
