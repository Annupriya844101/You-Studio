from pathlib import Path
import io
import shutil
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets"
URL = "https://codeload.github.com/SSSimons/Meat_loops/zip/refs/heads/main"

ASSETS.mkdir(parents=True, exist_ok=True)
request = urllib.request.Request(URL, headers={"User-Agent": "YouStudio-Android-Builder"})
with urllib.request.urlopen(request, timeout=90) as response:
    archive_bytes = response.read()

with zipfile.ZipFile(io.BytesIO(archive_bytes)) as source:
    root_name = next(n.split("/")[0] for n in source.namelist() if n.endswith("/prototype/server.py"))
    prefix = root_name + "/prototype/"
    index_path = prefix + "web/index.html"
    entries = {}
    for item in source.infolist():
        if item.filename.startswith(prefix) and not item.is_dir():
            relative = item.filename[len(root_name) + 1:]
            entries[relative] = source.read(item.filename)
    license_data = source.read(root_name + "/LICENSE")

index = entries[index_path[len(root_name) + 1:]].decode("utf-8")
index = index.replace("<title>Meat Loops</title>", "<title>You Studio</title>")
index = index.replace('<strong aria-label="Meat Loops">Meat Loops</strong>',
                      '<strong aria-label="You Studio">You Studio</strong>')
index = index.replace("Meat Loops / LOCAL STUDIO", "You Studio / OFFLINE STUDIO")

native_script = r'''
<script>
(() => {
  if (!window.YouStudioNative) return;
  let pendingBlob = null;
  window.__youStudioSaveStart = async () => {
    if (!pendingBlob) return;
    try {
      const bytes = new Uint8Array(await pendingBlob.arrayBuffer());
      const chunkSize = 192 * 1024;
      for (let offset = 0; offset < bytes.length; offset += chunkSize) {
        const slice = bytes.subarray(offset, Math.min(bytes.length, offset + chunkSize));
        let binary = "";
        for (let i = 0; i < slice.length; i++) binary += String.fromCharCode(slice[i]);
        window.YouStudioNative.writeChunk(btoa(binary));
      }
      window.YouStudioNative.finishSave();
    } catch (e) {
      window.__youStudioSaveReady(false);
    }
  };
  window.__youStudioSaveReady = (ok) => {
    const resolve = window.__youStudioSaveResolve;
    window.__youStudioSaveResolve = null;
    pendingBlob = null;
    if (resolve) resolve(!!ok);
  };
  window.vitalDesktop = window.vitalDesktop || {};
  window.vitalDesktop.download = (blob, name) => new Promise(resolve => {
    pendingBlob = blob;
    window.__youStudioSaveResolve = resolve;
    window.YouStudioNative.requestSave(name || "YouStudio-export.bin", blob.type || "application/octet-stream");
  });
})();
</script>
'''
index = index.replace('<script type="module" src="/bootstrap.js"></script>',
                      native_script + '\n<script type="module" src="/bootstrap.js"></script>')
entries["prototype/web/index.html"] = index.encode("utf-8")

bundle = ASSETS / "studio.zip"
with zipfile.ZipFile(bundle, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as output:
    for name, data in entries.items():
        output.writestr(name, data)

(ASSETS / "UPSTREAM-LICENSE.txt").write_bytes(license_data)
print(f"Packaged {len(entries)} upstream prototype files into {bundle}")
