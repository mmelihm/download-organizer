const b = document.getElementById("b");
chrome.storage.local.get(["enabled"], r => { b.textContent = r.enabled === false ? "Baslat" : "Duraklat"; });
b.onclick = () => chrome.storage.local.get(["enabled"], r => {
  const next = r.enabled === false;
  chrome.storage.local.set({enabled: next}, () => { b.textContent = next ? "Duraklat" : "Baslat"; });
});