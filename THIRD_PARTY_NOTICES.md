# Third-party notices

Dahlia’s GPL applies to its original project code. Third-party components retain their own licenses. Keep upstream attribution and license files with redistributed components.

| Component | Use | License |
| --- | --- | --- |
| Nunito, copyright 2014 The Nunito Project Authors | Bundled typeface | [SIL Open Font License 1.1](app/src/main/res/raw/nunito_license.txt) |
| [AndroidX Core](https://developer.android.com/jetpack/androidx/releases/core) and [Media3](https://github.com/androidx/media) | Android compatibility, playback, effects and export | [Apache License 2.0](Apache-2.0.txt) |
| [Gradle Wrapper](https://github.com/gradle/gradle) and Android Gradle Plugin | Build tooling | [Apache License 2.0](Apache-2.0.txt) |
| [JUnit 4](https://github.com/junit-team/junit4/blob/main/LICENSE-junit.txt) | Tests | Eclipse Public License 1.0 |
| [Robolectric](https://github.com/robolectric/robolectric/blob/master/LICENSE) | Android tests | MIT |

See [app/build.gradle](app/build.gradle) for direct dependencies and [wrapper settings](gradle/wrapper/gradle-wrapper.properties) for the Gradle version. This list covers direct components. Check resolved transitive dependencies and preserve applicable NOTICE files when packaging a distribution.
