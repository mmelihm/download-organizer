const b = document.getElementById("b");
browser.storage.local.get(["enabled"], r => { b.textContent = r.enabled === false ? "Baslat" : "Duraklat"; });
b.onclick = () => browser.storage.local.get(["enabled"], r => {
  const next = r.enabled === false;
  browser.storage.local.set({enabled: next}, () => { b.textContent = next ? "Duraklat" : "Baslat"; });
});