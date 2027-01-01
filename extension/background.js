function getDomain(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch {
    return null;
  }
}

chrome.downloads.onChanged.addListener((delta) => {
  if (!delta.state || delta.state.current !== "complete") return;

  chrome.storage.local.get(["enabled"], (settings) => {
    if (settings.enabled === false) return;

    chrome.downloads.search({id: delta.id}, ([item]) => {
      if (!item || !item.filename) return;

      chrome.runtime.sendNativeMessage(
        "canopy_organizer",
        {
          file_path: item.filename,
          domain: getDomain(item.finalUrl || item.url || "") || getDomain(item.referrer || ""),
          source_url: item.finalUrl || item.url || null
        },
        () => {
          if (chrome.runtime.lastError) {
            console.error("Canopy native host failed:", chrome.runtime.lastError.message);
          }
        }
      );
    });
  });
});
