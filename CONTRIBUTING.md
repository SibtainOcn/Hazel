# Contributing to Hazel

Thanks for helping. Hazel downloads video, audio and images on Android with yt-dlp and
gallery-dl, and most people who use it never read this page. Every change is judged by one
question: does it make the app better for them without breaking anything they rely on.

| I want to | Go to |
|---|---|
| Report a bug or ask for a feature | [Issues](#issues) |
| Change the code | [Pull requests](#pull-requests) |
| Edit the website or user guide | [Website and documentation](#website-and-documentation) |
| Report a security problem | [SECURITY.md](SECURITY.md), never a public issue |

## Issues

Search open **and closed** issues first. If nothing covers it, pick a template and fill in
every field; issues missing the required details may be closed.

- **A site fails** (HTTP 403, sign-in walls, "unsupported URL"): update the engines in
  **Preferences > Software update** and try again. If it still fails, it is usually a site
  problem in [yt-dlp](https://github.com/yt-dlp/yt-dlp/issues) or
  [gallery-dl](https://github.com/mikf/gallery-dl/issues) and belongs there.
- **Bugs**: Hazel version, Android version, the link (if public), the steps, and a short
  screen recording if you can.
- **Features**: Hazel exposes what its engines can do. Requests the engines cannot support
  will be closed.
- **Questions and ideas**: [Discussions](https://github.com/SibtainOcn/Hazel/discussions).

## Pull requests

### Before you start

For anything larger than a small fix, open or comment on an issue first. A pull request
nobody agreed to may be closed, however good it is.

### Building

Fork, clone, and open the project in the latest Android Studio with JDK 17.

```bash
./gradlew :app:assembleGithubDebug
```

### Rules

- **Target `nightly-core`**, not `main`. `main` only receives releases.
- **One change per pull request.** A fix and an unrelated cleanup are two pull requests.
- **Branch:** `<type>/<short-description>`, e.g. `fix/queue-retry-crash`
  (`feat`, `fix`, `refactor`, `docs`, `test`, `chore`).
- **Commits:** short imperative subject; a body only when the why is not obvious.
- **User-facing text** lives in `values/strings.xml`, never as a literal in Kotlin
  ([tools/README.md](tools/README.md)).
- **User-visible changes** get one line under `## [Unreleased]` in `CHANGELOG.md`.
- **Match the code around you.** No new dependency without discussing it first; each one
  must build reproducibly for F-Droid.
- **Never commit** keystores, tokens, cookies or personal data.

### Checks

Run from the repository root. CI runs the same, and a red pull request is not reviewed.

```bash
python tools/strings/check.py resources
python tools/strings/check.py translations
./gradlew :app:testGithubDebugUnitTest
./gradlew :app:lintGithubDebug -PcrashLint
./gradlew :app:assembleGithubDebug
```

Add a unit test only where a change can break without showing on screen (engine arguments,
parsing, queue, saved data, files, proxy, updates): one short test per fix. Then try the
change on a phone or emulator, and attach before and after screenshots for anything visible.

### Review

1. CI runs string checks, unit tests, crash checks and a full build.
2. A maintainer reviews; answer in the thread and push fixes to the same branch.
3. Once approved and green, it is merged with a merge commit.

Pull requests that go quiet after review may be closed; you are welcome to reopen them.

## Website and documentation

The website, user guide and FAQ live in `pages/hazel-pages` (content in `src`, styles and
scripts in `static`). `pages/index.html` is the donate page linked by F-Droid; leave it as is.

- Version, languages, "What's new" and screenshots fill themselves in; don't type them.
- Preview with `python tools/site/build_site.py`, then open `pages/hazel-pages/_build/index.html`.
  The build fails on broken links, unfilled placeholders and typographic characters.
- A change users can see updates the matching part of `guide.html` or `faq.html` in the
  same pull request. Plain, friendly language.

## Using AI tools

AI-assisted contributions are welcome on the same terms as any other:

1. You understand and can explain every line.
2. You built, ran and tested it yourself.
3. You tick the AI box in the pull request and name the parts it wrote.
4. No copied third-party code; it must be yours to release under the [Hazel License](LICENSE).
5. It reads like Hazel: no boilerplate or excess comments.

## License

By contributing, you agree that your contribution is released under the
[Hazel License](LICENSE).
