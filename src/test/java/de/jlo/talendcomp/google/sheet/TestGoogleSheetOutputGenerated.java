package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import de.jlo.talendcomp.javajet.mock.FakeMetadataColumn;
import de.jlo.talendcomp.javajet.mock.FakeMetadataTable;
import de.jlo.talendcomp.javajet.mock.FakeNode;

/**
 * tGoogleSheetOutput: generated job code against the fake Sheets API
 */
public class TestGoogleSheetOutputGenerated extends GeneratedJobTestBase {

	private final Map<String, Object> globalMap = new HashMap<>();
	private static final List<Object[]> TWO_ROWS = Arrays.asList(row("x", 10), row("y", 20));

	private static FakeMetadataTable schema() {
		return new FakeMetadataTable("s")
				.addColumn("name", "id_String", true)
				.addColumn("count", "id_Integer", true);
	}

	/** Spreadsheet ss1 with 4 rows in Sheet1 (grid 1000 rows) */
	private FakeSheetsTransport.FakeSheet existing() {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeSheetsTransport.fill(s, 1, "A", row("old1", 1), row("old2", 2), row("old3", 3), row("old4", 4));
		return s;
	}

	private FakeNode existingNode(FakeMetadataTable schema) {
		FakeNode node = createNode("tGoogleSheetOutput", schema);
		node.setParam("CREATE_NEW_FILE", "false");
		node.setParam("FILE_ID", "\"ss1\"");
		return node;
	}

	private void run(FakeNode node, FakeMetadataTable schema, List<Object[]> rows) throws Exception {
		outputJob(node, schema).apply(rows, globalMap);
	}

	private static List<Object> values(Object... values) {
		return Arrays.asList(values);
	}

	/** since 7.0 the default is off: a service account cannot create spreadsheets */
	@Test
	public void testDefaultWritesIntoGivenFile() throws Exception {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("FILE_ID", "\"ss1\"");
		run(node, schema(), TWO_ROWS);
		assertEquals(1, google.getSpreadsheets().size()); // nothing created
		assertEquals(values("x", new BigDecimal(10)), s.row(1));
	}

	@Test
	public void testEmptyFileIdFailsWithHint() throws Exception {
		FakeNode node = createNode("tGoogleSheetOutput", schema()); // no File ID
		Exception e = org.junit.Assert.assertThrows(Exception.class, () -> run(node, schema(), TWO_ROWS));
		Throwable t = e;
		while (t.getCause() != null && (t.getMessage() == null || t.getMessage().startsWith("File ID") == false)) {
			t = t.getCause();
		}
		assertTrue(String.valueOf(t.getMessage()), t.getMessage().startsWith("File ID is not set"));
	}

	@Test
	public void testFileIdAsUrl() throws Exception {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("FILE_ID", "\"https://docs.google.com/spreadsheets/d/ss1/edit?gid=0#gid=0\"");
		run(node, schema(), TWO_ROWS);
		assertEquals(values("x", new BigDecimal(10)), s.row(1));
		assertEquals("ss1", globalMap.get("tGoogleSheetOutput_1_FILE_ID")); // the extracted ID
	}

	/** The write mode is hidden with Create new document: the new sheet is written from the start row on, with header */
	@Test
	public void testCreateNewDocumentIgnoresHiddenAppend() throws Exception {
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("CREATE_NEW_FILE", "true");
		node.setParam("WRITE_MODE", "APPEND"); // hidden, stored value of an older setting
		node.setParam("START_ROW_INDEX", "2");
		node.setParam("ADD_HEADER_ROW", "true");
		run(node, schema(), TWO_ROWS);
		FakeSheetsTransport.FakeSheet s = google.getSpreadsheets().get(0).sheet("Sheet1");
		assertEquals(values("name", "count"), s.row(2));
		assertEquals(values("x", new BigDecimal(10)), s.row(3));
		assertEquals(4, s.rowCount); // rows after the last written row deleted
	}

	@Test
	public void testClearAndWriteFromStartRow() throws Exception {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeSheetsTransport.fill(s, 1, "A", new Object[] {"old", 1}, new Object[] {"old", 2}, new Object[] {"old", 3});
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("FILE_ID", "\"ss1\"");
		node.setParam("WRITE_MODE", "CLEAR_AND_WRITE");
		node.setParam("START_ROW_INDEX", "2");
		run(node, schema(), TWO_ROWS);
		assertEquals(values(), s.row(1)); // cleared
		assertEquals(values("x", new BigDecimal(10)), s.row(2));
		assertEquals(3, s.lastDataRow());
	}

	@Test
	public void testCreateNewDocument() throws Exception {
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("CREATE_NEW_FILE", "true");
		node.setParam("FILE_TITLE", "\"Report\"");
		run(node, schema(), TWO_ROWS);
		assertEquals(1, google.getSpreadsheets().size());
		FakeSheetsTransport.FakeSpreadsheet ss = google.getSpreadsheets().get(0);
		assertEquals("Report", ss.title);
		FakeSheetsTransport.FakeSheet s = ss.sheet("Sheet1");
		assertEquals(values("x", new BigDecimal(10)), s.row(1));
		assertEquals(values("y", new BigDecimal(20)), s.row(2));
		assertEquals(2, s.rowCount); // delete rows after last written row is on by default
		assertEquals(ss.id, globalMap.get("tGoogleSheetOutput_1_FILE_ID"));
		assertEquals(2, globalMap.get("tGoogleSheetOutput_1_NB_LINE"));
		assertEquals(2, globalMap.get("tGoogleSheetOutput_1_LAST_ROW_INDEX"));
	}

	/** Google answers a service account only "The caller does not have permission", the component tells why */
	@Test
	public void testCreateNewDocumentWithServiceAccountFailsWithHint() throws Exception {
		google.denyCreateSpreadsheet();
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("CLIENT_SECRET_FILE", "\"" + TestCredentialFile.writeTemp("{\"type\":\"service_account\"}") + "\"");
		node.setParam("CREATE_NEW_FILE", "true");
		Exception e = org.junit.Assert.assertThrows(Exception.class, () -> run(node, schema(), TWO_ROWS));
		assertTrue(e.getMessage(), e.getMessage().startsWith("A service account cannot create spreadsheets"));
		assertTrue(e.getCause().getMessage().contains("The caller does not have permission"));
	}

	@Test
	public void testCreateNewDocumentWithClientIdKeepsGoogleMessage() throws Exception {
		google.denyCreateSpreadsheet();
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("CLIENT_SECRET_FILE", "\"" + TestCredentialFile.writeTemp("{\"installed\":{\"client_id\":\"x\"}}") + "\"");
		node.setParam("CREATE_NEW_FILE", "true");
		Exception e = org.junit.Assert.assertThrows(Exception.class, () -> run(node, schema(), TWO_ROWS));
		assertTrue(e.getMessage(), e.getMessage().contains("The caller does not have permission"));
	}

	/** Without Die on error the error of the create request stays in ERROR_MESSAGE, nothing is written */
	@Test
	public void testCreateFailsWithoutDieOnErrorKeepsMessage() throws Exception {
		google.denyCreateSpreadsheet();
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("CREATE_NEW_FILE", "true");
		node.setParam("DIE_ON_ERROR", "false");
		run(node, schema(), TWO_ROWS); // no exception
		String message = (String) globalMap.get("tGoogleSheetOutput_1_ERROR_MESSAGE");
		assertTrue(message, message.startsWith("Create new document failed: A service account cannot create spreadsheets"));
		assertEquals(0, google.getSpreadsheets().size());
	}

	@Test
	public void testHeaderRow() throws Exception {
		FakeNode node = createNode("tGoogleSheetOutput", schema());
		node.setParam("CREATE_NEW_FILE", "true");
		node.setParam("ADD_HEADER_ROW", "true");
		node.setSchemaTableValue("COLUMN_CONFIG", "count", "HEADER", "\"Count\"");
		run(node, schema(), TWO_ROWS);
		FakeSheetsTransport.FakeSheet s = google.getSpreadsheets().get(0).sheet("Sheet1");
		assertEquals(values("name", "Count"), s.row(1));
		assertEquals(values("x", new BigDecimal(10)), s.row(2));
		assertEquals(2, globalMap.get("tGoogleSheetOutput_1_NB_LINE")); // only the data rows
		assertEquals(3, globalMap.get("tGoogleSheetOutput_1_LAST_ROW_INDEX"));
	}

	@Test
	public void testOverwriteAndDeleteRowsAfter() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		run(existingNode(schema()), schema(), TWO_ROWS);
		assertEquals(values("x", new BigDecimal(10)), s.row(1));
		assertEquals(2, s.lastDataRow());
		assertEquals(2, s.rowCount);
	}

	@Test
	public void testOverwriteKeepRowsAfter() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		FakeNode node = existingNode(schema());
		node.setParam("DELETE_ROWS_AFTER_LAST_WRITTEN_ROW", "false");
		run(node, schema(), TWO_ROWS);
		assertEquals(values("y", new BigDecimal(20)), s.row(2));
		assertEquals(values("old3", new BigDecimal(3)), s.row(3));
		assertEquals(1000, s.rowCount);
	}

	@Test
	public void testStartRowAndColumn() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		FakeNode node = existingNode(schema());
		node.setParam("START_ROW_INDEX", "3");
		node.setParam("START_COLUMN_INDEX", "\"C\"");
		node.setParam("DELETE_ROWS_AFTER_LAST_WRITTEN_ROW", "false");
		run(node, schema(), TWO_ROWS);
		assertEquals(values("old2", new BigDecimal(2)), s.row(2));
		assertEquals(values("old3", new BigDecimal(3), "x", new BigDecimal(10)), s.row(3));
		assertEquals(values("old4", new BigDecimal(4), "y", new BigDecimal(20)), s.row(4));
		assertEquals(4, globalMap.get("tGoogleSheetOutput_1_LAST_ROW_INDEX"));
	}

	@Test
	public void testStartColumnAsIndex() throws Exception {
		FakeSheetsTransport.FakeSheet s = existing();
		FakeNode node = existingNode(schema());
		node.setParam("START_COLUMN_INDEX", "2"); // 1 = A, so B
		node.setParam("DELETE_ROWS_AFTER_LAST_WRITTEN_ROW", "false");
		run(node, schema(), TWO_ROWS);
		assertEquals(values("old1", "x", new BigDecimal(10)), s.row(1));
	}

	@Test
	public void testNewSheetInExistingDocument() throws Exception {
		existing();
		FakeNode node = existingNode(schema());
		node.setParam("SHEET_NAME", "\"Export 2024\"");
		run(node, schema(), TWO_ROWS);
		FakeSheetsTransport.FakeSpreadsheet ss = google.getSpreadsheet("ss1");
		assertEquals(2, ss.sheets.size());
		assertEquals(values("y", new BigDecimal(20)), ss.sheet("Export 2024").row(2));
		assertEquals(4, ss.sheet("Sheet1").lastDataRow());
	}

	@Test
	public void testValuesRawAndUserEntered() throws Exception {
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("text", "id_String", true);
		FakeNode node = createNode("tGoogleSheetOutput", schema);
		node.setParam("CREATE_NEW_FILE", "true");
		run(node, schema, java.util.Collections.singletonList(row("42")));
		assertEquals(values("42"), google.getSpreadsheets().get(0).sheet("Sheet1").row(1)); // RAW keeps the text
		google = new FakeSheetsTransport();
		GoogleSheet.setTestTransport(google);
		node = createNode("tGoogleSheetOutput", schema);
		node.setParam("CREATE_NEW_FILE", "true");
		node.setParam("VALUE_INPUT_OPTION", "USER_ENTERED");
		run(node, schema, java.util.Collections.singletonList(row("42")));
		assertEquals(values(new BigDecimal(42)), google.getSpreadsheets().get(0).sheet("Sheet1").row(1));
	}

	@Test
	public void testDateAndNull() throws Exception {
		FakeMetadataTable schema = new FakeMetadataTable("s")
				.addColumn("name", "id_String", true)
				.addColumn("d1", "id_Date", true)
				.addColumn(new FakeMetadataColumn("d2", "id_Date").nullable(true).pattern("\"dd.MM.yyyy\""));
		FakeNode node = createNode("tGoogleSheetOutput", schema);
		node.setParam("CREATE_NEW_FILE", "true");
		java.util.Date date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2024-12-25 10:30:00");
		run(node, schema, java.util.Collections.singletonList(row(null, date, date)));
		FakeSheetsTransport.FakeSheet s = google.getSpreadsheets().get(0).sheet("Sheet1");
		assertEquals(values(null, "2024-12-25 10:30:00", "25.12.2024"), s.row(1));
	}

	@Test
	public void testUnknownSpreadsheetFails() throws Exception {
		existing();
		FakeNode node = existingNode(schema());
		node.setParam("FILE_ID", "\"other\"");
		org.junit.Assert.assertThrows(RuntimeException.class, () -> run(node, schema(), TWO_ROWS));
		assertTrue(String.valueOf(globalMap.get("tGoogleSheetOutput_1_ERROR_MESSAGE")).startsWith("Execute write request failed: 404"));
	}

	@Test
	public void testWithoutDieOnErrorTheJobContinues() throws Exception {
		existing();
		FakeNode node = existingNode(schema());
		node.setParam("FILE_ID", "\"other\"");
		node.setParam("DIE_ON_ERROR", "false");
		run(node, schema(), TWO_ROWS); // no exception
		assertTrue(globalMap.get("tGoogleSheetOutput_1_ERROR_MESSAGE") != null);
	}

}
