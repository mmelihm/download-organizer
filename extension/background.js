const RULES = [
  {exts: ["pdf","docx","pptx"], names: ["modul","diferansiyel","metrik","ders","sinav","esogu","matbil","calculus"], domains: [], folder: "Documents/Dersler"},
  {exts: ["png","jpg","jpeg","webp"], names: ["gemini","whatsapp","generated"], domains: [], folder: "Images/AI & WhatsApp"},
  {exts: [], names: [], domains: ["github.com","githubusercontent.com"], folder: "GitHub"},
  {exts: ["mp3","wav","flac","ogg","mp4","mkv","webm","avi"], names: [], domains: [], folder: "Media"},
  {exts: ["jar","exe","msi"], names: [], domains: ["curseforge.com","modrinth.com"], folder: "Mods & Games"},
  {exts: ["sh","py","xz","img"], names: [], domains: [], folder: "Scripts & Images"},
  {exts: ["zip","tar","gz","7z","rar"], names: [], domains: [], folder: "Archives"},
  {exts: ["pdf","docx","xlsx","pptx","txt"], names: [], domains: [], folder: "Documents"},
  {exts: ["png","jpg","jpeg","webp","svg"], names: [], domains: [], folder: "Images"},
  {exts: ["deb","appimage","iso"], names: [], domains: [], folder: "Packages"}
];

function getDomain(u) {
  try { return new URL(u).hostname.toLowerCase(); } catch { return ""; }
}

chrome.downloads.onDeterminingFilename.addListener((item, suggest) => {
  chrome.storage.local.get(["enabled"], (res) => {
    if (res.enabled === false) { suggest(); return; }
    const base = (item.filename || "").split(/[/\\]/).pop();
    const low = base.toLowerCase();
    const ext = low.includes(".") ? low.split(".").pop() : "";
    const d1 = getDomain(item.finalUrl || item.url || "");
    const d2 = getDomain(item.referrer || "");

    for (const r of RULES) {
      const okExt = !r.exts.length || r.exts.includes(ext);
      const okName = !r.names.length || r.names.some(k => low.includes(k));
      const okDom = !r.domains.length || r.domains.some(d => d1 === d || d1.endsWith("."+d) || d2 === d || d2.endsWith("."+d));
      if (okExt && okName && okDom) {
        suggest({filename: r.folder + "/" + base, conflictAction: "uniquify"});
        return;
      }
    }
    suggest();
  });
  return true;
});