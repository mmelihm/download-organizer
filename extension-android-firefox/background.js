const DEFAULT_PORT = 19742;

function getDomain(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch {
    return null;
  }
}

async function getSettings() {
  const res = await browser.storage.local.get(["enabled", "bridgePort"]);
  return {
    enabled: res.enabled !== false,
    bridgePort: Number(res.bridgePort) || DEFAULT_PORT
  };
}

async function forwardToBridge(payload, port) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 3000);
  try {
    const resp = await fetch(`http://127.0.0.1:${port}/organize`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      signal: controller.signal
    });
    if (!resp.ok) {
      return { ok: false, error: `HTTP ${resp.status}` };
    }
    return await resp.json();
  } catch (err) {
    return { ok: false, error: String(err) };
  } finally {
    clearTimeout(timeout);
  }
}

browser.downloads.onChanged.addListener(async (delta) => {
  if (!delta.state || delta.state.current !== "complete") return;
  const { enabled, bridgePort } = await getSettings();
  if (!enabled) return;

  const items = await browser.downloads.search({ id: delta.id });
  const item = items && items[0];
  if (!item || !item.filename) return;

  const sourceUrl = item.url || null;
  const domain = getDomain(sourceUrl || "") || getDomain(item.referrer || "");

  const result = await forwardToBridge(
    {
      file_path: item.filename,
      domain,
      source_url: sourceUrl
    },
    bridgePort
  );

  await browser.storage.local.set({
    lastEvent: {
      time: new Date().toISOString(),
      file: item.filename,
      ok: Boolean(result.ok),
      movedTo: result.moved_to || result.dest || null,
      message: result.message || result.error || ""
    }
  });
});

browser.runtime.onMessage.addListener(async (msg) => {
  if (msg && msg.type === "check_status") {
    const { bridgePort } = await getSettings();
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 1500);
    try {
      const resp = await fetch(`http://127.0.0.1:${bridgePort}/status`, {
        signal: controller.signal
      });
      return { online: resp.ok, port: bridgePort };
    } catch {
      return { online: false, port: bridgePort };
    } finally {
      clearTimeout(timeout);
    }
  }
  return undefined;
});
