package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TestFileIdFromUrl {

	private static final String ID = "1AbC2dEfG3hIjK4lMnO5pQrS6tUvW7xYz8_-0123abc";

	@Test
	public void testPlainId() {
		assertEquals(ID, GoogleSheet.extractSpreadsheetId(" " + ID + " "));
	}

	@Test
	public void testEditUrl() {
		assertEquals(ID, GoogleSheet.extractSpreadsheetId("https://docs.google.com/spreadsheets/d/" + ID + "/edit?gid=0#gid=0"));
	}

	@Test
	public void testUrlWithoutEditAndWithUserPath() {
		assertEquals(ID, GoogleSheet.extractSpreadsheetId("https://docs.google.com/spreadsheets/d/" + ID));
		assertEquals(ID, GoogleSheet.extractSpreadsheetId("https://docs.google.com/spreadsheets/u/1/d/" + ID + "/edit#gid=0"));
	}

	@Test
	public void testOpenIdUrl() {
		assertEquals(ID, GoogleSheet.extractSpreadsheetId("https://drive.google.com/open?id=" + ID + "&usp=sharing"));
	}

	@Test
	public void testUrlWithoutId() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> GoogleSheet.extractSpreadsheetId("https://docs.google.com/spreadsheets/"));
		assertTrue(e.getMessage(), e.getMessage().startsWith("File ID: cannot find the ID in the URL"));
	}

}
