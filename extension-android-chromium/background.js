const DEFAULT_PORT = 19742;

const RULES = [
  {
    exts: ["pdf", "docx", "pptx"],
    names: ["modul", "diferansiyel", "metrik", "ders", "sinav", "esogu", "matbil", "calculus"],
    domains: [],
    folder: "Documents/Dersler"
  },
  {
    exts: ["png", "jpg", "jpeg", "webp"],
    names: ["gemini", "whatsapp", "generated"],
    domains: [],
    folder: "Images/AI & WhatsApp"
  },
  {
    exts: [],
    names: [],
    domains: ["github.com", "githubusercontent.com"],
    folder: "GitHub"
  },
  {
    exts: ["apk", "apks", "xapk", "aab"],
    names: [],
    domains: [],
    folder: "Packages/APK"
  },
  {
    exts: ["mp3", "wav", "flac", "ogg", "mp4", "mkv", "webm", "avi"],
    names: [],
    domains: [],
    folder: "Media"
  },
  {
    exts: ["jar", "exe", "msi"],
    names: [],
    domains: ["curseforge.com", "modrinth.com"],
    folder: "Mods & Games"
  },
  {
    exts: ["sh", "py", "xz", "img"],
    names: [],
    domains: [],
    folder: "Scripts & Images"
  },
  {
    exts: ["zip", "tar", "gz", "7z", "rar"],
    names: [],
    domains: [],
    folder: "Archives"
  },
  {
    exts: ["pdf", "docx", "xlsx", "pptx", "txt", "csv"],
    names: [],
    domains: [],
    folder: "Documents"
  },
  {
    exts: ["png", "jpg", "jpeg", "webp", "svg"],
    names: [],
    domains: [],
    folder: "Images"
  },
  {
    exts: ["deb", "appimage", "iso"],
    names: [],
    domains: [],
    folder: "Packages"
  }
];

function getDomain(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch {
    return null;
  }
}

async function forwardToBridge(payload, port) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 2500);
  try {
    const resp = await fetch(`http://127.0.0.1:${port}/organize`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      signal: controller.signal
    });
    if (!resp.ok) return { ok: false, error: `HTTP ${resp.status}` };
    return await resp.json();
  } catch (err) {
    return { ok: false, error: String(err) };
  } finally {
    clearTimeout(timeout);
  }
}

// Standalone Chromium subfolder routing (works even if Canopy Android app is closed)
chrome.downloads.onDeterminingFilename.addListener((item, suggest) => {
  chrome.storage.local.get(["enabled", "routeInBrowser"], (res) => {
    if (res.enabled === false || res.routeInBrowser === false) {
      suggest();
      return;
    }
    const base = (item.filename || "").split(/[/\\]/).pop() || "file";
    const low = base.toLowerCase();
    const ext = low.includes(".") ? low.split(".").pop() : "";
    const d1 = getDomain(item.finalUrl || item.url || "");
    const d2 = getDomain(item.referrer || "");

    for (const r of RULES) {
      const okExt = !r.exts.length || r.exts.includes(ext);
      const okName = !r.names.length || r.names.some((k) => low.includes(k));
      const okDom =
        !r.domains.length ||
        r.domains.some(
          (d) =>
            (d1 && (d1 === d || d1.endsWith("." + d))) ||
            (d2 && (d2 === d || d2.endsWith("." + d)))
        );
      if (okExt && okName && okDom) {
        suggest({ filename: `${r.folder}/${base}`, conflictAction: "uniquify" });
        return;
      }
    }
    suggest();
  });
  return true;
});

// Forward completed downloads to Canopy Android HTTP Bridge (optional Rust engine sync)
chrome.downloads.onChanged.addListener((delta) => {
  if (!delta.state || delta.state.current !== "complete") return;
  chrome.storage.local.get(["enabled", "bridgePort"], (res) => {
    if (res.enabled === false) return;
    const port = Number(res.bridgePort) || DEFAULT_PORT;
    chrome.downloads.search({ id: delta.id }, (items) => {
      const item = items && items[0];
      if (!item || !item.filename) return;
      const sourceUrl = item.finalUrl || item.url || null;
      const domain = getDomain(sourceUrl || "") || getDomain(item.referrer || "");
      forwardToBridge(
        {
          file_path: item.filename,
          domain,
          source_url: sourceUrl
        },
        port
      ).then((result) => {
        chrome.storage.local.set({
          lastEvent: {
            time: new Date().toISOString(),
            file: item.filename,
            ok: Boolean(result.ok)
          }
        });
      });
    });
  });
});

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (msg && msg.type === "check_status") {
    chrome.storage.local.get(["bridgePort"], (res) => {
      const port = Number(res.bridgePort) || DEFAULT_PORT;
      const controller = new AbortController();
      const timeout = setTimeout(() => controller.abort(), 1500);
      fetch(`http://127.0.0.1:${port}/status`, { signal: controller.signal })
        .then((r) => sendResponse({ online: r.ok, port }))
        .catch(() => sendResponse({ online: false, port }))
        .finally(() => clearTimeout(timeout));
    });
    return true;
  }
  return false;
});
