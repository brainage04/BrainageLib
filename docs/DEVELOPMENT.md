# Development

This page covers only what differs from [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md).

The root build produces the Fabric and NeoForge JARs in `build/libs` and `common/build/libs/brainagelib-gametest-<version>.jar`. CI runs `runAllGameTests` for the Fabric production GameTests and the NeoForge GameTests on a NeoForge server against the release JAR, and BrainageLib's own GameTests compile the GameTest support sources directly.

## Releasing

Releases follow [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md), and this repo differs as follows.

- `CHANGELOG.md` holds each version's notes, so use that version's section as the tag message and create the tag with `--cleanup=verbatim`, because without it git deletes every line that starts with `#`, so Markdown headings would vanish from the notes
- `.github/workflows/release.yml` publishes to Maven Central in its own job when the Central credentials and signing secrets are configured. It uploads `brainagelib` and `brainagelib-neoforge` and then finalizes one Central deployment, and it skips the job when both artifacts already exist and fails when only one exists
- To publish to Maven Central by hand, run `./gradlew publishAllToMavenCentral`, which also republishes either loader. `./gradlew :neoforge:publishToMavenCentral` on its own uploads the NeoForge artifact but does not finalize a deployment, so nothing from that run reaches Maven Central. `brainagelib-gametest` never goes to Maven Central
- Modrinth gets two versions in one project, the Fabric artifact under `mod_version` (it synchronizes the project metadata and icon) and the NeoForge artifact under `<mod_version>-neoforge` (it runs after the Fabric publication and reuses the resolved project id)
- CurseForge gets both loader artifacts uploaded to the project in `vars.CURSEFORGE_PROJECT_ID`, and its page and icon are managed by hand
- `release.yml` calls the per-destination publish workflows directly, so the `ci_publish_modrinth` and `ci_publish_curseforge` switches in `gradle.properties` do not apply here
