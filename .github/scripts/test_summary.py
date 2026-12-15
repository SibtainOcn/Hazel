#!/usr/bin/env python3
"""Turn the JUnit XML a Gradle test run leaves behind into a run summary.

Every number here is read from the reports the run just produced. Nothing is written
down in advance, so adding a test file changes the totals on the next run with no edit
to this script or to the workflow that calls it.

With --status, it also writes the body of a commit status to the given file, with the counts
as its description, and prints each failing test as an error annotation. The workflow posts
that file, so the counts show on the pull request's checks list as "Test results".

Usage: test_summary.py [--status FILE] [results-dir ...]
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

DEFAULT_DIRS = ["app/build/test-results"]
TEST_SOURCES = Path("app/src/test")


# GitHub takes at most 50 annotations in one request.
MAX_ANNOTATIONS = 50


class Suite:
    def __init__(self, name: str) -> None:
        self.name = name
        self.tests = 0
        self.failures = 0
        self.errors = 0
        self.skipped = 0
        self.time = 0.0

    @property
    def bad(self) -> int:
        return self.failures + self.errors

    @property
    def passed(self) -> int:
        return self.tests - self.bad - self.skipped


def collect(roots: list[str]) -> tuple[list[Suite], list[tuple[str, str, str]]]:
    suites: list[Suite] = []
    failures: list[tuple[str, str, str]] = []

    for root in roots:
        for path in sorted(Path(root).rglob("TEST-*.xml")):
            try:
                tree = ET.parse(path)
            except ET.ParseError:
                continue

            node = tree.getroot()
            suite = Suite(node.get("name", path.stem))
            suite.tests = int(node.get("tests", 0))
            suite.failures = int(node.get("failures", 0))
            suite.errors = int(node.get("errors", 0))
            suite.skipped = int(node.get("skipped", 0))
            suite.time = float(node.get("time", 0.0) or 0.0)
            suites.append(suite)

            for case in node.iter("testcase"):
                for problem in list(case.findall("failure")) + list(case.findall("error")):
                    failures.append(
                        (
                            case.get("classname", suite.name),
                            case.get("name", "?"),
                            (problem.get("message") or problem.text or "").strip(),
                        )
                    )

    return suites, failures


def short_name(fqcn: str) -> str:
    return fqcn.rsplit(".", 1)[-1]


def render(suites: list[Suite], failures: list[tuple[str, str, str]]) -> str:
    total = sum(s.tests for s in suites)
    bad = sum(s.bad for s in suites)
    skipped = sum(s.skipped for s in suites)
    passed = total - bad - skipped
    seconds = sum(s.time for s in suites)

    if not suites:
        return "## Unit tests\n\nNo test reports were produced.\n"

    heading = "All green" if bad == 0 else f"{bad} failing"
    lines = [
        f"## Unit tests: {heading}",
        "",
        f"**{total}** tests in **{len(suites)}** suites, finished in **{seconds:.1f}s**",
        "",
        "| Passed | Failed | Skipped | Total |",
        "|---:|---:|---:|---:|",
        f"| {passed} | {bad} | {skipped} | {total} |",
        "",
        "<details><summary>Per suite</summary>",
        "",
        "| Suite | Tests | Passed | Failed | Skipped | Time |",
        "|---|---:|---:|---:|---:|---:|",
    ]

    for suite in sorted(suites, key=lambda s: s.name):
        lines.append(
            f"| `{short_name(suite.name)}` | {suite.tests} | {suite.passed} | "
            f"{suite.bad} | {suite.skipped} | {suite.time:.2f}s |"
        )

    lines += ["", "</details>", ""]

    if failures:
        lines += ["### What failed", ""]
        for classname, name, message in failures:
            first_line = message.splitlines()[0] if message else "no message"
            lines.append(f"- **{short_name(classname)}** &rsaquo; {name}")
            lines.append(f"  <br>`{first_line[:300]}`")
        lines.append("")

    return "\n".join(lines) + "\n"


def source_path(classname: str) -> str | None:
    """Finds the test file a class lives in, for an annotation. None when it cannot."""
    outer = classname.split("$", 1)[0]
    relative = outer.replace(".", "/")
    for ext in (".kt", ".java"):
        for lang in ("java", "kotlin"):
            candidate = TEST_SOURCES / lang / (relative + ext)
            if candidate.exists():
                return candidate.as_posix()
    return None


def commit_status(
    suites: list[Suite],
    failures: list[tuple[str, str, str]],
    summary: str,
) -> dict:
    total = sum(s.tests for s in suites)
    bad = sum(s.bad for s in suites)
    skipped = sum(s.skipped for s in suites)
    passed = total - bad - skipped
    seconds = sum(s.time for s in suites)

    green = bool(suites) and bad == 0

    if suites:
        title = f"{passed}/{total - skipped} passed"
        if bad:
            title += f", {bad} failed"
        if skipped:
            title += f" · {skipped} skipped"
        title += f" · {seconds:.0f}s"
    else:
        title = "No test reports were produced"

    for classname, name, message in failures[:MAX_ANNOTATIONS]:
        path = source_path(classname)
        if path is None:
            continue
        # A workflow command puts the failure on the run's annotations, at the test's file.
        title = f"{short_name(classname)} > {name}"[:255].replace(",", " ").replace("::", ":")
        first = (message or "no message").splitlines()[0][:1000] if message else "no message"
        print(f"::error file={path},line=1,title={title}::{first}")

    run_url = "{}/{}/actions/runs/{}".format(
        os.environ.get("GITHUB_SERVER_URL", "https://github.com"),
        os.environ.get("GITHUB_REPOSITORY", ""),
        os.environ.get("GITHUB_RUN_ID", ""),
    )

    # A commit status, not a check run: a check run made with the Actions token is filed
    # under whichever workflow GitHub picks (it showed as "Labels / Test results"), while
    # a status shows under its own name.
    return {
        "sha": os.environ.get("HEAD_SHA") or os.environ.get("GITHUB_SHA", ""),
        "body": {
            "state": "success" if green else "failure",
            "context": "Test results",
            "description": title[:140],
            "target_url": run_url,
        },
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--status", metavar="FILE")
    parser.add_argument("roots", nargs="*")
    args = parser.parse_args()

    roots = args.roots or DEFAULT_DIRS
    suites, failures = collect(roots)
    summary = render(suites, failures)

    print(summary)

    summary_file = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_file:
        with open(summary_file, "a", encoding="utf-8") as handle:
            handle.write(summary)

    output_file = os.environ.get("GITHUB_OUTPUT")
    if output_file:
        total = sum(s.tests for s in suites)
        bad = sum(s.failures + s.errors for s in suites)
        with open(output_file, "a", encoding="utf-8") as handle:
            handle.write(f"total={total}\n")
            handle.write(f"failed={bad}\n")

    if args.status:
        status = commit_status(suites, failures, summary)
        Path(args.status).write_text(json.dumps(status["body"]), encoding="utf-8")
        print(f"Status for {status['sha']}: {status['body']['description']}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
