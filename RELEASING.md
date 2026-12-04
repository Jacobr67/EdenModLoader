# Releasing

A stable GitHub Release builds the loader in GitHub Actions and uploads `EdenModLoader-<version>.zip` to Nexus Mods, then attaches that same zip to the GitHub Release. The workflow is `.github/workflows/publish-nexus.yml`. It runs on `ubuntu-latest`, installs JDK 17, and runs `./build.sh` and `./package-release.sh`.

Prereleases are not uploaded. Mark beta builds as pre-releases so this workflow skips them.

## One-time setup

1. Create an API key on the [Nexus Mods API keys page](https://www.nexusmods.com/settings/api-keys).
2. In this repository open **Settings > Secrets and variables > Actions**.
3. Add a repository secret named `NEXUSMODS_API_KEY` and paste the key.

The workflow reads that secret. If it is missing or blank, the run stops with an error that names `NEXUSMODS_API_KEY` before the upload step.

## Cut a release

1. Bump the loader version in the commit you will tag. Both of these must be the same string, with no leading `v`:
   - `src/main/java/edenmod/loader/Agent.java` (`VERSION`)
   - `tools/PackLoader.java` (`Implementation-Version`)
   The workflow does not rewrite them. It refuses to upload when they differ from the release tag.
2. Merge to `main`. The workflow file has to be in the commit you tag. A tag on an older commit that does not contain `.github/workflows/publish-nexus.yml` does not start this workflow.
3. On GitHub, open **Releases** and draft a new release.
4. Create tag `v<version>` (for example `v0.9.7`) on that commit. The workflow strips one leading `v` and uses the rest as the Nexus version, the zip name (`EdenModLoader-<version>.zip`), and the display name (`EdenModLoader <version>`).
5. Write the release notes before you publish. That text is the Nexus Mods changelog. An empty body fails the run.
6. Publish the release and leave **Set as a pre-release** unchecked.

The run checks out the tag, builds the jar, and packs the zip from [README-BUILD.md](README-BUILD.md): `EdenModLoader.jar`, `launch.vbs`, `README.txt`, `CREDITS-LICENSE.txt`, `loader.properties`, `disabled-mods.txt`, `mod-switches.txt`, `modding/`, and `mods/example-mod/` as source. It also checks out [ExampleShowcase](https://github.com/Jacobr67/ExampleShowcase) at commit `0631b0dad60c774fc45f44512ec9303d432ffdbf` (tag `v1.0.0`) and packs it as `EdenMods/examples/ShowcaseExample/`: `BUILD.txt`, `build.sh`, the MIT `LICENSE`, and the sources. Prebuilt jars are left out, including the optional ASM tool jars. The packaged `build.sh` downloads those jars from Maven Central and checks `tools/lib/SHA256SUMS`. `launch.bat`, other jars, and loose `.class` files are refused. The zip's top folder is `EdenMods/`.

Nexus Mods receives that zip as a new version of file `8498994` (category `main`). The previous file version is archived, the mod version is updated, and the changelog is posted to mod `39818641801231`. The same zip is then attached to the GitHub Release.

Publishing a pre-release does not upload. Changing a pre-release into a full release later does not publish it again. Use the manual run below for that release, or publish a new stable release.

## Run it again by hand

Open **Actions > Publish to Nexus Mods > Run workflow** and enter the version (`0.9.7` or `v0.9.7`). The workflow looks up the stable release tagged `v<version>`, checks out that tag, and uploads again. The tag has to contain `build.sh` and `package-release.sh`. A manual run still adds a new file version on Nexus Mods. It will not publish a pre-release.
