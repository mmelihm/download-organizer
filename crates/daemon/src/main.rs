use organizer_core::i18n::{Locale, Translator};
use organizer_core::{
    apply_plan, plan_single_file, AppConfig, DownloadContext, ExtensionConfig, PlanReport,
};
use serde::{Deserialize, Serialize};
use std::fs;
use std::io::{self, Read, Write};
use std::net::{TcpListener, TcpStream};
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
    let len = unsafe {
        getxattr(
            c_path.as_ptr(),
            c_attr.as_ptr(),
            buf.as_mut_ptr() as *mut c_void,
            buf.len(),
        )
    };
    if len <= 0 {
        return None;
    }
    buf.truncate(len as usize);
    String::from_utf8(buf)
        .ok()
        .map(|s| s.trim_matches('\0').trim().to_string())
        .filter(|s| !s.is_empty())
}

#[cfg(not(target_os = "linux"))]
fn read_xattr_str(_path: &Path, _attr: &str) -> Option<String> {
    None
}

fn extract_domain(url: &str) -> Option<String> {
    let after_scheme = url.split("://").nth(1).unwrap_or(url);
    let host_port = after_scheme.split('/').next()?;
    let host = host_port.split(':').next()?.trim().to_lowercase();
    if host.is_empty() {
        None
    } else {
        Some(host)
    }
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

fn extension_should_skip(extension: &ExtensionConfig, domain: Option<&str>) -> bool {
    !extension.enabled
        || !extension.auto_move_on_complete
        || domain.is_some_and(|domain| {
            extension.skip_domains.iter().any(|skipped| {
                let skipped = skipped.trim().trim_start_matches('.').to_lowercase();
                let domain = domain.to_lowercase();
                !skipped.is_empty()
                    && (domain == skipped || domain.ends_with(&format!(".{skipped}")))
            })
        })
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
    #[cfg(target_os = "linux")]
    let _ = std::process::Command::new("notify-send")
        .arg("-a")
        .arg("Canopy")
        .arg("-t")
        .arg("3500")
        .arg(title)
        .arg(body)
        .spawn();
    #[cfg(not(target_os = "linux"))]
    {
        let _ = (title, body);
    }
}

fn process_request(req: NativeRequest, cfg_path: &Path, journal_path: &Path) -> NativeResponse {
    let raw = match fs::read_to_string(cfg_path) {
        Ok(r) => r,
        Err(e) => {
            return NativeResponse {
                ok: false,
                moved_to: None,
                rule_id: None,
                message: format!("config read error: {e}"),
            };
        }
    };
    let cfg: AppConfig = match toml::from_str(&raw) {
        Ok(c) => c,
        Err(e) => {
            return NativeResponse {
                ok: false,
                moved_to: None,
                rule_id: None,
                message: format!("config parse error: {e}"),
            };
        }
    };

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

    if extension_should_skip(&cfg.extension, ctx.domain.as_deref()) {
        return NativeResponse {
            ok: true,
            moved_to: None,
            rule_id: None,
            message: "Skipped by extension settings".to_string(),
        };
    }

    match plan_single_file(&req.file_path, &ctx, &cfg.rules, Duration::from_secs(0)) {
        Ok(mv) => {
            let report = PlanReport {
                moves: vec![mv.clone()],
                skipped: vec![],
            };
            match apply_plan(&report, journal_path) {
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
                                    &dest
                                        .as_ref()
                                        .map(|p| p.display().to_string())
                                        .unwrap_or_default(),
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
            message: tr.t(
                "skip.no_rule",
                &[("file", &req.file_path.display().to_string())],
            ),
        },
    }
}

fn run_watcher() -> Result<(), Box<dyn std::error::Error>> {
    let (cfg_path, journal_path) = config_paths();
    loop {
        let raw = match fs::read_to_string(&cfg_path) {
            Ok(raw) => Some(raw),
            Err(error) if error.kind() == io::ErrorKind::NotFound => None,
            Err(error) => {
                eprintln!("Canopy could not read config {}: {error}", cfg_path.display());
                None
            }
        };
        if let Some(raw) = raw {
            let cfg = match toml::from_str::<AppConfig>(&raw) {
                Ok(cfg) => Some(cfg),
                Err(error) => {
                    eprintln!("Canopy could not parse config {}: {error}", cfg_path.display());
                    None
                }
            };
            if let Some(cfg) = cfg {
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
                                if cfg
                                    .ignore_patterns
                                    .iter()
                                    .any(|p| organizer_core::wildcard_match(p, name))
                                {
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
                    let report = PlanReport {
                        moves,
                        skipped: vec![],
                    };
                    match apply_plan(&report, &journal_path) {
                        Ok(_) if cfg.notify_on_move => {
                            let daemon_tr = organizer_core::i18n::Translator::new(
                                organizer_core::i18n::Locale::from_env(),
                            );
                            notify_desktop(
                                "Canopy",
                                &daemon_tr.t("daemon.organized_count", &[("count", &count.to_string())]),
                            );
                        }
                        Ok(_) => {}
                        Err(error) => eprintln!("Canopy could not apply watcher plan: {error}"),
                    }
                }
            }
        }
        thread::sleep(Duration::from_secs(2));
    }
}

fn write_http_response(
    stream: &mut TcpStream,
    status: &str,
    content_type: &str,
    body: &str,
) -> io::Result<()> {
    let response = format!(
        "HTTP/1.1 {status}\r\n\
         Content-Type: {content_type}\r\n\
         Content-Length: {}\r\n\
         Access-Control-Allow-Origin: *\r\n\
         Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n\
         Access-Control-Allow-Headers: Content-Type\r\n\
         Connection: close\r\n\r\n\
         {body}",
        body.len()
    );
    stream.write_all(response.as_bytes())?;
    stream.flush()
}

fn handle_bridge_client(mut stream: TcpStream, cfg_path: &Path, journal_path: &Path) {
    let _ = stream.set_read_timeout(Some(Duration::from_secs(5)));
    let mut buf = vec![0u8; 65536];
    let n = match stream.read(&mut buf) {
        Ok(n) if n > 0 => n,
        _ => return,
    };
    let req_text = String::from_utf8_lossy(&buf[..n]);
    let mut lines = req_text.lines();
    let request_line = lines.next().unwrap_or("");
    let mut parts = request_line.split_whitespace();
    let method = parts.next().unwrap_or("");
    let path = parts.next().unwrap_or("/");

    if method == "OPTIONS" {
        let _ = write_http_response(&mut stream, "204 No Content", "text/plain", "");
        return;
    }

    if method == "GET" && path == "/status" {
        let body = format!(
            r#"{{"ok":true,"service":"canopy-daemon","arch":"{}","os":"{}","version":"{}"}}"#,
            std::env::consts::ARCH,
            std::env::consts::OS,
            env!("CARGO_PKG_VERSION")
        );
        let _ = write_http_response(&mut stream, "200 OK", "application/json", &body);
        return;
    }

    if method == "GET" && path == "/rules" {
        let body = fs::read_to_string(cfg_path)
            .ok()
            .and_then(|raw| toml::from_str::<AppConfig>(&raw).ok())
            .and_then(|cfg| serde_json::to_string(&cfg.rules).ok())
            .unwrap_or_else(|| "[]".to_string());
        let _ = write_http_response(&mut stream, "200 OK", "application/json", &body);
        return;
    }

    if method == "POST" && path == "/organize" {
        let body_start = req_text
            .find("\r\n\r\n")
            .map(|i| i + 4)
            .or_else(|| req_text.find("\n\n").map(|i| i + 2))
            .unwrap_or(req_text.len());
        let body_slice = &req_text[body_start..];
        match serde_json::from_str::<NativeRequest>(body_slice) {
            Ok(req) => {
                let resp = process_request(req, cfg_path, journal_path);
                let json = serde_json::to_string(&resp)
                    .unwrap_or_else(|e| format!(r#"{{"ok":false,"message":"{e}"}}"#));
                let _ = write_http_response(&mut stream, "200 OK", "application/json", &json);
            }
            Err(e) => {
                let err = format!(r#"{{"ok":false,"message":"invalid json: {e}"}}"#);
                let _ = write_http_response(&mut stream, "400 Bad Request", "application/json", &err);
            }
        }
        return;
    }

    let _ = write_http_response(
        &mut stream,
        "404 Not Found",
        "application/json",
        r#"{"ok":false,"message":"not found"}"#,
    );
}

fn run_http_bridge(port: u16) -> Result<(), Box<dyn std::error::Error>> {
    let (cfg_path, journal_path) = config_paths();
    let addr = format!("127.0.0.1:{port}");
    let listener = TcpListener::bind(&addr)?;
    eprintln!("Canopy HTTP bridge listening on http://{addr}");
    for incoming in listener.incoming() {
        if let Ok(stream) = incoming {
            handle_bridge_client(stream, &cfg_path, &journal_path);
        }
    }
    Ok(())
}

fn run_native_host() -> Result<(), Box<dyn std::error::Error>> {
    let (cfg_path, journal_path) = config_paths();
    let mut stdin = io::stdin().lock();
    let mut stdout = io::stdout().lock();

    while let Some(req) = read_native_message(&mut stdin)? {
        let resp = process_request(req, &cfg_path, &journal_path);
        write_native_message(&mut stdout, &resp)?;
    }
    Ok(())
}

fn parse_port_arg(args: &[String]) -> u16 {
    args.windows(2)
        .find(|w| w[0] == "--port")
        .and_then(|w| w[1].parse::<u16>().ok())
        .unwrap_or(19742)
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let args: Vec<String> = std::env::args().collect();
    if args.iter().any(|a| a == "--bridge") {
        let port = parse_port_arg(&args);
        run_http_bridge(port)
    } else if args.iter().any(|a| a == "--watch") {
        run_watcher()
    } else {
        run_native_host()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn extension_settings_gate_moves_and_match_domain_boundaries() {
        let mut extension = ExtensionConfig::default();
        extension.skip_domains = vec!["example.com".into()];
        assert!(extension_should_skip(&extension, Some("files.example.com")));
        assert!(!extension_should_skip(&extension, Some("notexample.com")));

        extension.enabled = false;
        assert!(extension_should_skip(&extension, None));
    }
}
