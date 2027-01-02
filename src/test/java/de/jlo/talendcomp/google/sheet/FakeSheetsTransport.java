package de.jlo.talendcomp.google.sheet;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * In-memory replacement of the Google Sheets API v4 for the requests the components send:
 * get and create spreadsheets, batchUpdate (addSheet, deleteDimension, appendDimension), values get, values batchUpdate,
 * values append and values clear.
 * It follows the documented behaviour of the API: rows come back without trailing empty cells, empty rows at the end are left out,
 * values outside the grid cannot be written with an update, append with INSERT_ROWS adds rows to the grid,
 * a sheet cannot lose all its rows.
 * Use it with {@link GoogleSheet#setTestTransport(com.google.api.client.http.HttpTransport)}.
 */
public class FakeSheetsTransport extends MockHttpTransport {

	private static final Pattern CELL = Pattern.compile("^\\$?([A-Za-z]*)\\$?([0-9]*)$");
	private final Map<String, FakeSpreadsheet> spreadsheets = new LinkedHashMap<>();
	private final List<String> requestLog = new ArrayList<>();
	private int nextId = 1;

	public static class FakeSheet {
		public int sheetId;
		public String title;
		public int rowCount = 1000;
		public int columnCount = 26;
		/** cells, row by row, null means empty */
		public final List<List<JsonElement>> rows = new ArrayList<>();

		JsonElement get(int row, int col) {
			if (row < rows.size() && col < rows.get(row).size()) {
				return rows.get(row).get(col);
			}
			return null;
		}

		void set(int row, int col, JsonElement value) {
			while (rows.size() <= row) {
				rows.add(new ArrayList<>());
			}
			List<JsonElement> r = rows.get(row);
			while (r.size() <= col) {
				r.add(null);
			}
			r.set(col, value);
		}

		/** @return cell values of a row as Java objects, empty cells at the end left out */
		public List<Object> row(int rowIndex1) {
			List<Object> result = new ArrayList<>();
			int last = -1;
			for (int c = 0; c < columnCount; c++) {
				if (isEmpty(get(rowIndex1 - 1, c)) == false) {
					last = c;
				}
			}
			for (int c = 0; c <= last; c++) {
				JsonElement e = get(rowIndex1 - 1, c);
				if (isEmpty(e)) {
					result.add(null);
				} else if (e.getAsJsonPrimitive().isNumber()) {
					result.add(e.getAsBigDecimal());
				} else if (e.getAsJsonPrimitive().isBoolean()) {
					result.add(e.getAsBoolean());
				} else {
					result.add(e.getAsString());
				}
			}
			return result;
		}

		/** @return number of the last row with a value, 0 if the sheet is empty */
		public int lastDataRow() {
			for (int r = Math.min(rows.size(), rowCount) - 1; r >= 0; r--) {
				for (JsonElement e : rows.get(r)) {
					if (isEmpty(e) == false) {
						return r + 1;
					}
				}
			}
			return 0;
		}
	}

	public static class FakeSpreadsheet {
		public String id;
		public String title;
		public final List<FakeSheet> sheets = new ArrayList<>();

		public FakeSheet sheet(String title) {
			for (FakeSheet s : sheets) {
				if (s.title.equals(title)) {
					return s;
				}
			}
			return null;
		}
	}

	static class ApiError extends Exception {
		private static final long serialVersionUID = 1L;
		final int code;
		ApiError(int code, String message) {
			super(message);
			this.code = code;
		}
	}

	private static boolean isEmpty(JsonElement e) {
		return e == null || e.isJsonNull() || (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() && e.getAsString().isEmpty());
	}

	/** Creates a spreadsheet with one sheet "Sheet1" (1000 rows, 26 columns) */
	public FakeSpreadsheet createSpreadsheet(String id, String title) {
		FakeSpreadsheet ss = new FakeSpreadsheet();
		ss.id = id != null ? id : "created-" + (nextId++);
		ss.title = title;
		addSheet(ss, "Sheet1");
		spreadsheets.put(ss.id, ss);
		return ss;
	}

	public FakeSheet addSheet(FakeSpreadsheet ss, String title) {
		FakeSheet s = new FakeSheet();
		s.sheetId = ss.sheets.size() == 0 ? 0 : 1000 + ss.sheets.size();
		s.title = title;
		ss.sheets.add(s);
		return s;
	}

	/** Fills a sheet, the values are written like a user types them (numbers, booleans, texts) */
	public static void fill(FakeSheet sheet, int firstRow1, String firstColumn, Object[]... rows) {
		int c0 = CellUtil.convertColStringToIndex(firstColumn);
		for (int r = 0; r < rows.length; r++) {
			for (int c = 0; c < rows[r].length; c++) {
				Object v = rows[r][c];
				JsonElement e;
				if (v == null) {
					e = null;
				} else if (v instanceof Number) {
					e = new JsonPrimitive(new BigDecimal(v.toString()));
				} else if (v instanceof Boolean) {
					e = new JsonPrimitive((Boolean) v);
				} else {
					e = new JsonPrimitive(v.toString());
				}
				sheet.set(firstRow1 - 1 + r, c0 + c, e);
			}
		}
	}

	public FakeSpreadsheet getSpreadsheet(String id) {
		return spreadsheets.get(id);
	}

	public List<FakeSpreadsheet> getSpreadsheets() {
		return new ArrayList<>(spreadsheets.values());
	}

	private int quotaErrorsToSend = 0;
	private boolean denyCreateSpreadsheet = false;
	private boolean denyAccess = false;

	/**
	 * Every request to an existing spreadsheet fails with 403, as if it is not shared with the account.
	 */
	public void denyAccess() {
		denyAccess = true;
	}

	/**
	 * Creating a spreadsheet fails with 403 as for a service account (it has no Drive storage).
	 */
	public void denyCreateSpreadsheet() {
		denyCreateSpreadsheet = true;
	}

	/**
	 * The next requests fail with 429 RESOURCE_EXHAUSTED, as the Sheets API v4 sends it: without an error list.
	 */
	public void failNextRequestsWithQuotaError(int count) {
		quotaErrorsToSend = count;
	}

	/** @return method and decoded path of every request, e.g. "POST /v4/spreadsheets/x/values:batchUpdate" */
	public List<String> getRequestLog() {
		return requestLog;
	}

	@Override
	public LowLevelHttpRequest buildRequest(String method, String url) throws IOException {
		return new MockLowLevelHttpRequest(url) {
			@Override
			public LowLevelHttpResponse execute() throws IOException {
				MockLowLevelHttpResponse response = new MockLowLevelHttpResponse();
				response.setContentType("application/json; charset=UTF-8");
				if (quotaErrorsToSend > 0) {
					quotaErrorsToSend--;
					requestLog.add("429");
					response.setStatusCode(429);
					response.setReasonPhrase("Too Many Requests");
					response.setContent("{\"error\":{\"code\":429,\"message\":\"Quota exceeded for quota metric 'Read requests'\",\"status\":\"RESOURCE_EXHAUSTED\"}}");
					return response;
				}
				try {
					JsonElement result = handle(method, url, getContentAsString());
					response.setStatusCode(200);
					response.setContent(new Gson().toJson(result));
				} catch (ApiError e) {
					JsonObject err = new JsonObject();
					err.addProperty("code", e.code);
					err.addProperty("message", e.getMessage());
					JsonArray errors = new JsonArray();
					JsonObject ei = new JsonObject();
					ei.addProperty("message", e.getMessage());
					ei.addProperty("reason", e.code == 404 ? "notFound" : e.code == 403 ? "forbidden" : "badRequest");
					errors.add(ei);
					err.add("errors", errors);
					err.addProperty("status", e.code == 404 ? "NOT_FOUND" : e.code == 403 ? "PERMISSION_DENIED" : "INVALID_ARGUMENT");
					JsonObject body = new JsonObject();
					body.add("error", err);
					response.setStatusCode(e.code);
					response.setReasonPhrase(e.code == 404 ? "Not Found" : e.code == 403 ? "Forbidden" : "Bad Request");
					response.setContent(new Gson().toJson(body));
				}
				return response;
			}
		};
	}

	private JsonElement handle(String method, String url, String body) throws ApiError {
		String path = url.replaceFirst("^https?://[^/]+", "");
		String query = "";
		int q = path.indexOf('?');
		if (q >= 0) {
			query = path.substring(q + 1);
			path = path.substring(0, q);
		}
		path = URLDecoder.decode(path.replace("+", "%2B"), StandardCharsets.UTF_8);
		Map<String, String> params = new LinkedHashMap<>();
		for (String p : query.split("&")) {
			int e = p.indexOf('=');
			if (e > 0) {
				params.put(p.substring(0, e), URLDecoder.decode(p.substring(e + 1), StandardCharsets.UTF_8));
			}
		}
		requestLog.add(method + " " + path);
		JsonObject json = body == null || body.isEmpty() ? new JsonObject() : JsonParser.parseString(body).getAsJsonObject();
		if (denyAccess && path.startsWith("/v4/spreadsheets/")) {
			throw new ApiError(403, "The caller does not have permission");
		}
		if (path.equals("/v4/spreadsheets") && method.equals("POST")) {
			if (denyCreateSpreadsheet) {
				throw new ApiError(403, "The caller does not have permission");
			}
			String title = json.has("properties") ? json.getAsJsonObject("properties").get("title").getAsString() : "Untitled spreadsheet";
			return spreadsheetJson(createSpreadsheet(null, title));
		}
		Matcher m = Pattern.compile("^/v4/spreadsheets/([^/:]+)(.*)$").matcher(path);
		if (m.matches() == false) {
			throw new ApiError(404, "Unknown path: " + path);
		}
		FakeSpreadsheet ss = spreadsheets.get(m.group(1));
		if (ss == null) {
			throw new ApiError(404, "Requested entity was not found.");
		}
		String rest = m.group(2);
		if (rest.isEmpty() && method.equals("GET")) {
			return spreadsheetJson(ss);
		} else if (rest.equals(":batchUpdate") && method.equals("POST")) {
			return batchUpdate(ss, json);
		} else if (rest.equals("/values:batchUpdate") && method.equals("POST")) {
			return valuesBatchUpdate(ss, json);
		} else if (rest.startsWith("/values/") && rest.endsWith(":clear") && method.equals("POST")) {
			return clear(ss, rest.substring(8, rest.length() - 6));
		} else if (rest.startsWith("/values/") && rest.endsWith(":append") && method.equals("POST")) {
			return append(ss, rest.substring(8, rest.length() - 7), json, params);
		} else if (rest.startsWith("/values/") && method.equals("GET")) {
			return getValues(ss, rest.substring(8));
		}
		throw new ApiError(404, "Unknown request: " + method + " " + path);
	}

	private static JsonObject spreadsheetJson(FakeSpreadsheet ss) {
		JsonObject o = new JsonObject();
		o.addProperty("spreadsheetId", ss.id);
		JsonObject props = new JsonObject();
		props.addProperty("title", ss.title);
		o.add("properties", props);
		JsonArray sheets = new JsonArray();
		int index = 0;
		for (FakeSheet s : ss.sheets) {
			JsonObject sp = new JsonObject();
			sp.addProperty("sheetId", s.sheetId);
			sp.addProperty("title", s.title);
			sp.addProperty("index", index++);
			sp.addProperty("sheetType", "GRID");
			JsonObject grid = new JsonObject();
			grid.addProperty("rowCount", s.rowCount);
			grid.addProperty("columnCount", s.columnCount);
			sp.add("gridProperties", grid);
			JsonObject sheet = new JsonObject();
			sheet.add("properties", sp);
			sheets.add(sheet);
		}
		o.add("sheets", sheets);
		return o;
	}

	/** A range, all indexes 0-based and inclusive */
	static class Range {
		FakeSheet sheet;
		int firstRow, lastRow, firstCol, lastCol;
		String a1() {
			return quote(sheet.title) + "!" + CellUtil.convertNumToColString(firstCol) + (firstRow + 1) + ":" + CellUtil.convertNumToColString(lastCol) + (lastRow + 1);
		}
	}

	private static String quote(String title) {
		return title.matches("[A-Za-z0-9_]+") ? title : "'" + title.replace("'", "''") + "'";
	}

	Range parseRange(FakeSpreadsheet ss, String a1) throws ApiError {
		Range r = new Range();
		String ref = a1;
		int p = a1.lastIndexOf('!');
		if (p >= 0) {
			String title = a1.substring(0, p);
			if (title.startsWith("'") && title.endsWith("'")) {
				title = title.substring(1, title.length() - 1).replace("''", "'");
			}
			r.sheet = ss.sheet(title);
			ref = a1.substring(p + 1);
		} else {
			r.sheet = ss.sheet(a1);
			if (r.sheet != null) {
				ref = "";
			} else {
				r.sheet = ss.sheets.get(0);
			}
		}
		if (r.sheet == null) {
			throw new ApiError(400, "Unable to parse range: " + a1);
		}
		String[] parts = ref.isEmpty() ? new String[0] : ref.split(":");
		r.firstRow = 0;
		r.firstCol = 0;
		r.lastRow = r.sheet.rowCount - 1;
		r.lastCol = r.sheet.columnCount - 1;
		if (parts.length > 2) {
			throw new ApiError(400, "Unable to parse range: " + a1);
		}
		if (parts.length >= 1) {
			Matcher m = CELL.matcher(parts[0]);
			if (m.matches() == false || (m.group(1).isEmpty() && m.group(2).isEmpty())) {
				throw new ApiError(400, "Unable to parse range: " + a1);
			}
			if (m.group(1).isEmpty() == false) {
				r.firstCol = CellUtil.convertColStringToIndex(m.group(1));
			}
			if (m.group(2).isEmpty() == false) {
				r.firstRow = Integer.parseInt(m.group(2)) - 1;
				if (r.firstRow < 0) {
					throw new ApiError(400, "Unable to parse range: " + a1);
				}
			}
			if (parts.length == 1) {
				// a single cell
				if (m.group(1).isEmpty() == false) {
					r.lastCol = r.firstCol;
				}
				if (m.group(2).isEmpty() == false) {
					r.lastRow = r.firstRow;
				}
			}
		}
		if (parts.length == 2) {
			Matcher m = CELL.matcher(parts[1]);
			if (m.matches() == false) {
				throw new ApiError(400, "Unable to parse range: " + a1);
			}
			if (m.group(1).isEmpty() == false) {
				r.lastCol = CellUtil.convertColStringToIndex(m.group(1));
			}
			if (m.group(2).isEmpty() == false) {
				r.lastRow = Integer.parseInt(m.group(2)) - 1;
			}
		}
		return r;
	}

	private JsonElement getValues(FakeSpreadsheet ss, String a1) throws ApiError {
		Range r = parseRange(ss, a1);
		if (r.firstRow >= r.sheet.rowCount || r.firstCol >= r.sheet.columnCount) {
			throw new ApiError(400, "Range (" + a1 + ") exceeds grid limits. Max rows: " + r.sheet.rowCount + ", max columns: " + r.sheet.columnCount);
		}
		r.lastRow = Math.min(r.lastRow, r.sheet.rowCount - 1);
		r.lastCol = Math.min(r.lastCol, r.sheet.columnCount - 1);
		JsonArray values = new JsonArray();
		int lastNonEmptyRow = -1;
		List<JsonArray> rows = new ArrayList<>();
		for (int row = r.firstRow; row <= r.lastRow; row++) {
			JsonArray cells = new JsonArray();
			int lastCell = -1;
			for (int col = r.firstCol; col <= r.lastCol; col++) {
				if (isEmpty(r.sheet.get(row, col)) == false) {
					lastCell = col;
				}
			}
			for (int col = r.firstCol; col <= lastCell; col++) {
				JsonElement e = r.sheet.get(row, col);
				cells.add(isEmpty(e) ? new JsonPrimitive("") : e);
			}
			if (lastCell >= 0) {
				lastNonEmptyRow = rows.size();
			}
			rows.add(cells);
		}
		for (int i = 0; i <= lastNonEmptyRow; i++) {
			values.add(rows.get(i));
		}
		JsonObject o = new JsonObject();
		o.addProperty("range", r.a1());
		o.addProperty("majorDimension", "ROWS");
		if (values.size() > 0) {
			o.add("values", values);
		}
		return o;
	}

	private static JsonElement input(JsonElement e, String valueInputOption) {
		if (e == null || e.isJsonNull()) {
			return null;
		}
		if ("USER_ENTERED".equals(valueInputOption) && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
			String s = e.getAsString();
			if (s.matches("[+-]?\\d+(\\.\\d+)?")) {
				return new JsonPrimitive(new BigDecimal(s));
			} else if (s.equalsIgnoreCase("true") || s.equalsIgnoreCase("false")) {
				return new JsonPrimitive(Boolean.parseBoolean(s));
			}
		}
		return e;
	}

	/** writes the values into the range, the range must be within the grid */
	private JsonObject write(Range r, JsonArray values, String valueInputOption, String a1) throws ApiError {
		int countRows = values.size();
		int maxCols = 0;
		for (JsonElement row : values) {
			maxCols = Math.max(maxCols, row.getAsJsonArray().size());
		}
		if (countRows > r.lastRow - r.firstRow + 1 || maxCols > r.lastCol - r.firstCol + 1) {
			throw new ApiError(400, "Requested writing within range [" + a1 + "], but tried writing to row [" + (r.firstRow + countRows) + "]");
		}
		if (r.firstRow + countRows > r.sheet.rowCount || r.firstCol + maxCols > r.sheet.columnCount) {
			throw new ApiError(400, "Range (" + a1 + ") exceeds grid limits. Max rows: " + r.sheet.rowCount + ", max columns: " + r.sheet.columnCount);
		}
		for (int i = 0; i < countRows; i++) {
			JsonArray row = values.get(i).getAsJsonArray();
			for (int c = 0; c < row.size(); c++) {
				r.sheet.set(r.firstRow + i, r.firstCol + c, input(row.get(c), valueInputOption));
			}
		}
		Range written = new Range();
		written.sheet = r.sheet;
		written.firstRow = r.firstRow;
		written.firstCol = r.firstCol;
		written.lastRow = r.firstRow + Math.max(countRows, 1) - 1;
		written.lastCol = r.firstCol + Math.max(maxCols, 1) - 1;
		JsonObject o = new JsonObject();
		o.addProperty("updatedRange", written.a1());
		o.addProperty("updatedRows", countRows);
		o.addProperty("updatedColumns", maxCols);
		return o;
	}

	private JsonElement valuesBatchUpdate(FakeSpreadsheet ss, JsonObject json) throws ApiError {
		String option = json.has("valueInputOption") ? json.get("valueInputOption").getAsString() : null;
		if (option == null || "INPUT_VALUE_OPTION_UNSPECIFIED".equals(option)) {
			throw new ApiError(400, "Invalid valueInputOption: INPUT_VALUE_OPTION_UNSPECIFIED");
		}
		JsonArray responses = new JsonArray();
		int total = 0;
		for (JsonElement d : json.getAsJsonArray("data")) {
			JsonObject data = d.getAsJsonObject();
			String a1 = data.get("range").getAsString();
			JsonArray values = data.has("values") ? data.getAsJsonArray("values") : new JsonArray();
			JsonObject resp = write(parseRange(ss, a1), values, option, a1);
			total += resp.get("updatedRows").getAsInt();
			responses.add(resp);
		}
		JsonObject o = new JsonObject();
		o.addProperty("spreadsheetId", ss.id);
		o.addProperty("totalUpdatedRows", total);
		o.add("responses", responses);
		return o;
	}

	/**
	 * The range is searched for a table (the rows with values), the values go into the rows after it.
	 * INSERT_ROWS inserts new rows for them, so the grid grows.
	 */
	private JsonElement append(FakeSpreadsheet ss, String a1, JsonObject json, Map<String, String> params) throws ApiError {
		String option = params.get("valueInputOption");
		if (option == null || "INPUT_VALUE_OPTION_UNSPECIFIED".equals(option)) {
			throw new ApiError(400, "Invalid valueInputOption: INPUT_VALUE_OPTION_UNSPECIFIED");
		}
		Range r = parseRange(ss, a1);
		JsonArray values = json.has("values") ? json.getAsJsonArray("values") : new JsonArray();
		int startRow = r.firstRow;
		for (int row = Math.min(r.lastRow, r.sheet.rowCount - 1); row >= r.firstRow; row--) {
			boolean hasValue = false;
			for (int col = r.firstCol; col <= Math.min(r.lastCol, r.sheet.columnCount - 1); col++) {
				if (isEmpty(r.sheet.get(row, col)) == false) {
					hasValue = true;
				}
			}
			if (hasValue) {
				startRow = row + 1;
				break;
			}
		}
		int countRows = values.size();
		if ("INSERT_ROWS".equals(params.get("insertDataOption"))) {
			// the rows from startRow on move down
			if (startRow < r.sheet.rows.size()) {
				for (int i = 0; i < countRows; i++) {
					r.sheet.rows.add(startRow, new ArrayList<>());
				}
			}
			r.sheet.rowCount = Math.max(r.sheet.rowCount, startRow) + countRows;
		}
		Range target = new Range();
		target.sheet = r.sheet;
		target.firstRow = startRow;
		target.firstCol = r.firstCol;
		target.lastRow = startRow + Math.max(countRows, 1) - 1;
		target.lastCol = r.sheet.columnCount - 1;
		JsonObject updates = write(target, values, option, a1);
		JsonObject o = new JsonObject();
		o.addProperty("spreadsheetId", ss.id);
		o.addProperty("tableRange", r.a1());
		o.add("updates", updates);
		return o;
	}

	private JsonElement clear(FakeSpreadsheet ss, String a1) throws ApiError {
		Range r = parseRange(ss, a1);
		for (int row = r.firstRow; row <= Math.min(r.lastRow, r.sheet.rows.size() - 1); row++) {
			List<JsonElement> cells = r.sheet.rows.get(row);
			for (int col = r.firstCol; col <= Math.min(r.lastCol, cells.size() - 1); col++) {
				cells.set(col, null);
			}
		}
		JsonObject o = new JsonObject();
		o.addProperty("spreadsheetId", ss.id);
		o.addProperty("clearedRange", r.a1());
		return o;
	}

	private FakeSheet sheetById(FakeSpreadsheet ss, int sheetId) throws ApiError {
		for (FakeSheet x : ss.sheets) {
			if (x.sheetId == sheetId) {
				return x;
			}
		}
		throw new ApiError(400, "No grid with id: " + sheetId);
	}

	private JsonElement batchUpdate(FakeSpreadsheet ss, JsonObject json) throws ApiError {
		JsonArray replies = new JsonArray();
		for (JsonElement e : json.getAsJsonArray("requests")) {
			JsonObject req = e.getAsJsonObject();
			if (req.has("addSheet")) {
				JsonObject props = req.getAsJsonObject("addSheet").getAsJsonObject("properties");
				String title = props.get("title").getAsString();
				if (ss.sheet(title) != null) {
					throw new ApiError(400, "Invalid requests[0].addSheet: A sheet with the name \"" + title + "\" already exists. Please enter another name.");
				}
				FakeSheet s = addSheet(ss, title);
				if (props.has("gridProperties")) {
					JsonObject grid = props.getAsJsonObject("gridProperties");
					if (grid.has("rowCount")) {
						s.rowCount = grid.get("rowCount").getAsInt();
					}
					if (grid.has("columnCount")) {
						s.columnCount = grid.get("columnCount").getAsInt();
					}
				}
				replies.add(new JsonObject());
			} else if (req.has("appendDimension")) {
				JsonObject ad = req.getAsJsonObject("appendDimension");
				FakeSheet s = sheetById(ss, ad.get("sheetId").getAsInt());
				int length = ad.get("length").getAsInt();
				if ("ROWS".equals(ad.get("dimension").getAsString())) {
					s.rowCount += length;
				} else {
					s.columnCount += length;
				}
				replies.add(new JsonObject());
			} else if (req.has("deleteDimension")) {
				JsonObject range = req.getAsJsonObject("deleteDimension").getAsJsonObject("range");
				int sheetId = range.get("sheetId").getAsInt();
				FakeSheet s = null;
				for (FakeSheet x : ss.sheets) {
					if (x.sheetId == sheetId) {
						s = x;
					}
				}
				if (s == null) {
					throw new ApiError(400, "No grid with id: " + sheetId);
				}
				if ("ROWS".equals(range.get("dimension").getAsString()) == false) {
					throw new ApiError(400, "The fake only supports ROWS");
				}
				int start = range.has("startIndex") && range.get("startIndex") != JsonNull.INSTANCE ? range.get("startIndex").getAsInt() : 0;
				int end = range.has("endIndex") && range.get("endIndex") != JsonNull.INSTANCE ? range.get("endIndex").getAsInt() : s.rowCount;
				end = Math.min(end, s.rowCount);
				if (start >= end) {
					throw new ApiError(400, "Invalid requests[0].deleteDimension: The range is empty");
				}
				if (start == 0 && end >= s.rowCount) {
					throw new ApiError(400, "Invalid requests[0].deleteDimension: You can't delete all the rows in the sheet.");
				}
				for (int i = Math.min(end, s.rows.size()) - 1; i >= start; i--) {
					s.rows.remove(i);
				}
				s.rowCount -= (end - start);
				replies.add(new JsonObject());
			} else {
				throw new ApiError(400, "The fake does not support: " + req.keySet());
			}
		}
		JsonObject o = new JsonObject();
		o.addProperty("spreadsheetId", ss.id);
		o.add("replies", replies);
		return o;
	}

}
