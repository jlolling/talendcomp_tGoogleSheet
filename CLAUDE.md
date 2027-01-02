# CLAUDE.md

tGoogleSheetInput/tGoogleSheetOutput: read and write Google Sheets (Sheets API v4). Manuals: `doc/tGoogleSheetInput.md`, `doc/tGoogleSheetOutput.md`.
Build, plugin, release and the rules for the Google components (auth, tokens, pinned libraries, live tests): workspace `../CLAUDE.md`.

## Code

- `de.jlo.talendcomp.google.sheet`: `GoogleSheet` (auth via `detectCredentialType`, retry in `execute`, 403 no-access message), `GoogleSheetInput`, `GoogleSheetOutput`, `CellUtil` (A1 ranges, column letters/numbers), `TypeUtil`/`GenericDateUtil` (same fixed version as tCamundaDMN 1.7).
- Since 7.0 rows and columns in the settings count from 1 (1 = first row, 1 = column A); `CellUtil.toColumnIndex` converts to 0-based. With header names the input start row is the header row. *File ID* also accepts the URL of the spreadsheet. Output `WRITE_MODE`: `WRITE`, `CLEAR_AND_WRITE`, `APPEND`.
- Two components, each with its own plugin `<execution>` in `pom.xml`.

## Tests

- `TestGoogleSheetInputGenerated`, `TestGoogleSheetOutputGenerated`, `TestBugFixes70` (base `GeneratedJobTestBase`): against `FakeSheetsTransport`, an in-memory Sheets API (create/get, batchUpdate addSheet/deleteDimension/appendDimension, values get/batchUpdate/append/clear; trims empty cells and rows like Google; `failNextRequestsWithQuotaError` for retries).
- `TestCredentialFile`, `TestTypeUtil`, `TestFileIdFromUrl`, `TestTemplates`: no network.
- Live (`~/gdrive_test.properties`): `TestGoogleSheetLiveServiceAccount` (`credential.file` + `spreadsheet.id` shared with the service account), `TestGoogleSheetLiveOAuth` (`oauth-credential.file`, creates and deletes its own spreadsheet; authorize with `-Dgdrive.oauth.authorize=true`). Use them to check what the fake imitates (append position, grid growth).
