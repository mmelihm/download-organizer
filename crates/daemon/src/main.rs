use organizer_core::i18n::{Locale, Translator};
use organizer_core::{apply_plan, plan_single_file, AppConfig, DownloadContext, PlanReport};
use serde::{Deserialize, Serialize};
use std::fs;
use std::io::{self, Read, Write};
use std::path::{Path, PathBuf};
use std::thread;
use std::time::Duration;

#[cfg(target_os = "linux")]
use std::ffi::CString;
#[cfg(target_os = "linux")]
use std::os::raw::{c_char, c_void};
#[cfg(target_os = "linux")]
use std::os::unix::ffi::OsStrExt;

#[cfg(target_os = "linux")]
extern "C" {
    fn getxattr(path: *const c_char, name: *const c_char, value: *mut c_void, size: usize) -> isize;
}

#[cfg(target_os = "linux")]
fn read_xattr_str(path: &Path, attr: &str) -> Option<String> {
    let c_path = CString::new(path.as_os_str().as_bytes()).ok()?;
    let c_attr = CString::new(attr).ok()?;
    let mut buf = vec![0u8; 2048];
    let len = unsafe { getxattr(c_path.as_ptr(), c_attr.as_ptr(), buf.as_mut_ptr() as *mut c_void, buf.len()) };
    if len <= 0 {
        return None;
    }
    buf.truncate(len as usize);
    String::from_utf8(buf).ok().map(|s| s.trim_matches('\0').trim().to_string()).filter(|s| !s.is_empty())
}

#[cfg(not(target_os = "linux"))]
fn read_xattr_str(_path: &Path, _attr: &str) -> Option<String> {
    None
}

fn extract_domain(url: &str) -> Option<String> {
    let after_scheme = url.split("://").nth(1).unwrap_or(url);
    let host_port = after_scheme.split('/').next()?;
    let host = host_port.split(':').next()?.trim().to_lowercase();
    if host.is_empty() { None } else { Some(host) }
}

fn detect_context(path: &Path) -> DownloadContext {
    let origin = read_xattr_str(path, "user.xdg.origin.url");
    let referrer = read_xattr_str(path, "user.xdg.referrer.url");
    let domain = origin
        .as_deref()
        .and_then(extract_domain)
        .or_else(|| referrer.as_deref().and_then(extract_domain));
    DownloadContext {
        domain,
        source_url: origin.or(referrer),
    }
}

#[derive(Debug, Deserialize)]
struct NativeRequest {
    file_path: PathBuf,
    #[serde(default)]
    domain: Option<String>,
    #[serde(default)]
    source_url: Option<String>,
    #[serde(default)]
    locale: Option<String>,
}

#[derive(Debug, Serialize)]
struct NativeResponse {
    ok: bool,
    moved_to: Option<PathBuf>,
    rule_id: Option<String>,
    message: String,
}

fn read_native_message<R: Read>(reader: &mut R) -> io::Result<Option<NativeRequest>> {
    let mut len_buf = [0u8; 4];
    if let Err(e) = reader.read_exact(&mut len_buf) {
        if e.kind() == io::ErrorKind::UnexpectedEof {
            return Ok(None);
        }
        return Err(e);
    }
    let len = u32::from_ne_bytes(len_buf) as usize;
    if len > 1_048_576 {
        return Err(io::Error::new(io::ErrorKind::InvalidData, "message too large"));
    }
    let mut payload = vec![0u8; len];
    reader.read_exact(&mut payload)?;
    let req = serde_json::from_slice(&payload)
        .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;
    Ok(Some(req))
}

fn write_native_message<W: Write>(writer: &mut W, resp: &NativeResponse) -> io::Result<()> {
    let bytes = serde_json::to_vec(resp)?;
    let len = (bytes.len() as u32).to_ne_bytes();
    writer.write_all(&len)?;
    writer.write_all(&bytes)?;
    writer.flush()
}

fn config_paths() -> (PathBuf, PathBuf) {
    let base = dirs::config_dir()
        .unwrap_or_else(|| PathBuf::from("."))
        .join("download-organizer");
    (base.join("config.toml"), base.join("journal.json"))
}

fn notify_desktop(title: &str, body: &str) {
    let _ = std::process::Command::new("notify-send")
        .arg("-a")
        .arg("Canopy")
        .arg("-t")
        .arg("3500")
        .arg(title)
        .arg(body)
        .spawn();
}

fn run_watcher() -> Result<(), Box<dyn std::error::Error>> {
    let (cfg_path, journal_path) = config_paths();
    loop {
        if let Ok(raw) = fs::read_to_string(&cfg_path) {
            if let Ok(cfg) = toml::from_str::<AppConfig>(&raw) {
                let mut dirs_to_scan = vec![cfg.source_dir.clone()];
                dirs_to_scan.extend(cfg.extra_dirs.iter().cloned());
                let min_age = Duration::from_secs(cfg.stability_wait_secs.max(2));
                let mut moves = Vec::new();
                for dir in dirs_to_scan {
                    if let Ok(entries) = fs::read_dir(&dir) {
                        for entry in entries.flatten() {
                            let path = entry.path();
                            if !path.is_file() {
                                continue;
                            }
                            if let Some(name) = path.file_name().and_then(|n| n.to_str()) {
                                if name.starts_with('.') {
                                    continue;
                                }
                                if cfg.ignore_patterns.iter().any(|p| organizer_core::wildcard_match(p, name)) {
                                    continue;
                                }
                            }
                            let ctx = detect_context(&path);
                            if let Ok(mv) = plan_single_file(&path, &ctx, &cfg.rules, min_age) {
                                moves.push(mv);
                            }
                        }
                    }
                }
                if !moves.is_empty() {
                    let count = moves.len();
                    let report = PlanReport { moves, skipped: vec![] };
                    if apply_plan(&report, &journal_path).is_ok() && cfg.notify_on_move {
                        let daemon_tr = organizer_core::i18n::Translator::new(organizer_core::i18n::Locale::from_env());
                        notify_desktop("Canopy", &daemon_tr.t("daemon.organized_count", &[("count", &count.to_string())]));
                    }
                }
            }
        }
        thread::sleep(Duration::from_secs(2));
    }
}

fn run_native_host() -> Result<(), Box<dyn std::error::Error>> {
    let (cfg_path, journal_path) = config_paths();
    let mut stdin = io::stdin().lock();
    let mut stdout = io::stdout().lock();

    while let Some(req) = read_native_message(&mut stdin)? {
        // Her istekte guncel config.toml okunur -> GUI degisiklikleri aninda gecerli olur
        let cfg: AppConfig = toml::from_str(&fs::read_to_string(&cfg_path)?)?;
        let locale = req
            .locale
            .as_deref()
            .map(Locale::from_code)
            .unwrap_or_else(Locale::from_env);
        let tr = Translator::new(locale);

        let mut ctx = detect_context(&req.file_path);
        if req.domain.is_some() {
            ctx.domain = req.domain;
        }
        if req.source_url.is_some() {
            ctx.source_url = req.source_url;
        }

        let resp = match plan_single_file(&req.file_path, &ctx, &cfg.rules, Duration::from_secs(0)) {
            Ok(mv) => {
                let report = PlanReport {
                    moves: vec![mv.clone()],
                    skipped: vec![],
                };
                match apply_plan(&report, &journal_path) {
                    Ok(batch) => {
                        let dest = batch.moves.first().map(|m| m.dest.clone());
                        NativeResponse {
                            ok: true,
                            moved_to: dest.clone(),
                            rule_id: Some(mv.rule_id.clone()),
                            message: tr.t(
                                "action.move",
                                &[
                                    ("src", &mv.src.display().to_string()),
                                    (
                                        "dest",
                                        &dest.as_ref().map(|p| p.display().to_string()).unwrap_or_default(),
                                    ),
                                    ("rule", &mv.rule_id),
                                ],
                            ),
                        }
                    }
                    Err(e) => NativeResponse {
                        ok: false,
                        moved_to: None,
                        rule_id: None,
                        message: e.to_string(),
                    },
                }
            }
            Err(_) => NativeResponse {
                ok: true,
                moved_to: None,
                rule_id: None,
                message: tr.t("skip.no_rule", &[("file", &req.file_path.display().to_string())]),
            },
        };

        write_native_message(&mut stdout, &resp)?;
    }
    Ok(())
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    if std::env::args().any(|a| a == "--watch") {
        run_watcher()
    } else {
        run_native_host()
    }
}
