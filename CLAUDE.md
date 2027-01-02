# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Talend components tGoogleSheetInput/tGoogleSheetOutput to read and write Google Sheets (Sheets API v4).
User-facing behaviour and parameters: `doc/tGoogleSheetInput.md`, `doc/tGoogleSheetOutput.md`.

## Build

```bash
mvn clean install                      # test, assemble component(s), copy them to ${custom_component_folder}
mvn test -Dtest=SomeTest#someMethod   # single test class or method
```

Java 17 (`release` in the compiler plugin; needs Talend 8 or Talaxie); `cimt-talendcomp-maven-plugin` 5.2.1: the components are assembled in the phase `install`, `mvn package` only builds the jar. `custom_component_folder` is defined in `~/.m2/settings.xml`. Run with Temurin 21 (see the workspace CLAUDE.md).

Shared Google libraries (google-auth-library, guava, grpc, gson, …) are pinned in `dependencyManagement` to the versions of the GA4 components (`talendcomp_tGoogleAnalytics4*`), so a job with both gets one version. Keep them in step when one side is upgraded.

## Tests

- `TestGoogleSheetInputGenerated`, `TestGoogleSheetOutputGenerated`, `TestBugFixes70`: generate the job code from the real javajet with mock-talend-javajet (`GeneratedJobTestBase`), compile and run it against `FakeSheetsTransport`, an in-memory imitation of the Sheets API (spreadsheet create/get, batchUpdate addSheet/deleteDimension/appendDimension, values get/batchUpdate/append/clear; trims empty cells and rows like Google; `failNextRequestsWithQuotaError` for retries). `GoogleSheet.setTestTransport` switches the library to it without credentials.
- Live tests (`LiveTestBase`, settings from `~/gdrive_test.properties` or `-Dgdrive.test.properties=...`, template in `src/test/resources`; skipped without them): `TestGoogleSheetLiveServiceAccount` (JSON key `credential.file`, needs `spreadsheet.id` of a spreadsheet shared with the service account: a service account has no Drive storage and cannot create spreadsheets), `TestGoogleSheetLiveOAuth` (desktop client `oauth-credential.file`, creates and deletes its own spreadsheet; skipped without stored token, the first run with `-Dgdrive.oauth.authorize=true` opens the browser for the approval). Use them to check behaviour the fake imitates (append position, grid growth).
- `TestCredentialFile`: detection of the credentials file and clear messages for P12, web clients and other JSON files.
- `TestTypeUtil`, `TestTemplates` need no network.

## Structure

- `src/main/java` (`de.jlo.talendcomp.google.sheet`): the runtime library. `GoogleSheet` (auth: one credentials file `CLIENT_SECRET_FILE`, `detectCredentialType` picks service account JSON key via google-auth-library or OAuth desktop client with token store from the content; retry in `execute`), `GoogleSheetInput`, `GoogleSheetOutput`, `CellUtil` (A1 ranges, column letters/numbers), `TypeUtil`/`GenericDateUtil` (same fixed version as tCamundaDMN 1.7). Generated job code calls these classes by fully qualified name.
- Rows and columns in the component settings count from 1 (1 = first row, 1 = column A) since 7.0; `CellUtil.toColumnIndex` converts to the 0-based index. With header names the input start row is the header row.
- `src/main/components/<Name>/`: `<Name>_java.xml` (descriptor), `*.javajet` (code-generation templates), `<Name>_messages.properties` (labels, `LONG_NAME` required) and the icon. A parameter change usually touches all three plus the library.
- Components: tGoogleSheetInput, tGoogleSheetOutput. Each has its own plugin `<execution>` in `pom.xml`.
- Generated at `install`, do not hand-edit: the `<IMPORTS>` block and HEADER `VERSION`/`RELEASE_DATE` in `_java.xml`, and jars in the component folders. Bump the version in `pom.xml`.
