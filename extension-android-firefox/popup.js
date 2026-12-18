const dot = document.getElementById("dot");
const statusText = document.getElementById("statusText");
const portInput = document.getElementById("port");
const toggleBtn = document.getElementById("toggle");
const lastEl = document.getElementById("last");

function updateButton(enabled) {
  toggleBtn.textContent = enabled ? "Duraklat" : "Başlat";
  toggleBtn.classList.toggle("paused", !enabled);
}

async function refreshStatus() {
  const res = await browser.runtime.sendMessage({ type: "check_status" });
  if (res && res.online) {
    dot.className = "dot on";
    statusText.textContent = `Bağlı (127.0.0.1:${res.port})`;
  } else {
    dot.className = "dot off";
    statusText.textContent = "Canopy uygulaması kapalı / erişilemiyor";
  }
}

browser.storage.local.get(["enabled", "bridgePort", "lastEvent"]).then((res) => {
  const enabled = res.enabled !== false;
  updateButton(enabled);
  portInput.value = res.bridgePort || 19742;
  if (res.lastEvent && res.lastEvent.file) {
    lastEl.textContent = `Son: ${res.lastEvent.file.split("/").pop()}`;
  }
  refreshStatus();
});

portInput.addEventListener("change", async () => {
  const port = Math.min(65535, Math.max(1024, Number(portInput.value) || 19742));
  portInput.value = port;
  await browser.storage.local.set({ bridgePort: port });
  refreshStatus();
});

toggleBtn.addEventListener("click", async () => {
  const res = await browser.storage.local.get(["enabled"]);
  const next = res.enabled === false;
  await browser.storage.local.set({ enabled: next });
  updateButton(next);
});
