# CI and releases

A map of Hazel's workflows for maintainers. Each workflow file explains its own steps in
comments; this page says what runs when, what it may touch, and how to act on it.
Contributors only need [CONTRIBUTING.md](../../CONTRIBUTING.md).

## Branches

```
feat/xyz  --(PR, merge commit)-->  nightly-core  --(PR, merge commit)-->  main  --(tag vX.Y.Z)-->  release
```

- `main` and `nightly-core` take changes through pull requests only.
- Merge every pull request with a merge commit, never squash: squashing a stacked pull request
  makes every branch after it conflict.
- Required checks: **Unit tests** and **String resources**.
- Merge `nightly-core` into `main` with a merge commit, never squash or rebase, so the two keep
  one history and a release can be reverted as one commit: `git revert -m 1 <merge-sha>`.

## Workflows

| File | Runs on | Does |
|---|---|---|
| [ci.yml](ci.yml) | Pull requests into `main`, `nightly-core`, `feat/**`; pushes to `main` and `nightly-core`; manual | String checks, Kotlin unit tests, APK build |
| [release.yml](release.yml) | A `v*` tag pushed; manual with an existing tag | Tests, then builds every architecture signed and publishes the GitHub release |
| [nightly.yml](nightly.yml) | Daily schedule (when enabled); manual on `nightly-core`, optional build number | Tests, builds every architecture signed and replaces the rolling `nightly` release |
| [release-banner.yml](release-banner.yml) | Called by the two above; manual with a version | Draws the release banner as an artifact, in a job without secrets |
| [pages.yml](pages.yml) | Pushes to `main` touching the website or its sources; pull requests touching the website | Builds and checks the website, checks outside links, deploys to GitHub Pages |
| [labels.yml](labels.yml) | Pull requests opened, updated or merged | Adds `translation`, `documentation`, `github_actions`, `dependencies` and `Testing Required` from a pull request's files; `Awaiting Release` on a merge into `nightly-core` (and the issues it fixes); |
| [labels-release.yml](labels-release.yml) | A finished Release run | Removes `Awaiting Release` after a stable release |
| [labels-testing.yml](labels-testing.yml) | Pushes to `main` | Removes `Testing Required` from merged pull requests whose changes are in `main` |

Pushes to `main` and `nightly-core` run CI too: those runs write the Gradle cache that pull
requests read. They queue instead of cancelling each other, because a run cancelled mid-restore
still saves a cache with missing jars.

### CI jobs

- **String resources:** `tools/strings/check.py`. Translation coverage is reported in the job
  summary, not enforced.
- **Unit tests:** Robolectric's Android jar is fetched first, with retries, because Maven Central
  can rate limit a runner (the nightly and release runs do the same). Then
  `:app:testDebugUnitTest`, the Kotlin tests in `app/src/test`, run once on the GitHub build
  (the APK job compiles the F-Droid one). They cover only
  what breaks without showing on screen: arguments for yt-dlp and gallery-dl, parsing their
  output, queue and resume, saved data, file locations and cleanup, proxy, updates, sheet routing.
  On a pull request into `main` it also fails while `app/src/test/java/com/hazel/android/temp/`
  holds any file: temporary tests are deleted or moved into the core tests before a release.
  [scripts/test_summary.py](../scripts/test_summary.py) writes the counts to the job summary
  and posts them as the **Test results** status, e.g. `473/473 passed · 13s`, with each failing
  test flagged on its file.
- **Crash checks:** `:app:lintGithubDebug -PcrashLint`, only the lint rules whose finding is a crash
  or a refused service on a phone. The list is `crashLint` in `app/build.gradle.kts`; there is no
  baseline, so a new rule goes in only when the current code passes it.
- **Build APK:** debug on pull requests (unsigned, universal). Release on a push to `main`
  (signed, arm64-v8a uploaded for 3 days).

CI checks the real code and the resources, nothing else. Layouts, colours and text are checked
on a device, not in tests. `tools/tests/live/` holds network checks run by hand; CI never runs
them. Behaviour worth guarding in CI gets one short Kotlin unit test.

The tests marked "Permanent" in `app/src/test/java/com/hazel/android/studio/` and those in
`.../metadata/` guard Hazel Studio and Clean metadata: keep them while those tools exist.

Test results is informational. Do not make it a required check: pull requests from forks
cannot post it, so it would block them.

## Cutting a release

Follow [tools/release/README.md](../../tools/release/README.md): `release.ps1` bumps the version,
renames the changelog's Unreleased section, commits, tags and pushes. The five store changelogs
(`<versionCode>0` to `4`, e.g. `10217990.txt` to `10217994.txt`) are written by hand and committed
first, and the release notes go in `docs/release-notes/v<version>.md`.

`release.yml` stops if the tag disagrees with `versionName`, a store changelog is missing, or no
keystore is configured. A tag with a suffix (`v1.2.0-beta.1`) is refused.

The release body comes from [tools/release/release_body.md](../../tools/release/release_body.md),
shared by stable and nightly releases: a stable links its release notes, a nightly lists its commits
there. The banner is attached to the release; if it cannot be drawn, the release goes out without it.

To undo a bad release, revert on `main` and ship a new version. Never move or reuse a tag that
was published.

## Secrets

| Secret | Holds |
|---|---|
| `KEYSTORE_BASE64` | The release keystore, base64 encoded |
| `KEYSTORE_PASSWORD` | Its store password |
| `KEY_ALIAS` | The signing key alias |
| `KEY_PASSWORD` | The signing key password |

Three jobs use them: **Build APK** on a push to `main`, **Build and publish** in `release.yml`,
and **Build and publish nightly** in `nightly.yml`. Only the step that writes the keystore is
given them; never set them for a whole job. Gradle reads the keystore from the runner's temp
folder, which is deleted as soon as the build ends, pass or fail. Tests run in jobs without
them. Pull requests build unsigned. Never commit a keystore or `signing.properties`;
`.gitignore` blocks both.

## Permissions

Workflows default to read-only. Write access is given per job, only where it is needed:

| Job | Gets |
|---|---|
| Unit tests (CI) | `checks: write`, to post Test results |
| Build and publish (release) | `contents: write`, to create the release |
| Deploy (pages) | `pages: write`, `id-token: write` |

## Actions and checkouts

Every action, GitHub's own included, is pinned to a full commit, with the version as a comment:

```yaml
uses: softprops/action-gh-release@efb35369e0ad2afab669f228072c1b0d510eae64 # v3.0.3
```

A tag can be moved to other code; a commit cannot. Dependabot ([dependabot.yml](../dependabot.yml))
checks actions monthly and opens a pull request that updates both the commit and the comment.
Read the action's release notes before merging it. Add any new third-party action pinned the
same way, and never give it a job that holds secrets unless it has to.

Every checkout sets `persist-credentials: false`, so no token is left in the git config. A step
that needs a token is given it directly.

## Pull requests from forks

- A first-time contributor's run waits for **Approve and run workflows** on the pull request.
  Read the diff first, especially anything under `.github/` or `tools/`.
- Tests and builds run as usual, without secrets and with a read-only token.
- The Test results check cannot be posted, so the counts are only in the run's summary
  (Details, then Summary). This does not fail the run.
- To run again, use **Re-run jobs** on the run, or push to the branch.
