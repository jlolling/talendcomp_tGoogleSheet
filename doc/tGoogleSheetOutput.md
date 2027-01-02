# tGoogleSheetOutput

Applies to tGoogleSheetOutput 7.0 (Talend 8 / Talaxie, Java 17). Palette: *Cloud/Google*. Reading: [tGoogleSheetInput](tGoogleSheetInput.md).

## Contents

- [How it works](#how-it-works)
- [Installation and authentication](#installation-and-authentication)
- [Basic settings](#basic-settings)
- [Advanced settings](#advanced-settings)
- [Schema and values](#schema-and-values)
- [Return values](#return-values)
- [Scenarios](#scenarios)
- [Known limitations](#known-limitations)
- [Troubleshooting](#troubleshooting)
- [Changes in 7.0](#changes-in-70)

## How it works

The component writes the rows of its input flow into one sheet (tab) of a Google spreadsheet.

1. In the begin part it logs in and, with *Create new document*, creates a new spreadsheet.
2. In the main part it only collects the rows in memory.
3. In the end part it writes all rows with one request, as set in *Write mode*:
   - **Write at start row** (default): the rows are written from *Start writing data at row* and *Start writing with column* on and overwrite the cells there. If the sheet does not exist, it is created; if it has too few rows or columns, rows/columns are added.
   - **Remove all rows of the sheet, then write**: the same after emptying the sheet.
   - **Append rows after the last row with data**: Google searches the last row with values in the written columns and inserts the rows after it.
4. Afterwards it deletes, if set, all rows after the last written row.

Rows and columns are counted as in the Google Sheets user interface: row 1 is the first row, column 1 is column A. The component needs an input flow (exactly one); without rows nothing is written.

## Installation and authentication

Copy the folder `tGoogleSheetOutput` into the user component folder of the Studio. Authentication, the Google API console and the credentials file are the same as in [tGoogleSheetInput, Authentication](tGoogleSheetInput.md#authentication). A service account can only write into spreadsheets that are shared with it as editor; it cannot create new spreadsheets (a service account has no Google Drive storage), so use *Create new document* only with an OAuth client. With a service account the component stops with a message that says so.

## Basic settings

| Input | Meaning |
|---|---|
| Java code (…) | A Java expression: strings in quotes (`"Sheet1"`), numbers without (`2`), context variables (`context.sheet`) |
| Check box | on/off |
| List | Choice of fixed values |
| Table | One line per schema column |

| Setting (UI label) | Internal name | Input | Required | Default | Description |
|---|---|---|---|---|---|
| Application Name | `APPLICATION_NAME` | Java code (String) | | `jobName` | Name sent to Google with the requests. |
| Credentials file (json: service account key or OAuth client) | `CLIENT_SECRET_FILE` | Java code (String, file path) | yes | `"/path/to/credentials.json"` | JSON key of a service account or JSON file of an OAuth client of the type *Desktop app*; the kind is detected from the content, see [Authentication](tGoogleSheetInput.md#authentication). |
| User email (name of the stored token) | `USER_ACCOUNT_EMAIL` | Java code (String) | | `""` | Only for an OAuth client, ignored for a service account: name under which the approved token is stored in the token directory; use the email of the Google user to see which token belongs to which account. It does not choose the account: that is the login in the browser at the first run. Another value means another approval in the browser. Empty: `user`. |
| Schema | `SCHEMA` | Schema | yes | – | Columns to write, in this order from the start column on. |
| The way how Google Sheets interprets the input values | `VALUE_INPUT_OPTION` | List | yes | RAW | `RAW`: the values are stored as they are (a String `"42"` stays text, `"=A1"` stays text). `USER_ENTERED`: as if typed in the user interface (texts become numbers, dates or formulas). |
| Create new document | `CREATE_NEW_FILE` | Check box | | off | Creates a new spreadsheet with the *Title* on every run. Only with an OAuth client: a service account cannot create spreadsheets. |
| Title | `FILE_TITLE` | Java code (String) | yes | `"New Google Sheet"` | Only with *Create new document*. Titles are not unique: every run creates another file with the same title. |
| File ID or URL of the spreadsheet | `FILE_ID` | Java code (String) | yes | – | Only without *Create new document*: the spreadsheet to write into: the ID (the part between `/d/` and `/edit` of its URL, e.g. `"1AbC2dEfG3hIjK4lMnO5pQrS6tUvW7xYz8_-0123abc"`) or the URL itself (`"https://docs.google.com/spreadsheets/d/<ID>/edit?gid=0"`, also `https://drive.google.com/open?id=<ID>`): a value with `/` or `?` is taken as URL and the ID is extracted. The ID can also come from tGoogleDrive. |
| Sheet name | `SHEET_NAME` | Java code (String) | yes | `"Sheet1"` | Tab to write into; created if missing. |
| Write mode | `WRITE_MODE` | List | yes | Write at start row | Only without *Create new document* (a new document is empty and is written from the start row on). `WRITE`: *Write at start row (overwrite cells)*. `CLEAR_AND_WRITE`: *Remove all rows of the sheet, then write*: the values of row 1 are cleared and all other rows are deleted, then it is written from the start row on. `APPEND`: *Append rows after the last row with data*: Google searches the last row with values in the written columns (from the start column on) and inserts the rows after it; *Start writing data at row*, *Delete rows after last written row* and the header are then not used. |
| Start writing data at row (starts with 1) | `START_ROW_INDEX` | Java code (Integer) | yes | `1` | Only if *Write mode* is not *Append* (or with *Create new document*): first row written, with a header the header row. |
| Start writing with column ("A" or number, 1 = A) | `START_COLUMN_INDEX` | Java code (String or Integer) | yes | `"A"` | First column written: letter (`"C"`) or number (`3`); 1 = A. Also used for *Append rows*. |
| Delete rows after last written row | `DELETE_ROWS_AFTER_LAST_WRITTEN_ROW` | Check box | | on | Only if *Write mode* is not *Append* (or with *Create new document*): deletes all rows of the sheet after the last written row (all columns, also those left of the start column). |
| Add header as first row | `ADD_HEADER_ROW` | Check box | | off | Only if *Write mode* is not *Append* (or with *Create new document*): writes a header row before the data. |
| Column config | `COLUMN_CONFIG` | Table | | – | Only with header: column `HEADER` (Java String) per schema column; empty: the schema column name. |
| Die on Error | `DIE_ON_ERROR` | Check box | | on | Off: the error text is put into `ERROR_MESSAGE`, the stack trace is printed and the job continues. If creating the document fails, nothing is written; if the write request fails, the rows after it are not deleted. |

## Advanced settings

| Setting (UI label) | Internal name | Input | Default | Description |
|---|---|---|---|---|
| Max retries in case of errors | `MAX_ATTEMPTS` | Java code (Integer) | `5` | As in [tGoogleSheetInput](tGoogleSheetInput.md#advanced-settings). |
| Timeout in s | `TIMEOUT_IN_SEC` | Java code (Integer) | `120` | Connect and read timeout of every request in seconds; 0 means no timeout. Empty keeps 120. A timeout is not retried. |

## Schema and values

| Talend type | Written as |
|---|---|
| String | Text (with `USER_ENTERED` interpreted by Google). |
| Numbers, Boolean | Number or TRUE/FALSE. |
| Date | Text formatted with the *Date Pattern* of the schema column, without pattern `yyyy-MM-dd HH:mm:ss`; with `USER_ENTERED` Google usually recognizes it as date. |
| `null` | Empty cell (an existing value in that cell is removed). |

## Return values

| Name | Type | Access | Description |
|---|---|---|---|
| `NB_LINE` | Integer | `((Integer) globalMap.get("tGoogleSheetOutput_1_NB_LINE"))` | Number of data rows written (without the header row). |
| `LAST_ROW_INDEX` | Integer | `((Integer) globalMap.get("tGoogleSheetOutput_1_LAST_ROW_INDEX"))` | Last written row of the sheet (starts with 1). Without input rows: start row - 1. |
| `FILE_ID` | String | `((String) globalMap.get("tGoogleSheetOutput_1_FILE_ID"))` | ID of the spreadsheet (extracted, if a URL was set), also of a newly created one. |
| `ERROR_MESSAGE` | String | `((String) globalMap.get("tGoogleSheetOutput_1_ERROR_MESSAGE"))` | Error text if *Die on Error* is off. |

## Scenarios

**Replace the content of a sheet with a header:** *Create new document* off, *File ID or URL of the spreadsheet*, *Start writing data at row* `1`, *Add header as first row* on, *Delete rows after last written row* on. Old rows after the new data disappear.

![tGoogleSheetOutput demo job](tGoogleSheetOutput_demo_job.png)

**Add rows to a list:** *Write mode* *Append rows after the last row with data*. The rows are inserted after the last row with values in the written columns.

**Find the File ID with tGoogleDrive:** list function with a filter on the title; titles are not unique in Google Drive.

![tGoogleDrive scenario](tGoogleSheetOutput_drive_scenario.png)

## Known limitations

- All rows are held in memory and written with one request; Google limits a spreadsheet to 10 million cells.
- *Delete rows after last written row* deletes whole rows, also cells left or right of the written columns.
- Google does not allow to delete all rows of a sheet; an empty result (no rows written from row 1 on) clears row 1 and deletes the rest.
- The header row is always written at the start row; when appending no header is written.
- The button next to *Credentials file* opens a save dialog, not an open dialog: Talend Studio does this for every file setting of a component whose name contains "Output" (on macOS existing files are greyed out). Type or paste the path, choose the folder in the dialog and type the file name, or use a context variable.

## Troubleshooting

| Message | Cause |
|---|---|
| `Create new document failed: A service account cannot create spreadsheets: it has no Google Drive storage …` | *Create new document* with a service account. Google answers only `403 The caller does not have permission`; the Drive API names the reason (`storageQuotaExceeded`: "Service Accounts do not have storage quota"). Create the spreadsheet in Google Drive, share it with the service account as editor, switch off *Create new document* and set its ID or URL in *File ID or URL of the spreadsheet*, or use an OAuth client. |
| `Create new document failed: … The caller does not have permission` (OAuth client) | The user may not create files in Google Drive, or the Sheets API is not allowed for the OAuth client. |
| `Execute write request failed: No access to the spreadsheet …` | See [tGoogleSheetInput, Troubleshooting](tGoogleSheetInput.md#troubleshooting): the spreadsheet is not shared with the account as Editor. |
| `Column numbers start with 1 (1 = A), since version 7.0` | The start column `0`; until 6.x numbers started with 0. |
| `Invalid start row: 0. Rows start with 1` | *Start writing data at row* below 1. |
| `File ID is not set: …` | *File ID or URL* is empty. |
| `File ID: cannot find the ID in the URL: …` | The URL has no `/d/<ID>` or `id=<ID>` part. |
| Values appear as text (left aligned) | `RAW` with String columns: use numeric schema types or `USER_ENTERED`. |

## Changes in 7.0

- **Column numbers start with 1** (1 = A, before 0 = A); letters are unchanged. Jobs with a number as start column must add 1.
- **`NB_LINE` counts only the data rows** (before: with the header row).
- *Create new document* is off by default (before: on). This applies only to newly placed components; existing jobs keep their setting.
- **Write mode**: the check boxes *Remove all rows in this sheet before writing* (`CLEAR_SHEET_VALUES`) and *Append rows* (`APPEND_ROWS`) were replaced by the list *Write mode* (`WRITE_MODE`). Jobs that used *Append rows* must choose *Append rows after the last row with data* again; all other jobs write at the start row as before (*Remove all rows…* had no effect until 6.x).
- Fixed: removing all rows before writing had no effect; appending wrote after the end of the grid (gap of empty rows) instead of after the last row with data; a start row after the end of the grid wrote the rows twice; a single schema column failed; without input rows the old first row stayed; with *Die on Error* off the error of the delete step replaced the error of the write request; deleting rows was not retried; quota errors (HTTP 429) were not retried; a failed *Create new document* with *Die on Error* off was followed by further errors.
- *Create new document* with a service account stops with a clear message instead of Google's `The caller does not have permission`.
- New advanced setting *Timeout in s* (before always 120 s). The OAuth setting *Client-ID or user email* is now labelled *User email (name of the stored token)*, its meaning is unchanged.
- *File ID or URL of the spreadsheet* also takes the URL of the spreadsheet.
- A spreadsheet without access stops with a message that names the account and what to do, instead of Google's `The caller does not have permission`.
- *Write mode* is hidden and has no effect with *Create new document*.
- **One credentials file**: the settings *Authentication Method*, *Key File* and *Service Account Email* were removed; *Credentials file* (the former *Client Secret File*, `CLIENT_SECRET_FILE`) takes the JSON key of a service account or the JSON file of an OAuth client, the kind is detected from the content. Jobs with an OAuth client keep working unchanged; jobs with a service account need a JSON key in *Credentials file*.
