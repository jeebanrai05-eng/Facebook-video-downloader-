import html
import os


def main() -> None:
    alias = os.environ["KEY_ALIAS"]
    store_pass = os.environ["STORE_PASS"]
    key_pass = os.environ["KEY_PASS"]
    b64 = os.environ["KEYSTORE_B64"]
    fp = os.environ["FINGERPRINTS"]

    creds = (
        "=== Facebook Downloader Pro - Upload Keystore ===\n"
        "Keystore File : my-upload-key.jks\n"
        f"Key Alias     : {alias}\n\n"
        "=== Certificate Fingerprints ===\n"
        f"{fp}\n\n"
        "=== Add These 4 GitHub Repository Secrets ===\n"
        f"1) RELEASE_KEY_ALIAS\n{alias}\n\n"
        f"2) RELEASE_STORE_PASSWORD\n{store_pass}\n\n"
        f"3) RELEASE_KEY_PASSWORD\n{key_pass}\n\n"
        f"4) RELEASE_KEYSTORE_BASE64\n{b64}\n"
    )
    with open("signing-credentials.txt", "w", encoding="utf-8") as f:
        f.write(creds)

    page = f"""<!doctype html>
<html lang="en">
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Upload Keystore Secrets</title>
  <style>
    body {{ font-family: system-ui, sans-serif; background: #f5f7fb; color: #0d1526; padding: 16px; margin: 0; }}
    .card {{ background: #fff; border: 1px solid #dce4f0; border-radius: 14px; padding: 14px; margin-bottom: 12px; }}
    h2 {{ margin: 0 0 8px; font-size: 18px; }}
    .label {{ font-weight: 700; font-size: 13px; color: #155eef; margin-bottom: 6px; }}
    textarea, pre {{ width: 100%; box-sizing: border-box; font-family: monospace; font-size: 12px; background: #edf1f7; border: 1px solid #dce4f0; border-radius: 8px; padding: 8px; }}
    button {{ width: 100%; margin-top: 8px; padding: 12px; border: 0; border-radius: 10px; background: #007ea7; color: #fff; font-weight: 700; font-size: 14px; }}
  </style>
</head>
<body>
  <div class="card">
    <h2>Upload Keystore (Alias: {html.escape(alias)})</h2>
    <pre>{html.escape(fp)}</pre>
  </div>
  <div class="card">
    <div class="label">1. RELEASE_KEY_ALIAS</div>
    <textarea id="s1" rows="1" readonly>{html.escape(alias)}</textarea>
    <button onclick="copyVal('s1', this)">Copy RELEASE_KEY_ALIAS</button>
  </div>
  <div class="card">
    <div class="label">2. RELEASE_STORE_PASSWORD</div>
    <textarea id="s2" rows="1" readonly>{html.escape(store_pass)}</textarea>
    <button onclick="copyVal('s2', this)">Copy RELEASE_STORE_PASSWORD</button>
  </div>
  <div class="card">
    <div class="label">3. RELEASE_KEY_PASSWORD</div>
    <textarea id="s3" rows="1" readonly>{html.escape(key_pass)}</textarea>
    <button onclick="copyVal('s3', this)">Copy RELEASE_KEY_PASSWORD</button>
  </div>
  <div class="card">
    <div class="label">4. RELEASE_KEYSTORE_BASE64</div>
    <textarea id="s4" rows="4" readonly>{html.escape(b64)}</textarea>
    <button onclick="copyVal('s4', this)">Copy RELEASE_KEYSTORE_BASE64</button>
  </div>
  <script>
    async function copyVal(id, btn) {{
      const el = document.getElementById(id);
      el.focus();
      el.select();
      el.setSelectionRange(0, el.value.length);
      let ok = false;
      try {{
        ok = document.execCommand('copy');
      }} catch (_e) {{}}
      if (!ok && navigator.clipboard && window.isSecureContext) {{
        try {{
          await navigator.clipboard.writeText(el.value);
          ok = true;
        }} catch (_e) {{}}
      }}
      const old = btn.innerText;
      btn.innerText = ok ? 'Copied!' : 'Tap box above & Copy manually';
      setTimeout(() => btn.innerText = old, 2200);
    }}
  </script>
</body>
</html>
"""
    with open("copy-on-phone.html", "w", encoding="utf-8") as f:
        f.write(page)


if __name__ == "__main__":
    main()
