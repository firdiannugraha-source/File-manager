#!/usr/bin/env python3
"""Sinkronisasi ringkasan CHANGELOG.md ke README.md dan ekstrak catatan rilis."""

from __future__ import annotations

import argparse
import re
from pathlib import Path

START_MARKER = "<!-- CHANGELOG:START -->"
END_MARKER = "<!-- CHANGELOG:END -->"

HEADING_RE = re.compile(r"^##\s+(.+?)\s*$")
VERSION_TOKEN_RE = re.compile(r"v?\d+(?:\.\d+)+(?:-[0-9A-Za-z.-]+)?")
BOLD_BULLET_RE = re.compile(r"^[-*]\s+\*\*(.+?)\*\*\s*(.*)$")
PLAIN_BULLET_RE = re.compile(r"^[-*]\s+(.+)$")


def parse_changelog(text: str) -> list[tuple[str, list[str]]]:
    """Mengembalikan daftar (version_heading, [baris_isi_section])."""
    sections: list[tuple[str, list[str]]] = []
    current_title: str | None = None
    current_lines: list[str] = []

    for line in text.splitlines():
        m = HEADING_RE.match(line)
        if m:
            if current_title is not None:
                sections.append((current_title, _trim_blank(current_lines)))
            current_title = m.group(1).strip()
            current_lines = []
        elif current_title is not None:
            current_lines.append(line.rstrip())

    if current_title is not None:
        sections.append((current_title, _trim_blank(current_lines)))

    return sections


def _trim_blank(lines: list[str]) -> list[str]:
    start = 0
    end = len(lines)
    while start < end and not lines[start].strip():
        start += 1
    while end > start and not lines[end - 1].strip():
        end -= 1
    return lines[start:end]


def _normalize_version(raw: str) -> str:
    m = VERSION_TOKEN_RE.search(raw)
    token = m.group(0) if m else raw.strip()
    return token.lower().lstrip("v")


def _summarize_section(lines: list[str]) -> str:
    items: list[str] = []
    for line in lines:
        stripped = line.strip()
        if not stripped:
            continue
        bm = BOLD_BULLET_RE.match(stripped)
        if bm:
            label = bm.group(1).rstrip(":：").strip()
            if label:
                items.append(label)
            continue
        pm = PLAIN_BULLET_RE.match(stripped)
        if pm:
            items.append(pm.group(1).strip())
    if not items:
        return ""
    summary = ", ".join(items)
    if not summary.endswith("."):
        summary += "."
    return summary


def build_readme_block(sections: list[tuple[str, list[str]]], max_versions: int) -> str:
    bullets: list[str] = []
    for title, lines in sections[:max_versions]:
        summary = _summarize_section(lines)
        if summary:
            bullets.append(f"- **{title}:** {summary}")
        else:
            bullets.append(f"- **{title}**")
    return "\n".join([START_MARKER, *bullets, END_MARKER])


def update_readme(changelog_path: Path, readme_path: Path, max_versions: int) -> bool:
    sections = parse_changelog(changelog_path.read_text(encoding="utf-8"))
    if not sections:
        print("Tidak ada bagian versi di CHANGELOG.md; README.md tidak diubah.")
        return False

    block = build_readme_block(sections, max_versions)
    readme = readme_path.read_text(encoding="utf-8")

    start_idx = readme.find(START_MARKER)
    end_idx = readme.find(END_MARKER)
    if start_idx == -1 or end_idx == -1 or end_idx < start_idx:
        raise ValueError(
            f"Marker {START_MARKER} / {END_MARKER} tidak ditemukan di {readme_path}"
        )

    new_readme = readme[:start_idx] + block + readme[end_idx + len(END_MARKER) :]
    if new_readme == readme:
        print("README.md sudah up-to-date.")
        return False

    readme_path.write_text(new_readme, encoding="utf-8")
    print(f"README.md berhasil diperbarui ({min(len(sections), max_versions)} versi terbaru).")
    return True


def extract_release_notes(changelog_path: Path, tag: str, output_path: Path) -> bool:
    target = _normalize_version(tag)
    sections = parse_changelog(changelog_path.read_text(encoding="utf-8"))
    for title, lines in sections:
        if _normalize_version(title) == target and lines:
            content = "\n".join(lines).strip() + "\n"
            output_path.write_text(content, encoding="utf-8")
            print(f"Catatan rilis untuk {tag} diekstrak dari bagian '{title}'.")
            return True

    output_path.write_text("", encoding="utf-8")
    print(f"Bagian untuk tag '{tag}' tidak ditemukan di CHANGELOG.md; file kosong dibuat.")
    return False


def main() -> int:
    parser = argparse.ArgumentParser(description="Sinkronisasi CHANGELOG.md")
    parser.add_argument("--changelog", type=Path, default=Path("CHANGELOG.md"))
    parser.add_argument("--readme", type=Path, default=Path("README.md"))
    parser.add_argument("--max-versions", type=int, default=5)
    parser.add_argument("--update-readme", action="store_true")
    parser.add_argument("--extract-release", metavar="TAG")
    parser.add_argument("--output", type=Path, default=Path("release_notes.md"))
    args = parser.parse_args()

    if not args.update_readme and not args.extract_release:
        parser.error("Gunakan --update-readme dan/atau --extract-release TAG")

    if args.update_readme:
        update_readme(args.changelog, args.readme, args.max_versions)
    if args.extract_release:
        extract_release_notes(args.changelog, args.extract_release, args.output)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
