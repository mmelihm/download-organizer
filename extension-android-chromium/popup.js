const dot = document.getElementById("dot");
const statusText = document.getElementById("statusText");
const portInput = document.getElementById("port");
const routeCheck = document.getElementById("routeInBrowser");
const toggleBtn = document.getElementById("toggle");
const lastEl = document.getElementById("last");

function updateButton(enabled) {
  toggleBtn.textContent = enabled ? "Duraklat" : "Başlat";
  toggleBtn.classList.toggle("paused", !enabled);
}

function refreshStatus() {
  chrome.runtime.sendMessage({ type: "check_status" }, (res) => {
    if (res && res.online) {
      dot.className = "dot on";
      statusText.textContent = `Köprü bağlı (127.0.0.1:${res.port})`;
    } else {
      dot.className = "dot off";
      statusText.textContent = "Köprü kapalı (tarayıcı içi kurallar aktif)";
    }
  });
}

chrome.storage.local.get(["enabled", "bridgePort", "routeInBrowser", "lastEvent"], (res) => {
  updateButton(res.enabled !== false);
  portInput.value = res.bridgePort || 19742;
  routeCheck.checked = res.routeInBrowser !== false;
  if (res.lastEvent && res.lastEvent.file) {
    lastEl.textContent = `Son: ${res.lastEvent.file.split("/").pop()}`;
  }
  refreshStatus();
});

routeCheck.addEventListener("change", () => {
  chrome.storage.local.set({ routeInBrowser: routeCheck.checked });
});

portInput.addEventListener("change", () => {
  const port = Math.min(65535, Math.max(1024, Number(portInput.value) || 19742));
  portInput.value = port;
  chrome.storage.local.set({ bridgePort: port }, refreshStatus);
});

toggleBtn.addEventListener("click", () => {
  chrome.storage.local.get(["enabled"], (res) => {
    const next = res.enabled === false;
    chrome.storage.local.set({ enabled: next }, () => updateButton(next));
  });
});
