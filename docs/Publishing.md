# Publishing the libraries

Goal: apps integrate AcciDetect with a single line. **Published on Maven Central:** `0.1.0-alpha1` (24 December 2026), `0.1.0-alpha2` (prepared, see [CHANGELOG](../CHANGELOG.md)). The build is in `gradle/publishing.gradle`.

## Options

| Way | What the app developer writes | Assessment |
|---|---|---|
| **Maven Central** | one line, no extra repository | Recommended for Android. Free. Needs an account, a namespace and a signing key. A published version can never be changed. |
| JitPack | the line plus an additional repository | Builds from a GitHub tag, little set-up. Multi-module builds like this one are not tried out. |
| GitHub Packages | the line plus a repository and a personal access token | Not suitable: a token is needed even for public packages. |
| **Swift Package Manager** | package address in Xcode | For iOS. Needs a build on macOS, e.g. with GitHub Actions, and a sensor part for the iPhone. |

## Artifacts

- `io.github.rodifra:accidetect-core`: the core, without dependencies
- `io.github.rodifra:accidetect-android`: integration stage 1, brings the core along
- `io.github.rodifra:accidetect-android-ask`: integration stage 2, brings stage 1 along
- `io.github.rodifra:accidetect-android-alert`: integration stage 3, brings stage 2 along

## Maven Central, once

1. The **group** is `io.github.rodifra` (decided on 21 December 2026) and must not change after the first release. The Kotlin package names are `org.accidetect`.
2. Sign up at [central.sonatype.com](https://central.sonatype.com) **with the GitHub account `rodifra`**. The namespace `io.github.rodifra` is then normally verified automatically; check it under "Namespaces".
3. Create a user token there and a GPG key; publish the public key on a key server.
4. Store both as GitHub Actions secrets of this repository, **never in the repository itself**: `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `SIGNING_KEY` (whole ASCII-armoured private key), `SIGNING_PASSWORD`.

Done: account, namespace `io.github.rodifra`, signing key (on keyserver.ubuntu.com) and the four secrets.

## Every release

1. On GitHub: Actions → "Publish libraries" → "Run workflow". Enter the version, leave "Upload" off. This builds, tests and signs everything without uploading.
2. If that was successful, run it again with "Upload" on.
3. Check the upload at [central.sonatype.com/publishing/deployments](https://central.sonatype.com/publishing/deployments). It is not public yet. **"Publish" makes it public for good, "Drop" discards it.**

Versions: `0.1.0-alpha1`, `-beta1`, `-rc1` for previews, `0.1.0` for a release. Every version can only be used once.

If the tests fail, the workflow reports the failed tests or Gradle's error text as warnings and runs them once more; two early runs failed only through download errors at GitHub (15 repetitions on Linux found no unreliable test). Only a second failure stops the run, with the same reports as errors. The annotations can be read on the run without a GitHub login, the full log needs one. Nothing is uploaded unless all tests pass.

The workflow (`.github/workflows/publish.yml`) only starts by hand. The iOS parts of the core are included as Kotlin libraries for Kotlin Multiplatform apps; Swift apps need a framework, which is not published yet.

## Local test

```bash
./gradlew -p android-testapp publishToMavenLocal
```

Sources: [Central requirements](https://central.sonatype.org/publish/requirements/), [namespaces](https://central.sonatype.org/register/namespace/), [JitPack](https://docs.jitpack.io/), [GitHub Packages](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-gradle-registry)
