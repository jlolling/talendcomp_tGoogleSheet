# tGoogleSheetInput

Applies to tGoogleSheetInput 7.0 (Talend 8 / Talaxie, Java 17). Palette: *Cloud/Google*. Writing: [tGoogleSheetOutput](tGoogleSheetOutput.md).

## Contents

- [How it works](#how-it-works)
- [Installation](#installation)
- [Authentication](#authentication)
- [Basic settings](#basic-settings)
- [Advanced settings](#advanced-settings)
- [Schema and data types](#schema-and-data-types)
- [Return values](#return-values)
- [Scenario](#scenario)
- [Known limitations](#known-limitations)
- [Troubleshooting](#troubleshooting)
- [Changes in 7.0](#changes-in-70)

## How it works

The component reads one sheet (tab) of a Google spreadsheet with one request to the Google Sheets API v4 and delivers one flow row per sheet row.

1. In the begin part it logs in (service account or OAuth client, detected from the credentials file), reads the range from the start row to the end of the sheet (or to start row + limit) and, with header names, the header row.
2. Google delivers numbers and booleans unformatted (`UNFORMATTED_VALUE`) and dates as the formatted text of the cell (`FORMATTED_STRING`); the component converts them into the types of the schema.
3. Google leaves out empty cells at the end of a row and empty rows at the end of the sheet; missing cells are `null`.
4. Rows and columns are counted as in the Google Sheets user interface: row 1 is the first row, column 1 is column A.

The output is a main flow (exactly one). `ITERATE` input is allowed.

## Installation

Copy the folder `tGoogleSheetInput` (from the release zip or `target/components` after `mvn clean install`) into the user component folder of the Studio and restart the Studio or reload the components. The Google Sheets API must be enabled in the Google Cloud project of the credentials.

## Authentication

The component takes one JSON file, *Credentials file*, and detects from its content which of the two ways Google offers for jobs without a user interface it is:

1. **Service account** (the file has `"type": "service_account"`): a technical account without user interaction. It can only read and write spreadsheets that are shared with its email address (`...@<project>.iam.gserviceaccount.com`) and cannot create spreadsheets (it has no Google Drive storage). It needs the **JSON key** of the service account (Google Cloud console, *IAM & Admin → Service accounts → Keys → Add key → JSON*); P12 keys are no longer supported since 7.0.
2. **OAuth client for desktop apps** (the file has the section `"installed"`): access to the files of a real Google user. The first run opens a browser in which the user approves the access; close the browser afterwards so the job continues. The token is stored in a directory named after the client id next to the credentials file; keep this directory next to the file when you move the job. The client must be of the type *Desktop app* (formerly *Installed application*); a *Web application* client is refused.

Creating an OAuth client in the Google API console ([console.cloud.google.com/apis](https://console.cloud.google.com/apis/dashboard)): enable the Google Sheets API (and the Google Drive API, if you use tGoogleDrive to find files),

![Enabled APIs](google_api_console_necessary_enabled_apis.png)

create the credentials of the type OAuth client ID,

![Create credentials](google_api_console_create_oauth_client_id_1.png)

choose the application type *Desktop app*,

![Application type](google_api_console_create_oauth_client_id_2.png)
![Client created](google_api_console_create_oauth_client_id_3.png)

and download the JSON file: this is the *Credentials file*.

![Download JSON](google_api_console_create_oauth_client_id_4.png)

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
| Credentials file (json: service account key or OAuth client) | `CLIENT_SECRET_FILE` | Java code (String, file path) | yes | `"/path/to/credentials.json"` | JSON key of a service account or JSON file of an OAuth client of the type *Desktop app*; the kind is detected from the content, see [Authentication](#authentication). |
| User email (name of the stored token) | `USER_ACCOUNT_EMAIL` | Java code (String) | | `""` | Only for an OAuth client, ignored for a service account: name under which the approved token is stored in the token directory; use the email of the Google user to see which token belongs to which account. It does not choose the account: that is the login in the browser at the first run. Another value means another approval in the browser. Empty: `user`. |
| Schema | `SCHEMA` | Schema | yes | – | Columns of the output flow, see [Schema and data types](#schema-and-data-types). |
| File ID or URL of the spreadsheet | `FILE_ID` | Java code (String) | yes | – | The spreadsheet to read: the ID (the part between `/d/` and `/edit` of its URL, e.g. `"1AbC2dEfG3hIjK4lMnO5pQrS6tUvW7xYz8_-0123abc"`) or the URL itself (`"https://docs.google.com/spreadsheets/d/<ID>/edit?gid=0"`, also `https://drive.google.com/open?id=<ID>`): a value with `/` or `?` is taken as URL and the ID is extracted. The ID can also come from tGoogleDrive. |
| Sheet name | `SHEET_NAME` | Java code (String) | yes | `"Sheet1"` | Name of the tab. Names with spaces or special characters are allowed. |
| Start reading at row (1 = first row, with header names the header row) | `START_ROW_INDEX` | Java code (Integer, starts with 1) | yes | `1` | Without header names: the first data row. With *Configure column position by header names*: the row with the header names, the data start in the row after it. Empty means 1. |
| Limit reading rows | `LIMIT` | Java code (Integer) | | – | Maximum number of data rows read from the sheet (the header row does not count). Empty or 0: no limit. Skipped empty rows count for the limit. |
| Stop at empty row | `STOP_AT_EMPTY_ROW` | Check box | | on | Stops at the first row in which all read columns are empty. |
| Skip Empty Rows | `SKIP_EMPTY_ROW` | Check box | | off | Only if *Stop at empty row* is off: rows in which all read columns are empty are not delivered. Off: they are delivered with `null` values. |
| Configure column positions | `CONFIG_COLUMN_POS` | Check box | | on | On: the position of every schema column is set in *Column configuration* (or found by header name). Off: the schema columns are read one after the other from *Start reading with column* on. |
| Start reading with column ("A" or number, 1 = A) | `START_COLUMN_INDEX` | Java code (String or Integer) | yes | `"A"` | Only if *Configure column positions* is off. Column letter (`"C"`) or number (`3`, or `"3"`); 1 = A. Empty means A. |
| Configure column position by header names | `CONFIG_COLUMN_POS_BY_HEADER` | Check box | | on | Only with *Configure column positions*. On: the columns are found by their names in the header row (start row). |
| Last column with header names ("Z" or number, 1 = A) | `END_COLUMN_INDEX` | Java code (String or Integer) | yes | `"Z"` | Only with header names: the last column searched for header names and read. Columns after it are not read. |
| Column configuration | `FIELD_CONFIG` | Table | yes | – | Only with *Configure column positions*, one line per schema column, columns see below. |
| Die on Error | `DIE_ON_ERROR` | Check box | | on | On: an error stops the job. Off: the error text is put into `ERROR_MESSAGE`, the stack trace is printed and the component ends without further rows (with an error in a row: the rows before it are delivered). |

Columns of *Column configuration*:

| Column (UI) | Internal name | Description |
|---|---|---|
| Column | `SCHEMA_COLUMN` | The schema column. |
| Name in header (alternative to Index or Name) | `COLUMN_HEADER_NAME` | Only with header names: text in the header row (Java String, e.g. `"Net price"`). Empty: the name of the schema column. Compared without case and surrounding blanks; with the same name twice the first (leftmost) column wins. |
| Ignore if missing | `IGNORE_IF_MISSING` | Only with header names: if the name is not in the header row, the column is `null` instead of an error. |
| Index or Name ("A" or number, 1 = A) | `COLUMN_INDEX` | Only without header names: column letter (`"C"`) or number (`3`); 1 = A. Empty: the position in the schema (first schema column = A). |
| Keep last not null value | `KEEP_LAST` | A `null` cell takes the last not-null value of this column from a row before (for merged cells or grouped lists). |
| Ignore errors | `IGNORE_ERROR` | A value that cannot be converted (e.g. text in a numeric column) becomes `null` instead of an error. |

## Advanced settings

| Setting (UI label) | Internal name | Input | Default | Description |
|---|---|---|---|---|
| Max retries in case of errors | `MAX_ATTEMPTS` | Java code (Integer) | `5` | Number of attempts per request (including the first) for errors Google answers with HTTP 429, 500, 502, 503, 504, 405 or 403 with the reason `userRateLimitExceeded`/`quotaExceeded`. The wait time between attempts doubles from 1 s on (plus up to 0.5 s). Other errors and network timeouts are not retried. |
| Timeout in s | `TIMEOUT_IN_SEC` | Java code (Integer) | `120` | Connect and read timeout of every request in seconds; 0 means no timeout. Empty keeps 120. A timeout is not retried. |
| Language for number and date formats | `DEFAULT_LOCALE` | Java code (String) | `"en"` | Locale for parsing dates given as text (month and day names), e.g. `"de"` or `"de_DE"`. |
| Trim all Column | `TRIMALL` | Check box | off | Removes surrounding blanks of all String columns. |
| Check Column to Trim | `TRIMSELECT` | Table | – | Only if *Trim all Column* is off: String columns to trim. |

## Schema and data types

| Talend type | Conversion |
|---|---|
| String | Cell text; numbers as Google delivers them unformatted (e.g. `1.5`, `42`). |
| Integer, Long, Short, BigDecimal, Double, Float | Numeric cells directly; text is parsed (`"12"` works, `"12abc"` is an error). |
| Boolean | Checkbox cells; texts such as `true`/`false`, `1`/`0`, `yes`/`no`, `y`/`n`, `ja`/`nein`, `x` (case ignored). Any other text gives `false`, not an error. |
| Date | The formatted cell text, parsed with the *Date Pattern* of the schema column; without a pattern the component tries common formats. Month names use the locale of *Language for number and date formats*. |

A `null` value (empty or missing cell) in a column that is not nullable is an error: `Null value detected in the not nullable column with index: <n> in the row: <row>` (with *Keep last not null value* the last value is used first).

## Return values

| Name | Type | Access | Description |
|---|---|---|---|
| `NB_LINE` | Integer | `((Integer) globalMap.get("tGoogleSheetInput_1_NB_LINE"))` | Number of delivered rows (skipped empty rows do not count). |
| `FILE_ID` | String | `((String) globalMap.get("tGoogleSheetInput_1_FILE_ID"))` | ID of the read spreadsheet (extracted, if a URL was set). |
| `CURRENT_ROW_INDEX` | Integer | `((Integer) globalMap.get("tGoogleSheetInput_1_CURRENT_ROW_INDEX"))` | During the flow: the row of the sheet (starts with 1) of the current record. |
| `ERROR_MESSAGE` | String | `((String) globalMap.get("tGoogleSheetInput_1_ERROR_MESSAGE"))` | Error text if *Die on Error* is off. |

## Scenario

Read a sheet with a header row in row 1 and data from row 2 on: *Start reading at row* `1`, *Configure column positions* and *Configure column position by header names* on, in *Column configuration* the header name for every schema column whose name differs from the header text.

![tGoogleSheetInput scenario](tGoogleSheetInput_scenario.png)

The File ID can be found with tGoogleDrive (list function, filter by the mime type `"application/vnd.google-apps.spreadsheet"`); tGoogleDrive uses the same authentication settings.

![tGoogleDrive settings](google_drive_comp_settings.png)

## Known limitations

- There is no setting to reuse a client of another component; every component logs in itself.
- Header names are compared as plain texts; the library can also match them as regular expressions, but the component has no setting for it.
- The whole range is read with one request and held in memory: very large sheets need memory accordingly.
- Dates are read as the formatted text of the cell: a cell format that differs from the *Date Pattern* fails or needs *Ignore errors*.

## Troubleshooting

| Message | Cause |
|---|---|
| `No access to the spreadsheet <ID>: share it with the service account <email> …` or `… for the Google account of the OAuth login (stored token: <name>) …` | Google answered 403 *The caller does not have permission*: the spreadsheet is not shared with this account (Viewer to read, Editor to write), it was deleted, or the ID is wrong. With an OAuth client the account is the one of the login in the browser, not the token name. |
| `403 …` with another message (e.g. *Google Sheets API has not been used in project …*) | The Sheets API is not enabled in the Google Cloud project of the credentials. |
| `404 … Requested entity was not found` | Wrong File ID. |
| `File ID is not set: …` | *File ID or URL* is empty. |
| `File ID: cannot find the ID in the URL: …` | The URL has no `/d/<ID>` or `id=<ID>` part. |
| `Unable to parse range: …` | The sheet name does not exist in the spreadsheet. |
| `Column with name: … does not exists in header: {…}` | The header name is not in the header row (the message lists the found names, in lower case). Check *Start reading at row* (it is the header row) and *Last column with header names*, or set *Ignore if missing*. |
| `Column numbers start with 1 (1 = A), since version 7.0` | A column number `0`: until 6.x numbers started with 0. Add 1 or use the letter. |
| `The credentials file: … is not a JSON file (P12 keys are no longer supported since version 7.0 …` | A P12 key or another file: create a JSON key for the service account. |
| `The credentials file: … is an OAuth client of the type Web application …` | Create an OAuth client of the type *Desktop app*. |
| `The credentials file: … is neither the JSON key of a service account nor an OAuth client …` | Another JSON file, e.g. a token file. |
| `Credentials file: … does not exist or is not readable` | Wrong path in *Credentials file*. |
| The job waits after the start | With an OAuth client the first run waits for the approval in the browser; close the browser afterwards. |

## Changes in 7.0

- **Row and column numbers as in Google Sheets.** With header names *Start reading at row* is now the header row (before: the first data row, the header had to be in the row above; start row 1 failed). Column numbers start with 1 (1 = A, before 0 = A); letters are unchanged. Jobs with header names must reduce the start row by 1, jobs with column numbers must add 1.
- Fixed: limit without header delivered one row too many; trim of selected columns had no effect; *Ignore if missing* failed; a hidden start column was used with configured positions; short rows lost values of reordered columns and stopped the reading; an empty sheet failed with header names; `NB_LINE` counted skipped rows; the locale setting had no effect; empty start row/column failed to compile; debug output went to the console.
- Fixed: quota errors (HTTP 429) and 502/504 were not retried.
- New advanced setting *Timeout in s* (before always 120 s). The OAuth setting *Client-ID or user email* is now labelled *User email (name of the stored token)*, its meaning is unchanged.
- *File ID or URL of the spreadsheet* also takes the URL of the spreadsheet.
- A spreadsheet without access stops with a message that names the account and what to do, instead of Google's `The caller does not have permission`.
- **One credentials file**: the settings *Authentication Method*, *Key File* and *Service Account Email* were removed; *Credentials file* (the former *Client Secret File*, `CLIENT_SECRET_FILE`) takes the JSON key of a service account or the JSON file of an OAuth client, the kind is detected from the content. Jobs with an OAuth client keep working unchanged; jobs with a service account need a JSON key (P12 keys are no longer supported) in *Credentials file*.
