# Talend components to read and write Google Sheets

* **tGoogleSheetInput** reads a sheet of a Google spreadsheet: columns by position or by the names in a header row, typed values, empty-row handling. [Documentation](doc/tGoogleSheetInput.md)
* **tGoogleSheetOutput** writes a sheet: at a position or appended, with header, creates the sheet (or a new spreadsheet) if needed and can remove old rows. [Documentation](doc/tGoogleSheetOutput.md)

Authentication with one JSON credentials file: the key of a service account or an OAuth client for desktop apps, detected from the content.

[Download Components](https://github.com/jlolling/talendcomp_tGoogleSheet/releases)

[Help page for download and install](https://jan-lolling.de/)

## Compatibility

Version 7.0 needs Java 17: Talend Studio 8 or [Talaxie](https://talaxie.github.io/) ([talaxie.deilink.fr](https://talaxie.deilink.fr)), the open source alternative to Talend Studio.

Version 7.0 counts rows and columns as the Google Sheets user interface (1 = first row, 1 = column A). Jobs from version 6.x with column numbers or with header names need a change, see *Changes in 7.0* in the documentation.

## Build and tests

```bash
mvn clean install   # tests, assembles both components into target/components and the Studio component folder
```

The tests generate the job code from the real templates (mock-talend-javajet), compile and run it against an in-memory imitation of the Google Sheets API. `TestGoogleSheetLive` writes and reads a real spreadsheet with a service account; it needs `~/gdrive_test.properties` (see `src/test/resources/gdrive_test.properties.example`) and is skipped without it.
