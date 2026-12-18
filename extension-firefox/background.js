function getDomain(u) {
  try { return new URL(u).hostname.toLowerCase(); } catch { return null; }
}

browser.downloads.onChanged.addListener(async (delta) => {
  if (!delta.state || delta.state.current !== "complete") return;
  const st = await browser.storage.local.get(["enabled"]);
  if (st.enabled === false) return;

  const [item] = await browser.downloads.search({id: delta.id});
  if (!item || !item.filename) return;

  const domain = getDomain(item.url || "") || getDomain(item.referrer || "");
  try {
    await browser.runtime.sendNativeMessage("canopy_organizer", {
      file_path: item.filename,
      domain: domain,
      source_url: item.url || null
    });
  } catch (e) {
    // Native host ulasilamazsa arka plan systemd daemon xattr ile zaten yakalar
  }
});