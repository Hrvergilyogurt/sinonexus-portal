#!/usr/bin/env python3
"""
SinoNexus Portal Pre-Release & CI Quality Assurance Script.

Gates:
  1. Static HTML & L4 compliance audit (.nojekyll, <title>, banned rumor domains).
  2. Inline <script> syntax verification via `node --check`.
  3. Playwright headless Chromium audit (all pages, all dossier modals, 0 errors,
     0 duplicate DOM/dossier IDs, no literal 'undefined' in visible text).
"""

import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
INDEX_HTML = ROOT / "index.html"
NOJEKYLL = ROOT / ".nojekyll"
BANNED_L4_DOMAINS = ("aboluowang", "creaders", "wenxuecity")


def gate_static() -> str:
    print("=== Gate 1: Static HTML & L4 Compliance Audit ===")
    if not INDEX_HTML.exists():
        raise SystemExit("FAIL: index.html not found")
    if not NOJEKYLL.exists():
        raise SystemExit("FAIL: .nojekyll not found")

    html = INDEX_HTML.read_text(encoding="utf-8")
    if "<title>" not in html or "</html>" not in html.lower():
        raise SystemExit("FAIL: index.html missing <title> or closing </html>")

    title_m = re.search(r"<title>(.*?)</title>", html, re.S | re.I)
    title = title_m.group(1).strip() if title_m else ""
    print(f"  File size: {INDEX_HTML.stat().st_size:,} bytes")
    print(f"  Title: {title}")

    lower_html = html.lower()
    found_banned = [d for d in BANNED_L4_DOMAINS if d in lower_html]
    if found_banned:
        raise SystemExit(f"FAIL: Found banned L4 rumor domains in index.html: {found_banned}")
    print("  L4 domain compliance: PASS (0 banned domains)")
    return html


def gate_js_syntax(html: str) -> None:
    print("\n=== Gate 2: Inline <script> Syntax Check (node --check) ===")
    scripts = re.findall(r"<script(?![^>]*\bsrc=)[^>]*>(.*?)</script>", html, re.S | re.I)
    if not scripts:
        raise SystemExit("FAIL: No inline <script> blocks found in index.html")
    print(f"  Found {len(scripts)} inline <script> block(s)")
    for idx, code in enumerate(scripts, 1):
        with tempfile.NamedTemporaryFile("w", suffix=".js", delete=False, encoding="utf-8") as tmp:
            tmp.write(code)
            tmp_path = tmp.name
        try:
            res = subprocess.run(["node", "--check", tmp_path], capture_output=True, text=True)
            if res.returncode != 0:
                print(res.stderr, file=sys.stderr)
                raise SystemExit(f"FAIL: Inline script #{idx} failed node --check")
            print(f"  Script #{idx}: PASS ({len(code):,} chars)")
        finally:
            os.unlink(tmp_path)


def gate_playwright() -> None:
    print("\n=== Gate 3: Playwright Headless Render & Modal Audit ===")
    from playwright.sync_api import sync_playwright

    url = "file://" + str(INDEX_HTML.resolve())
    page_errors: list[str] = []
    console_errors: list[str] = []

    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page(viewport={"width": 1440, "height": 900})
        page.on("pageerror", lambda err: page_errors.append(str(err)))
        page.on("console", lambda msg: console_errors.append(msg.text) if msg.type == "error" else None)

        page.goto(url, wait_until="domcontentloaded", timeout=30000)
        page.wait_for_timeout(1200)

        # Activate all navigation pages
        pages = page.evaluate(
            """() => Array.from(document.querySelectorAll('[data-page]'))
                .map(el => el.getAttribute('data-page'))
                .filter((v, i, a) => v && a.indexOf(v) === i)"""
        )
        activated = 0
        for pg in pages:
            page.evaluate(f"if (typeof switchPage === 'function') switchPage('{pg}')")
            page.wait_for_timeout(60)
            is_active = page.evaluate(
                f"!!(document.getElementById('page-{pg}') && document.getElementById('page-{pg}').classList.contains('active'))"
            )
            if is_active:
                activated += 1
        print(f"  Navigation pages activated: {activated}/{len(pages)}")
        if activated != len(pages):
            raise SystemExit(f"FAIL: Only {activated}/{len(pages)} pages activated")

        # Audit all dossier modals
        dossier_report = page.evaluate(
            """() => {
                if (typeof DOSSIER_HUB_REGISTRY === 'undefined') return null;
                const keys = DOSSIER_HUB_REGISTRY.map(d => d.key);
                const dup = keys.filter((k, idx) => keys.indexOf(k) !== idx);
                let opened = 0;
                const failed = [];
                for (const d of DOSSIER_HUB_REGISTRY) {
                    try {
                        if (typeof window[d.fnName] === 'function') {
                            window[d.fnName]();
                            opened++;
                        } else {
                            failed.push(d.key + ':' + d.fnName);
                        }
                    } catch (e) {
                        failed.push(d.key + ':' + e.message);
                    }
                }
                if (typeof closeModal === 'function') closeModal();
                return { total: DOSSIER_HUB_REGISTRY.length, opened, dup, failed };
            }"""
        )
        if dossier_report is not None:
            print(
                f"  Dossier modals: {dossier_report['opened']}/{dossier_report['total']} opened, "
                f"dup={len(dossier_report['dup'])}, failed={len(dossier_report['failed'])}"
            )
            if dossier_report["dup"]:
                raise SystemExit(f"FAIL: Duplicate dossier keys: {dossier_report['dup']}")
            if dossier_report["failed"]:
                raise SystemExit(f"FAIL: Failed dossier modals: {dossier_report['failed']}")

        # Return to overview and check duplicate DOM IDs & 'undefined'
        page.evaluate("if (typeof switchPage === 'function') switchPage('overview')")
        page.wait_for_timeout(200)
        dup_ids = page.evaluate(
            """() => {
                const counts = {};
                document.querySelectorAll('[id]').forEach(el => {
                    counts[el.id] = (counts[el.id] || 0) + 1;
                });
                return Object.entries(counts).filter(([, c]) => c > 1);
            }"""
        )
        has_undefined = page.evaluate("() => document.body.innerText.includes('undefined')")
        browser.close()

    print(
        f"  Runtime checks: pageerror={len(page_errors)}, console.error={len(console_errors)}, "
        f"dup_dom_ids={len(dup_ids)}, has_undefined={has_undefined}"
    )
    if page_errors:
        raise SystemExit(f"FAIL: pageerror(s): {page_errors[:5]}")
    if console_errors:
        raise SystemExit(f"FAIL: console.error(s): {console_errors[:5]}")
    if dup_ids:
        raise SystemExit(f"FAIL: Duplicate DOM IDs: {dup_ids[:10]}")
    if has_undefined:
        raise SystemExit("FAIL: Found literal 'undefined' in visible overview text")


def main() -> None:
    html = gate_static()
    gate_js_syntax(html)
    gate_playwright()
    print("\nALL QA GATES PASSED!")


if __name__ == "__main__":
    main()
