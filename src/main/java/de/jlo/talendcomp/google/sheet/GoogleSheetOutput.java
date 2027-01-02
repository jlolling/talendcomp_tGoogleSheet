package de.jlo.talendcomp.google.sheet;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.Sheets.Spreadsheets.BatchUpdate;
import com.google.api.services.sheets.v4.model.AddSheetRequest;
import com.google.api.services.sheets.v4.model.AppendDimensionRequest;
import com.google.api.services.sheets.v4.model.AppendValuesResponse;
import com.google.api.services.sheets.v4.model.BatchUpdateSpreadsheetRequest;
import com.google.api.services.sheets.v4.model.BatchUpdateValuesRequest;
import com.google.api.services.sheets.v4.model.BatchUpdateValuesResponse;
import com.google.api.services.sheets.v4.model.ClearValuesRequest;
import com.google.api.services.sheets.v4.model.DeleteDimensionRequest;
import com.google.api.services.sheets.v4.model.DimensionRange;
import com.google.api.services.sheets.v4.model.Request;
import com.google.api.services.sheets.v4.model.Sheet;
import com.google.api.services.sheets.v4.model.SheetProperties;
import com.google.api.services.sheets.v4.model.Spreadsheet;
import com.google.api.services.sheets.v4.model.SpreadsheetProperties;
import com.google.api.services.sheets.v4.model.UpdateValuesResponse;
import com.google.api.services.sheets.v4.model.ValueRange;

public class GoogleSheetOutput extends GoogleSheet {

	private static final String VALUE_INPUT_OPTION_RAW = "RAW";
	private static final String INSERT_DATA_OPTION_INSERT_ROWS = "INSERT_ROWS";
	private int countRows = 0;
	private String range = null;
	private int startRowIndex = 1;
	private int lastRowIndex = 0;
	private String startColumnName = "A";
	private int maxRowWith = -1;
	private String documentTitle = null;
	private ValueRange valueRange = null;
	private Integer countUpdatedRows = 0;
	private String updatedRange = null;
	private static String DEFAULT_DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";
	private List<Object> row = new ArrayList<Object>();
	private SimpleDateFormat dateFormat = new SimpleDateFormat();
	private String valueInputOption = VALUE_INPUT_OPTION_RAW;
	private Sheet currentSheet = null;
	static final String SERVICE_ACCOUNT_CANNOT_CREATE = "A service account cannot create spreadsheets: it has no Google Drive storage "
			+ "(Google answers 403 The caller does not have permission). Create the spreadsheet in Google Drive, share it with the service account as editor "
			+ "and switch off Create new document and set the File ID, or use the JSON file of an OAuth client (Desktop app) as credentials file.";

	public GoogleSheetOutput() throws Exception {
		super();
	}

	public void createSheetDocument() throws Exception {
		if (documentTitle == null || documentTitle.trim().isEmpty()) {
			throw new IllegalStateException("Title of the new Google Sheet is needed!");
		}
		Spreadsheet requestBody = new Spreadsheet();
		SpreadsheetProperties properties = new SpreadsheetProperties();
		properties.setTitle(documentTitle);
		requestBody.setProperties(properties);
		Sheets.Spreadsheets.Create request = getService().spreadsheets().create(requestBody);
		Spreadsheet spreadSheet;
		try {
			spreadSheet = (Spreadsheet) execute(request);
		} catch (com.google.api.client.googleapis.json.GoogleJsonResponseException e) {
			if (e.getStatusCode() == 403 && isUseServiceAccount()) {
				// Google answers only "The caller does not have permission", the Drive API tells the reason: storageQuotaExceeded
				throw new Exception(SERVICE_ACCOUNT_CANNOT_CREATE, e);
			}
			throw e;
		}
		setSpreadsheetId(spreadSheet.getSpreadsheetId());
		valueRange = null;
	}

	public void reset() {
		countRows = 0;
		lastRowIndex = 0;
		range = null;
	}

	private ValueRange getValueRange() {
		if (valueRange == null) {
			valueRange = new ValueRange();
			valueRange.setValues(new ArrayList<List<Object>>());
			valueRange.setMajorDimension("ROWS");
		}
		return valueRange;
	}

	public void addRow() {
		getValueRange().getValues().add(row);
		countRows++;
		checkForMaxRowWith(row.size() - 1);
		row = new ArrayList<Object>();
	}

	public void addValue(Object value, String option) {
		if (value == null) {
			row.add("");
		} else if (value instanceof Date) {
			if (option != null && option.trim().isEmpty() == false) {
				dateFormat.applyPattern(option);
			} else {
				dateFormat.applyPattern(DEFAULT_DATE_FORMAT);
			}
			row.add(dateFormat.format((Date) value));
		} else {
			row.add(value);
		}
	}

	private void checkForMaxRowWith(int columnIndex) {
		if (maxRowWith < columnIndex) {
			maxRowWith = columnIndex;
		}
	}

	private Sheet findSheet() throws Exception {
		for (Sheet sheet : listSheets()) {
			if (getSheetName().equals(sheet.getProperties().getTitle())) {
				return sheet;
			}
		}
		return null;
	}

	/**
	 * Reads the properties of the sheet, creates it if it does not exist.
	 * Afterwards getLastRowIndex() returns the number of rows of the grid.
	 */
	public void initializeSheet() throws Exception {
		if (getSheetName() == null) {
			throw new IllegalStateException("Sheet name must be set!");
		}
		currentSheet = findSheet();
		if (currentSheet == null) {
			SheetProperties sheetProperties = new SheetProperties();
			sheetProperties.setTitle(getSheetName());
			sheetProperties.setSheetType("GRID");
			AddSheetRequest addSheetRequest = new AddSheetRequest();
			addSheetRequest.setProperties(sheetProperties);
			executeBatchUpdate(new Request().setAddSheet(addSheetRequest));
			currentSheet = findSheet();
		}
		if (currentSheet == null) {
			throw new Exception("Sheet name: " + getSheetName() + " could not be found and also not be created!");
		}
		lastRowIndex = CellUtil.getLastSheetRowIndex(currentSheet);
		debug("Sheet " + getSheetName() + " has " + lastRowIndex + " rows and " + CellUtil.getLastSheetColumnIndex(currentSheet) + " columns");
	}

	private void executeBatchUpdate(Request request) throws Exception {
		BatchUpdateSpreadsheetRequest bur = new BatchUpdateSpreadsheetRequest();
		List<Request> requests = new ArrayList<Request>();
		requests.add(request);
		bur.setRequests(requests);
		BatchUpdate batchUpdate = getService().spreadsheets().batchUpdate(getSpreadsheetId(), bur);
		execute(batchUpdate);
	}

	private void executeClearValues() throws Exception {
		Sheets.Spreadsheets.Values.Clear clear = getService().spreadsheets().values().clear(
				getSpreadsheetId(),
				CellUtil.quoteSheetName(getSheetName()),
				new ClearValuesRequest());
		execute(clear);
	}

	/**
	 * Removes all rows of the sheet: the values of the first row are cleared because Google does not allow to delete all rows,
	 * all other rows are deleted.
	 */
	public void clearSheet() throws Exception {
		initializeSheet();
		debug("Remove all rows of the sheet " + getSheetName());
		executeClearValues();
		int gridRows = CellUtil.getLastSheetRowIndex(currentSheet);
		if (gridRows > 1) {
			executeDeleteRows(2, gridRows);
		}
		initializeSheet(); // to refresh the current sheet info
	}

	/**
	 * Adds rows and columns at the end of the grid if the range would exceed it.
	 * Without it an update outside the grid fails.
	 */
	private void ensureGridSize(int lastRowIndex, int lastColumnIndex) throws Exception {
		int gridRows = CellUtil.getLastSheetRowIndex(currentSheet);
		int gridColumns = CellUtil.getLastSheetColumnIndex(currentSheet);
		boolean changed = false;
		if (lastRowIndex > gridRows) {
			debug("Add " + (lastRowIndex - gridRows) + " rows to the sheet");
			executeBatchUpdate(new Request().setAppendDimension(new AppendDimensionRequest()
					.setSheetId(currentSheet.getProperties().getSheetId())
					.setDimension("ROWS")
					.setLength(lastRowIndex - gridRows)));
			changed = true;
		}
		if (lastColumnIndex + 1 > gridColumns) {
			debug("Add " + (lastColumnIndex + 1 - gridColumns) + " columns to the sheet");
			executeBatchUpdate(new Request().setAppendDimension(new AppendDimensionRequest()
					.setSheetId(currentSheet.getProperties().getSheetId())
					.setDimension("COLUMNS")
					.setLength(lastColumnIndex + 1 - gridColumns)));
			changed = true;
		}
		if (changed) {
			initializeSheet();
		}
	}

	/**
	 * Writes the collected rows from the start row and start column on, the sheet grid grows if needed.
	 * Afterwards getLastRowIndex() returns the last written row (start row - 1 if there was nothing to write).
	 */
	public void executeUpdate() throws Exception {
		if (getSheetName() == null) {
			throw new IllegalStateException("Sheet name must be set!");
		}
		if (startColumnName == null) {
			throw new IllegalStateException("Start column name must be set!");
		}
		initializeSheet();
		if (countRows == 0) {
			debug("Nothing to write");
			countUpdatedRows = 0;
			updatedRange = null;
			lastRowIndex = startRowIndex - 1;
			return;
		}
		int expectedLastRowIndex = startRowIndex + countRows - 1;
		int endColumnIndex = CellUtil.convertColStringToIndex(startColumnName) + Math.max(maxRowWith, 0);
		ensureGridSize(expectedLastRowIndex, endColumnIndex);
		range = CellUtil.buildRange(getSheetName(), startColumnName, endColumnIndex, startRowIndex, expectedLastRowIndex);
		BatchUpdateValuesRequest buvr = new BatchUpdateValuesRequest();
		buvr.setValueInputOption(valueInputOption);
		List<ValueRange> lv = new ArrayList<>();
		// finally set the data range
		getValueRange().setRange(range);
		lv.add(getValueRange());
		buvr.setData(lv);
		Sheets.Spreadsheets.Values.BatchUpdate request = getService().spreadsheets().values().batchUpdate(
				getSpreadsheetId(),
				buvr);
		request.setPrettyPrint(false);
		BatchUpdateValuesResponse response = (BatchUpdateValuesResponse) execute(request);
		countUpdatedRows = response.getTotalUpdatedRows();
		List<UpdateValuesResponse> luvr = response.getResponses();
		if (luvr != null && luvr.size() > 0) {
			updatedRange = response.getResponses().get(0).getUpdatedRange();
			lastRowIndex = CellUtil.getLastRowIndex(updatedRange);
		} else {
			lastRowIndex = expectedLastRowIndex;
		}
	}

	/**
	 * Appends the collected rows after the last row with values in the columns from the start column on.
	 * Google searches the table in these columns and inserts new rows after it.
	 */
	public void executeAppend() throws Exception {
		if (getSheetName() == null) {
			throw new IllegalStateException("Sheet name must be set!");
		}
		if (startColumnName == null) {
			throw new IllegalStateException("Start column name must be set!");
		}
		initializeSheet(); // update sheet metadata
		if (countRows == 0) {
			debug("Nothing to append");
			countUpdatedRows = 0;
			updatedRange = null;
			return;
		}
		int endColumnIndex = CellUtil.convertColStringToIndex(startColumnName) + Math.max(maxRowWith, 0);
		// all rows of the columns, so Google finds the last row of the existing data
		range = CellUtil.buildRange(getSheetName(), startColumnName, endColumnIndex, 1, null);
		Sheets.Spreadsheets.Values.Append request = getService().spreadsheets().values().append(
				getSpreadsheetId(),
				range,
				getValueRange().setRange(range));
		request.setPrettyPrint(false);
		request.setValueInputOption(valueInputOption);
		request.setInsertDataOption(INSERT_DATA_OPTION_INSERT_ROWS);
		AppendValuesResponse response = (AppendValuesResponse) execute(request);
		UpdateValuesResponse ur = response.getUpdates();
		if (ur != null) {
			countUpdatedRows = ur.getUpdatedRows();
			updatedRange = ur.getUpdatedRange();
			lastRowIndex = CellUtil.getLastRowIndex(updatedRange);
		} else {
			countUpdatedRows = 0;
			updatedRange = null;
		}
	}

	/**
	 * Deletes all rows after the last written row, so the sheet ends with the written data.
	 * If nothing was written from row 1 on, the values of the first row are cleared because Google does not allow to delete all rows.
	 */
	public void executeDeleteRowsAfterLastWrittenRow() throws Exception {
		if (currentSheet == null) {
			throw new IllegalStateException("No current sheet available!");
		}
		int lastWrittenRowIndex = lastRowIndex;
		initializeSheet(); // the grid may have changed
		int lastSheetRowIndex = CellUtil.getLastSheetRowIndex(currentSheet);
		int startRowIndexForDelete = lastWrittenRowIndex + 1;
		if (startRowIndexForDelete <= lastSheetRowIndex) {
			if (startRowIndexForDelete == 1) {
				executeClearValues();
				if (lastSheetRowIndex > 1) {
					executeDeleteRows(2, lastSheetRowIndex);
				}
			} else {
				executeDeleteRows(startRowIndexForDelete, lastSheetRowIndex);
			}
			initializeSheet(); // to refresh the current sheet info
		}
		lastRowIndex = lastWrittenRowIndex;
	}

	/**
	 * Deletes rows
	 * @param startRowIndex first row to delete, starts with 1
	 * @param endRowIndex last row to delete (inclusive), starts with 1, null means up to the end of the sheet
	 */
	public void executeDeleteRows(Integer startRowIndex, Integer endRowIndex) throws Exception {
		if (currentSheet == null) {
			initializeSheet();
		}
		debug("Delete rows from " + startRowIndex + " to " + (endRowIndex != null ? endRowIndex : "end"));
		executeBatchUpdate(new Request().setDeleteDimension(
				new DeleteDimensionRequest()
					.setRange(new DimensionRange()
						.setSheetId(currentSheet.getProperties().getSheetId())
						.setDimension("ROWS")
						.setStartIndex(startRowIndex != null ? startRowIndex - 1 : 0) // 0-based, inclusive
						.setEndIndex(endRowIndex))) // 0-based, exclusive: the same as the 1-based last row
		);
	}

	public String getDocumentTitle() {
		return documentTitle;
	}

	public void setDocumentTitle(String documentTitle) {
		if (documentTitle != null && documentTitle.trim().isEmpty() == false) {
			this.documentTitle = documentTitle;
		}
	}

	public int getCountUpdatedRows() {
		if (countUpdatedRows != null) {
			return countUpdatedRows;
		} else {
			return 0;
		}
	}

	public int getCountWrittenRows() {
		return countRows;
	}

	public String getUpdatedRange() {
		return updatedRange;
	}

	public void setStartRowIndex(Integer startRowIndex) {
		if (startRowIndex != null) {
			if (startRowIndex < 1) {
				throw new IllegalArgumentException("Invalid start row: " + startRowIndex + ". Rows start with 1");
			}
			this.startRowIndex = startRowIndex;
		}
	}

	/**
	 * @param startColumn column name (A, B...) or number starting with 1 (1 = A)
	 */
	public void setStartColumnName(String startColumn) {
		if (CellUtil.isEmpty(startColumn) == false) {
			this.startColumnName = CellUtil.convertNumToColString(CellUtil.toColumnIndex(startColumn));
		}
	}

	/**
	 * @param startColumnNumber column number starting with 1 (1 = A)
	 */
	public void setStartColumnName(Integer startColumnNumber) {
		if (startColumnNumber != null) {
			this.startColumnName = CellUtil.convertNumToColString(CellUtil.toColumnIndex(startColumnNumber));
		}
	}

	public String getValueInputOption() {
		return valueInputOption;
	}

	public void setValueInputOption(String valueInputOption) {
		if (valueInputOption != null && valueInputOption.trim().isEmpty() == false) {
			if ("INPUT_VALUE_OPTION_UNSPECIFIED".equals(valueInputOption) || "RAW".equals(valueInputOption) || "USER_ENTERED".equals(valueInputOption)) {
				this.valueInputOption = valueInputOption;
			} else {
				throw new IllegalArgumentException("Invalid value for valueInputOption: " + valueInputOption + ". Only: INPUT_VALUE_OPTION_UNSPECIFIED or RAW or USER_ENTERED allowed");
			}
		}
	}

	/**
	 * @return the last written row (starts with 1), after initializeSheet() the number of rows of the grid
	 */
	public int getLastRowIndex() {
		return lastRowIndex;
	}

}
