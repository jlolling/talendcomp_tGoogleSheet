package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import de.jlo.talendcomp.javajet.mock.FakeMetadataColumn;
import de.jlo.talendcomp.javajet.mock.FakeMetadataTable;
import de.jlo.talendcomp.javajet.mock.FakeNode;

/**
 * tGoogleSheetInput: generated job code against the fake Sheets API
 */
public class TestGoogleSheetInputGenerated extends GeneratedJobTestBase {

	private final Map<String, Object> globalMap = new HashMap<>();

	private FakeSheetsTransport.FakeSheet sheet(Object[]... rows) {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeSheetsTransport.fill(s, 1, "A", rows);
		return s;
	}

	private static FakeMetadataTable schema() {
		return new FakeMetadataTable("s")
				.addColumn("name", "id_String", true)
				.addColumn("count", "id_Integer", true)
				.addColumn("price", "id_Double", true);
	}

	private static final Object[][] DATA = {
		{"name", "count", "price"},
		{"a", 1, 1.5},
		{"b", 2, 2.25},
		{"c", 3, null}
	};

	private FakeNode node(FakeMetadataTable schema) {
		FakeNode node = createNode("tGoogleSheetInput", schema);
		node.setParam("FILE_ID", "\"ss1\"");
		return node;
	}

	private List<Object[]> run(FakeNode node, FakeMetadataTable schema) throws Exception {
		return inputJob(node, schema).apply(null, globalMap);
	}

	@Test
	public void testFileIdAsUrl() throws Exception {
		FakeSheetsTransport.FakeSheet s = google.createSpreadsheet("ss1", "Test").sheet("Sheet1");
		FakeSheetsTransport.fill(s, 1, "A", new Object[] {"name", "count"}, new Object[] {"a", 1});
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("name", "id_String", true).addColumn("count", "id_Integer", true);
		FakeNode node = createNode("tGoogleSheetInput", schema);
		node.setParam("FILE_ID", "\"https://docs.google.com/spreadsheets/d/ss1/edit?gid=0#gid=0\"");
		java.util.List<Object[]> rows = inputJob(node, schema).apply(null, globalMap);
		assertEquals(1, rows.size());
		assertEquals("ss1", globalMap.get("tGoogleSheetInput_1_FILE_ID"));
	}

	@Test
	public void testHeaderNamesInRow1() throws Exception {
		sheet(DATA);
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		List<Object[]> rows = run(node, schema());
		assertEquals(3, rows.size());
		assertArrayEquals(new Object[] {"a", 1, 1.5}, rows.get(0));
		assertArrayEquals(new Object[] {"c", 3, null}, rows.get(2));
		assertEquals(3, globalMap.get("tGoogleSheetInput_1_NB_LINE"));
		assertEquals("ss1", globalMap.get("tGoogleSheetInput_1_FILE_ID"));
	}

	@Test
	public void testHeaderNamesOtherOrderAndAlternativeName() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s")
				.addColumn("price", "id_Double", true)
				.addColumn("article", "id_String", true);
		FakeNode node = node(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setSchemaTableValue("FIELD_CONFIG", "article", "COLUMN_HEADER_NAME", "\"NAME\""); // case is ignored
		List<Object[]> rows = run(node, schema);
		assertArrayEquals(new Object[] {1.5, "a"}, rows.get(0));
		assertArrayEquals(new Object[] {2.25, "b"}, rows.get(1));
	}

	@Test
	public void testHeaderLimit() throws Exception {
		sheet(DATA);
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setParam("LIMIT", "2");
		List<Object[]> rows = run(node, schema());
		assertEquals(2, rows.size());
		assertArrayEquals(new Object[] {"b", 2, 2.25}, rows.get(1));
	}

	@Test
	public void testSchemaOrderWithoutColumnConfig() throws Exception {
		sheet(DATA);
		FakeNode node = node(schema());
		node.setParam("CONFIG_COLUMN_POS", "false");
		node.setParam("START_ROW_INDEX", "2");
		List<Object[]> rows = run(node, schema());
		assertEquals(3, rows.size());
		assertArrayEquals(new Object[] {"b", 2, 2.25}, rows.get(1));
	}

	@Test
	public void testStartColumnWithoutColumnConfig() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s")
				.addColumn("count", "id_Integer", true)
				.addColumn("price", "id_Double", true);
		FakeNode node = node(schema);
		node.setParam("CONFIG_COLUMN_POS", "false");
		node.setParam("START_ROW_INDEX", "3");
		node.setParam("START_COLUMN_INDEX", "\"B\"");
		List<Object[]> rows = run(node, schema);
		assertEquals(2, rows.size());
		assertArrayEquals(new Object[] {2, 2.25}, rows.get(0));
	}

	@Test
	public void testColumnIndexOrName() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s")
				.addColumn("price", "id_Double", true)
				.addColumn("name", "id_String", true);
		FakeNode node = node(schema);
		node.setParam("CONFIG_COLUMN_POS_BY_HEADER", "false");
		node.setParam("START_ROW_INDEX", "2");
		node.setSchemaTableValue("FIELD_CONFIG", "price", "COLUMN_INDEX", "\"C\"");
		node.setSchemaTableValue("FIELD_CONFIG", "name", "COLUMN_INDEX", "1"); // 1 = A
		List<Object[]> rows = run(node, schema);
		assertArrayEquals(new Object[] {1.5, "a"}, rows.get(0));
		assertArrayEquals(new Object[] {null, "c"}, rows.get(2));
	}

	@Test
	public void testStopAtEmptyRow() throws Exception {
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a", 1, 1.5}, new Object[] {}, new Object[] {"b", 2, 2.25});
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		List<Object[]> rows = run(node, schema());
		assertEquals(1, rows.size());
	}

	@Test
	public void testSkipEmptyRows() throws Exception {
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a", 1, 1.5}, new Object[] {}, new Object[] {"b", 2, 2.25});
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setParam("STOP_AT_EMPTY_ROW", "false");
		node.setParam("SKIP_EMPTY_ROW", "true");
		List<Object[]> rows = run(node, schema());
		assertEquals(2, rows.size());
		assertArrayEquals(new Object[] {"b", 2, 2.25}, rows.get(1));
	}

	@Test
	public void testKeepLastValue() throws Exception {
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a", 1, 1.5}, new Object[] {null, 2, 2.25});
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setSchemaTableValue("FIELD_CONFIG", "name", "KEEP_LAST", "true");
		List<Object[]> rows = run(node, schema());
		assertArrayEquals(new Object[] {"a", 2, 2.25}, rows.get(1));
	}

	@Test
	public void testNotNullableColumnFails() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s")
				.addColumn("name", "id_String", true)
				.addColumn("price", "id_Double", false);
		FakeNode node = node(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		RuntimeException e = org.junit.Assert.assertThrows(RuntimeException.class, () -> run(node, schema));
		assertTrue(e.getMessage(), e.getMessage().contains("Read column price in row number=4 failed:Null value detected in the not nullable column"));
		assertTrue(String.valueOf(globalMap.get("tGoogleSheetInput_1_ERROR_MESSAGE")).contains("Null value detected"));
	}

	@Test
	public void testIgnoreError() throws Exception {
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a", "many", 1.5});
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		node.setSchemaTableValue("FIELD_CONFIG", "count", "IGNORE_ERROR", "true");
		List<Object[]> rows = run(node, schema());
		assertArrayEquals(new Object[] {"a", null, 1.5}, rows.get(0));
	}

	@Test
	public void testTextWhichIsNoNumberFails() throws Exception {
		// TypeUtil of tCamundaDMN 1.7: no silently wrong number any more
		sheet(new Object[] {"name", "count", "price"}, new Object[] {"a", "12abc", 1.5});
		FakeNode node = node(schema());
		node.setParam("START_ROW_INDEX", "1"); // header row
		RuntimeException e = org.junit.Assert.assertThrows(RuntimeException.class, () -> run(node, schema()));
		assertTrue(e.getMessage(), e.getMessage().contains("Cannot convert: \"12abc\" into a number"));
	}

	@Test
	public void testDataTypes() throws Exception {
		// with UNFORMATTED_VALUE numbers and booleans come as JSON values, dates as formatted text
		sheet(new Object[] {"s", "i", "l", "bd", "f", "sh", "b", "d"},
				new Object[] {1234567.5, 7, 12345678901L, 0.1, 2.5, 3, true, "2024-12-25 10:30"});
		FakeMetadataTable schema = new FakeMetadataTable("s")
				.addColumn("s", "id_String", true)
				.addColumn("i", "id_Integer", true)
				.addColumn("l", "id_Long", true)
				.addColumn("bd", "id_BigDecimal", true)
				.addColumn("f", "id_Float", true)
				.addColumn("sh", "id_Short", true)
				.addColumn("b", "id_Boolean", true)
				.addColumn(new FakeMetadataColumn("d", "id_Date").nullable(true).pattern("\"yyyy-MM-dd HH:mm\""));
		FakeNode node = node(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		List<Object[]> rows = run(node, schema);
		Object[] r = rows.get(0);
		assertEquals("1234567.5", r[0]); // plain, no grouping
		assertEquals(7, r[1]);
		assertEquals(12345678901L, r[2]);
		assertEquals(new BigDecimal("0.1"), r[3]);
		assertEquals(2.5f, r[4]);
		assertEquals((short) 3, r[5]);
		assertEquals(Boolean.TRUE, r[6]);
		assertEquals(new SimpleDateFormat("yyyy-MM-dd HH:mm").parse("2024-12-25 10:30"), r[7]);
	}

	@Test
	public void testNumberOutOfRangeFails() throws Exception {
		sheet(new Object[] {"i"}, new Object[] {3000000000L});
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("i", "id_Integer", true);
		FakeNode node = node(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		RuntimeException e = org.junit.Assert.assertThrows(RuntimeException.class, () -> run(node, schema));
		assertTrue(e.getMessage(), e.getMessage().contains("out of range"));
	}

	@Test
	public void testMissingHeaderFails() throws Exception {
		sheet(DATA);
		FakeMetadataTable schema = new FakeMetadataTable("s").addColumn("unknown", "id_String", true);
		FakeNode node = node(schema);
		node.setParam("START_ROW_INDEX", "1"); // header row
		RuntimeException e = org.junit.Assert.assertThrows(RuntimeException.class, () -> run(node, schema));
		assertTrue(e.getMessage(), e.getMessage().contains("Column with name: unknown does not exists in header"));
	}

	@Test
	public void testUnknownSpreadsheetFails() throws Exception {
		sheet(DATA);
		FakeNode node = node(schema());
		node.setParam("FILE_ID", "\"other\"");
		node.setParam("START_ROW_INDEX", "1"); // header row
		org.junit.Assert.assertThrows(RuntimeException.class, () -> run(node, schema()));
		assertTrue(String.valueOf(globalMap.get("tGoogleSheetInput_1_ERROR_MESSAGE")).contains("404"));
	}

	@Test
	public void testEmptySheetWithoutColumnConfig() throws Exception {
		sheet();
		FakeNode node = node(schema());
		node.setParam("CONFIG_COLUMN_POS", "false");
		assertEquals(0, run(node, schema()).size());
		assertEquals(0, globalMap.get("tGoogleSheetInput_1_NB_LINE"));
	}

	@Test
	public void testOtherSheetName() throws Exception {
		FakeSheetsTransport.FakeSpreadsheet ss = google.createSpreadsheet("ss1", "Test");
		FakeSheetsTransport.fill(google.addSheet(ss, "Data 2024"), 1, "A", DATA);
		FakeNode node = node(schema());
		node.setParam("SHEET_NAME", "\"Data 2024\"");
		node.setParam("START_ROW_INDEX", "1"); // header row
		assertEquals(3, run(node, schema()).size());
		assertNull(globalMap.get("tGoogleSheetInput_1_ERROR_MESSAGE"));
	}

}
