# Publishing the libraries

Goal: apps integrate AcciDetect with a single line. **Nothing has been published yet.** The build is prepared (`gradle/publishing.gradle`).

## Options

| Way | What the app developer writes | Assessment |
|---|---|---|
| **Maven Central** | one line, no extra repository | Recommended for Android. Free. Needs an account, a namespace and a signing key. A published version can never be changed. |
| JitPack | the line plus an additional repository | Builds from a GitHub tag, little set-up. Multi-module builds like this one are not tried out. |
| GitHub Packages | the line plus a repository and a personal access token | Not suitable: a token is needed even for public packages. |
| **Swift Package Manager** | package address in Xcode | For iOS. Needs a build on macOS, e.g. with GitHub Actions, and a sensor part for the iPhone. |

## Artifacts

- `accidetect-core`: the core, without dependencies
- `accidetect-android`: integration stage 1, brings the core along

## Maven Central, once

1. Decide on the **group** (first part of the coordinate). It should not change later. It has to be proven: `io.github.<user name>` is verified automatically when signing up with GitHub; a domain is verified with a DNS TXT record. `org.accidetect` therefore requires owning `accidetect.org`. The Kotlin package names stay `org.accidetect` in any case.
2. Create an account at [central.sonatype.com](https://central.sonatype.com) and verify the namespace.
3. Create a user token there and a GPG key; publish the public key on a key server.
4. Store the token and the key as GitHub Actions secrets or in `~/.gradle/gradle.properties`, **never in this repository**: `mavenCentralUsername`, `mavenCentralPassword`, `signingInMemoryKey`, `signingInMemoryKeyPassword`.

## Every release

On macOS, so that the iOS parts of the core are included:

```bash
./gradlew -p android-testapp publishToMavenCentral -Paccidetect.group=<group> -Paccidetect.version=0.1.0
```

Then check and release the upload in the Central Portal. Versions ending in `-SNAPSHOT` are not accepted for a release.

## Local test

```bash
./gradlew -p android-testapp publishToMavenLocal
```

Sources: [Central requirements](https://central.sonatype.org/publish/requirements/), [namespaces](https://central.sonatype.org/register/namespace/), [JitPack](https://docs.jitpack.io/), [GitHub Packages](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-gradle-registry)
