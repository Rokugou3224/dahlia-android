# Contributing to Dahlia Android

Fork this repository, create a branch from main and open a pull request against main. A small fix, a test that reproduces a bug or a new editing tool are all welcome. For a large feature, open an issue first so other contributors can discuss how it should work.

1. Describe the editing problem and how to reproduce it. For device issues, include the Android version and device model. Use sample footage you have permission to share.
2. Run `./gradlew :app:testDebugUnitTest :app:assembleDebug` from the project root. On Windows use `gradlew.bat`. Report any checks you could not run.
3. For timeline or rendering changes, reopen a saved draft and compare the preview with an export. For UI changes, include a screenshot if possible.
4. Explain what changed, what you tested and any limitations. Leave release numbering and signing to the maintainers.

Submit only work you have the right to contribute under [GPL-3.0-only](LICENSE). You keep copyright in your contributions. Identify third-party material and include its license and attribution. Keep signing keys, credentials, personal recordings and generated builds out of commits.

## Releases

Lettered builds are private. Only publish complete four-part numeric releases. Package the tracked Android project with the root license and documentation files, excluding Git metadata and workflow files. Check that the APK and source have matching versions and offer them together. Review licensing changes directly in Git before preparing release archives.
