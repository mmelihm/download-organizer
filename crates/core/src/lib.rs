pub mod i18n;

use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::fs::{self, File, OpenOptions};
use std::io::{self, BufReader, Read, Write};
use std::path::{Path, PathBuf};
use std::time::{Duration, SystemTime};
use thiserror::Error;

#[derive(Debug, Error)]
pub enum OrganizerError {
    #[error("IO error: {0}")]
    Io(#[from] std::io::Error),
    #[error("JSON error: {0}")]
    Json(#[from] serde_json::Error),
    #[error("TOML parse error: {0}")]
    TomlDe(#[from] toml::de::Error),
    #[error("TOML serialize error: {0}")]
    TomlSer(#[from] toml::ser::Error),
    #[error("No recorded operations found to undo")]
    EmptyJournal,
    #[error("File operation failed ({operation}); rollback failed ({rollback})")]
    PartialApply { operation: String, rollback: String },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ExtensionConfig {
    #[serde(default = "default_ext_enabled")]
    pub enabled: bool,
    #[serde(default = "default_ext_auto_move")]
    pub auto_move_on_complete: bool,
    #[serde(default)]
    pub skip_domains: Vec<String>,
}

fn default_ext_enabled() -> bool { true }
fn default_ext_auto_move() -> bool { true }

impl Default for ExtensionConfig {
    fn default() -> Self {
        Self {
            enabled: true,
            auto_move_on_complete: true,
            skip_domains: Vec::new(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AppConfig {
    pub locale: String,
    pub source_dir: PathBuf,
    #[serde(default)]
    pub extra_dirs: Vec<PathBuf>,
    #[serde(default)]
    pub ignore_patterns: Vec<String>,
    #[serde(default = "default_notify")]
    pub notify_on_move: bool,
    #[serde(default)]
    pub extension: ExtensionConfig,
    pub stability_wait_secs: u64,
    pub rules: Vec<Rule>,
}

fn default_notify() -> bool {
    true
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Rule {
    pub id: String,
    #[serde(default = "default_priority")]
    pub priority: i32,
    #[serde(default)]
    pub extensions: Vec<String>,
    #[serde(default)]
    pub name_contains: Vec<String>,
    #[serde(default)]
    pub exclude_keywords: Vec<String>,
    #[serde(default)]
    pub domains: Vec<String>,
    #[serde(default)]
    pub exclude_domains: Vec<String>,
    #[serde(default)]
    pub pattern: Option<String>,
    #[serde(default)]
    pub rename_template: Option<String>,
    #[serde(default)]
    pub min_size_mb: Option<f64>,
    #[serde(default)]
    pub min_age_days: Option<u64>,
    pub target_dir: PathBuf,
}

fn default_priority() -> i32 {
    50
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct DownloadContext {
    pub domain: Option<String>,
    pub source_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PlannedMove {
    pub rule_id: String,
    pub src: PathBuf,
    pub dest: PathBuf,
}

#[derive(Debug, Clone)]
pub enum SkipReason {
    TempDownload,
    UnstableFile,
    NoMatchingRule,
}

#[derive(Debug, Clone)]
pub struct PlanReport {
    pub moves: Vec<PlannedMove>,
    pub skipped: Vec<(PathBuf, SkipReason)>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct JournalBatch {
    pub timestamp: DateTime<Utc>,
    pub moves: Vec<PlannedMove>,
}

#[derive(Debug, Clone)]
pub struct DuplicateGroup {
    pub size: u64,
    pub keep: PathBuf,
    pub duplicates: Vec<PathBuf>,
}

const TEMP_EXTENSIONS: &[&str] = &["crdownload", "part", "tmp", "download", "opdownload"];

pub fn is_temp_download(path: &Path) -> bool {
    path.extension()
        .and_then(|e| e.to_str())
        .map(|ext| TEMP_EXTENSIONS.contains(&ext.to_lowercase().as_str()))
        .unwrap_or(false)
}

pub fn is_file_stable(path: &Path, min_age: Duration) -> bool {
    let Ok(meta) = fs::metadata(path) else { return false };
    let Ok(modified) = meta.modified() else { return false };
    let Ok(elapsed) = SystemTime::now().duration_since(modified) else { return false };
    elapsed >= min_age
}

pub fn resolve_conflict(dest: &Path) -> PathBuf {
    if !dest.exists() {
        return dest.to_path_buf();
    }
    let parent = dest.parent().unwrap_or_else(|| Path::new("."));
    let stem = dest.file_stem().and_then(|s| s.to_str()).unwrap_or("file");
    let ext = dest.extension().and_then(|e| e.to_str());

    for idx in 1..=u64::MAX {
        let candidate_name = match ext {
            Some(e) => format!("{stem} ({idx}).{e}"),
            None => format!("{stem} ({idx})"),
        };
        let candidate = parent.join(candidate_name);
        if !candidate.exists() {
            return candidate;
        }
    }
    dest.to_path_buf()
}


pub fn wildcard_match(pattern: &str, text: &str) -> bool {
    let pat = pattern.to_lowercase();
    let txt = text.to_lowercase();
    if pat.is_empty() {
        return true;
    }
    let parts: Vec<&str> = pat.split('*').collect();
    if parts.len() == 1 {
        return txt.contains(&pat);
    }
    let mut pos = 0usize;
    for (i, part) in parts.iter().enumerate() {
        if part.is_empty() {
            continue;
        }
        if i == 0 && !txt.starts_with(part) {
            return false;
        }
        if let Some(found) = txt[pos..].find(part) {
            pos += found + part.len();
        } else {
            return false;
        }
    }
    if let Some(last) = parts.last() {
        if !last.is_empty() && !txt.ends_with(last) {
            return false;
        }
    }
    true
}

pub fn render_template(template: &str, path: &Path, ctx: &DownloadContext) -> String {
    let now = chrono::Local::now();
    let stem = path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("file");
    let ext = path
        .extension()
        .and_then(|s| s.to_str())
        .unwrap_or("");
    let domain = ctx.domain.as_deref().unwrap_or("local");

    template
        .replace("{year}", &now.format("%Y").to_string())
        .replace("{month}", &now.format("%m").to_string())
        .replace("{day}", &now.format("%d").to_string())
        .replace("{date}", &now.format("%Y-%m-%d").to_string())
        .replace("{domain}", domain)
        .replace("{stem}", stem)
        .replace("{ext}", ext)
}

pub fn resolve_rule_destination(path: &Path, ctx: &DownloadContext, rule: &Rule) -> PathBuf {
    let rendered_dir = PathBuf::from(render_template(
        &rule.target_dir.to_string_lossy(),
        path,
        ctx,
    ));
    let file_name = match &rule.rename_template {
        Some(tpl) if !tpl.trim().is_empty() => {
            let mut name = render_template(tpl.trim(), path, ctx);
            if !name.contains('.') {
                if let Some(ext) = path.extension().and_then(|e| e.to_str()) {
                    if !ext.is_empty() {
                        name.push('.');
                        name.push_str(ext);
                    }
                }
            }
            std::ffi::OsString::from(name)
        }
        _ => path
            .file_name()
            .map(|n| n.to_os_string())
            .unwrap_or_else(|| std::ffi::OsString::from("file")),
    };
    resolve_conflict(&rendered_dir.join(file_name))
}

pub fn match_rule<'a>(path: &Path, ctx: &DownloadContext, rules: &'a [Rule]) -> Option<&'a Rule> {
    let file_name = path.file_name()?.to_str()?.to_lowercase();
    let ext = path.extension().and_then(|e| e.to_str()).map(|s| s.to_lowercase());

    let mut ordered: Vec<&'a Rule> = rules.iter().collect();
    ordered.sort_by(|a, b| b.priority.cmp(&a.priority));

    ordered.into_iter().find(|rule| {
        let excluded_kw = rule
            .exclude_keywords
            .iter()
            .any(|kw| !kw.trim().is_empty() && file_name.contains(&kw.to_lowercase()));
        if excluded_kw {
            return false;
        }

        let excluded_dom = ctx.domain.as_ref().is_some_and(|d| {
            rule.exclude_domains
                .iter()
                .any(|ed| d.eq_ignore_ascii_case(ed) || d.ends_with(&format!(".{ed}")))
        });
        if excluded_dom {
            return false;
        }
        let ext_ok = rule.extensions.is_empty()
            || ext
                .as_ref()
                .is_some_and(|e| rule.extensions.iter().any(|r| r.eq_ignore_ascii_case(e)));

        let name_ok = rule.name_contains.is_empty()
            || rule
                .name_contains
                .iter()
                .any(|kw| file_name.contains(&kw.to_lowercase()));

        let domain_ok = rule.domains.is_empty()
            || ctx.domain.as_ref().is_some_and(|d| {
                rule.domains
                    .iter()
                    .any(|rd| d.eq_ignore_ascii_case(rd) || d.ends_with(&format!(".{rd}")))
            });

        let pattern_ok = rule
            .pattern
            .as_deref()
            .map(|p| wildcard_match(p, &file_name))
            .unwrap_or(true);

        let size_ok = rule
            .min_size_mb
            .map(|min_mb| {
                fs::metadata(path)
                    .map(|m| (m.len() as f64) / (1024.0 * 1024.0) >= min_mb)
                    .unwrap_or(false)
            })
            .unwrap_or(true);

        let age_ok = rule
            .min_age_days
            .map(|days| is_file_stable(path, Duration::from_secs(days.saturating_mul(86_400))))
            .unwrap_or(true);

        let has_criteria = !rule.extensions.is_empty()
            || !rule.name_contains.is_empty()
            || !rule.domains.is_empty()
            || rule.pattern.as_deref().is_some_and(|p| !p.trim().is_empty());
        has_criteria && ext_ok && name_ok && domain_ok && pattern_ok && size_ok && age_ok
    })
}

pub fn plan_single_file(
    path: &Path,
    ctx: &DownloadContext,
    rules: &[Rule],
    min_age: Duration,
) -> Result<PlannedMove, SkipReason> {
    if is_temp_download(path) {
        return Err(SkipReason::TempDownload);
    }
    if !is_file_stable(path, min_age) {
        return Err(SkipReason::UnstableFile);
    }
    let rule = match_rule(path, ctx, rules).ok_or(SkipReason::NoMatchingRule)?;
    let _ = path.file_name().ok_or(SkipReason::NoMatchingRule)?;
    let safe_dest = resolve_rule_destination(path, ctx, rule);
    Ok(PlannedMove {
        rule_id: rule.id.clone(),
        src: path.to_path_buf(),
        dest: safe_dest,
    })
}

pub fn build_plan(
    source_dir: &Path,
    rules: &[Rule],
    min_age: Duration,
) -> Result<PlanReport, OrganizerError> {
    build_plan_with_folders(source_dir, rules, min_age, false)
}

pub fn build_plan_with_folders(
    source_dir: &Path,
    rules: &[Rule],
    min_age: Duration,
    include_folders: bool,
) -> Result<PlanReport, OrganizerError> {
    let mut moves = Vec::new();
    let mut skipped = Vec::new();
    let protected_dirs: Vec<PathBuf> = rules.iter().map(|r| r.target_dir.clone()).collect();

    for entry in fs::read_dir(source_dir)? {
        let entry = entry?;
        let path = entry.path();
        let name = path.file_name().and_then(|n| n.to_str()).unwrap_or("");
        if name.starts_with('.') {
            continue;
        }
        if path.is_dir() {
            if !include_folders {
                continue;
            }
            let is_protected = protected_dirs
                .iter()
                .any(|p| p == &path || p.starts_with(&path))
                || name == "Folders";
            if is_protected {
                continue;
            }
            let dest = resolve_conflict(&source_dir.join("Folders").join(name));
            moves.push(PlannedMove {
                rule_id: "folders".to_string(),
                src: path,
                dest,
            });
            continue;
        }
        if !path.is_file() {
            continue;
        }
        let ctx = DownloadContext::default();
        match plan_single_file(&path, &ctx, rules, min_age) {
            Ok(mv) => moves.push(mv),
            Err(reason) => skipped.push((path, reason)),
        }
    }

    Ok(PlanReport { moves, skipped })
}

pub fn apply_plan(plan: &PlanReport, journal_path: &Path) -> Result<JournalBatch, OrganizerError> {
    let mut history: Vec<JournalBatch> = if journal_path.exists() {
        serde_json::from_str(&fs::read_to_string(journal_path)?)?
    } else {
        Vec::new()
    };

    fs::create_dir_all(parent_dir(journal_path))?;

    let mut completed = Vec::new();
    let apply_result = (|| -> Result<(), OrganizerError> {
        for item in &plan.moves {
            if let Some(parent) = item.dest.parent() {
                fs::create_dir_all(parent)?;
            }
            let final_dest = resolve_conflict(&item.dest);
            move_path(&item.src, &final_dest)?;
            completed.push(PlannedMove {
                rule_id: item.rule_id.clone(),
                src: item.src.clone(),
                dest: final_dest,
            });
        }
        Ok(())
    })();

    if let Err(operation_error) = apply_result {
        if let Err(rollback_error) = rollback_moves(&completed) {
            return Err(OrganizerError::PartialApply {
                operation: operation_error.to_string(),
                rollback: rollback_error,
            });
        }
        return Err(operation_error);
    }

    let batch = JournalBatch {
        timestamp: Utc::now(),
        moves: completed,
    };
    history.push(batch.clone());
    if let Err(operation_error) = write_journal(journal_path, &history) {
        if let Err(rollback_error) = rollback_moves(&batch.moves) {
            return Err(OrganizerError::PartialApply {
                operation: operation_error.to_string(),
                rollback: rollback_error,
            });
        }
        return Err(operation_error);
    }

    Ok(batch)
}

fn move_path(src: &Path, dest: &Path) -> io::Result<()> {
    if src.is_dir() {
        if dest.exists() {
            return Err(io::Error::new(
                io::ErrorKind::AlreadyExists,
                format!("destination already exists: {}", dest.display()),
            ));
        }
        return fs::rename(src, dest);
    }

    match fs::hard_link(src, dest) {
        Ok(()) => {
            if let Err(error) = fs::remove_file(src) {
                return Err(remove_partial_destination(dest, error));
            }
            return Ok(());
        }
        Err(error) if error.kind() == io::ErrorKind::AlreadyExists => return Err(error),
        Err(_) => {}
    }

    let mut source = File::open(src)?;
    let mut destination = OpenOptions::new().write(true).create_new(true).open(dest)?;
    let copy_result = (|| -> io::Result<()> {
        io::copy(&mut source, &mut destination)?;
        destination.sync_all()?;
        fs::set_permissions(dest, fs::metadata(src)?.permissions())?;
        Ok(())
    })();
    drop(destination);

    if let Err(error) = copy_result {
        return Err(remove_partial_destination(dest, error));
    }
    if let Err(error) = fs::remove_file(src) {
        return Err(remove_partial_destination(dest, error));
    }
    Ok(())
}

fn parent_dir(path: &Path) -> &Path {
    path.parent()
        .filter(|parent| !parent.as_os_str().is_empty())
        .unwrap_or_else(|| Path::new("."))
}

fn remove_partial_destination(dest: &Path, cause: io::Error) -> io::Error {
    match fs::remove_file(dest) {
        Ok(()) => cause,
        Err(cleanup) => io::Error::other(format!(
            "{cause}; also failed to remove partial destination {}: {cleanup}",
            dest.display()
        )),
    }
}

fn rollback_moves(moves: &[PlannedMove]) -> Result<(), String> {
    let mut failures = Vec::new();
    for item in moves.iter().rev() {
        if !item.dest.exists() {
            failures.push(format!("rollback source is missing: {}", item.dest.display()));
            continue;
        }

        let restore_path = resolve_conflict(&item.src);
        if let Err(error) = fs::create_dir_all(parent_dir(&restore_path)) {
            failures.push(format!("{}: {error}", restore_path.display()));
            continue;
        }
        if let Err(error) = move_path(&item.dest, &restore_path) {
            failures.push(format!("{}: {error}", restore_path.display()));
        }
    }

    if failures.is_empty() {
        Ok(())
    } else {
        Err(failures.join("; "))
    }
}

fn write_journal(journal_path: &Path, history: &[JournalBatch]) -> Result<(), OrganizerError> {
    static NEXT_TEMP_FILE: std::sync::atomic::AtomicU64 =
        std::sync::atomic::AtomicU64::new(0);

    let parent = parent_dir(journal_path);
    fs::create_dir_all(parent)?;
    let data = serde_json::to_vec_pretty(history)?;
    let file_name = journal_path
        .file_name()
        .unwrap_or_else(|| std::ffi::OsStr::new("journal"));
    let serial = NEXT_TEMP_FILE.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
    let temp_path = parent.join(format!(
        ".{}.{}.{}.tmp",
        file_name.to_string_lossy(),
        std::process::id(),
        serial
    ));

    let write_result = (|| -> Result<(), OrganizerError> {
        let mut file = OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(&temp_path)?;
        file.write_all(&data)?;
        file.sync_all()?;
        drop(file);
        replace_journal(&temp_path, journal_path, serial)?;
        Ok(())
    })();

    if write_result.is_err() && temp_path.exists() {
        fs::remove_file(&temp_path)?;
    }
    write_result
}

#[cfg(not(windows))]
fn replace_journal(temp_path: &Path, journal_path: &Path, _serial: u64) -> io::Result<()> {
    fs::rename(temp_path, journal_path)
}

#[cfg(windows)]
fn replace_journal(temp_path: &Path, journal_path: &Path, serial: u64) -> io::Result<()> {
    if !journal_path.exists() {
        return fs::rename(temp_path, journal_path);
    }

    let parent = parent_dir(journal_path);
    let file_name = journal_path
        .file_name()
        .unwrap_or_else(|| std::ffi::OsStr::new("journal"));
    let backup_path = parent.join(format!(
        ".{}.{}.{}.bak",
        file_name.to_string_lossy(),
        std::process::id(),
        serial
    ));
    fs::rename(journal_path, &backup_path)?;
    match fs::rename(temp_path, journal_path) {
        Ok(()) => {
            let _ = fs::remove_file(backup_path);
            Ok(())
        }
        Err(error) => {
            if let Err(restore_error) = fs::rename(&backup_path, journal_path) {
                return Err(io::Error::other(format!(
                    "{error}; failed to restore previous journal: {restore_error}"
                )));
            }
            Err(error)
        }
    }
}

pub fn undo_last(journal_path: &Path) -> Result<usize, OrganizerError> {
    if !journal_path.exists() {
        return Err(OrganizerError::EmptyJournal);
    }
    let mut history: Vec<JournalBatch> = serde_json::from_str(&fs::read_to_string(journal_path)?)?;
    let last = history.pop().ok_or(OrganizerError::EmptyJournal)?;

    let mut reverted = 0;
    for mv in last.moves.iter().rev() {
        if mv.dest.exists() {
            let restore_path = resolve_conflict(&mv.src);
            fs::create_dir_all(parent_dir(&restore_path))?;
            move_path(&mv.dest, &restore_path)?;
            reverted += 1;
        }
    }

    write_journal(journal_path, &history)?;
    Ok(reverted)
}

fn hash_file_blake3(path: &Path) -> Result<blake3::Hash, OrganizerError> {
    let file = File::open(path)?;
    let mut reader = BufReader::new(file);
    let mut hasher = blake3::Hasher::new();
    let mut buf = [0u8; 65536];
    loop {
        let n = reader.read(&mut buf)?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    Ok(hasher.finalize())
}

pub fn find_duplicates(dir: &Path) -> Result<Vec<DuplicateGroup>, OrganizerError> {
    let mut by_size: HashMap<u64, Vec<PathBuf>> = HashMap::new();
    for entry in fs::read_dir(dir)? {
        let entry = entry?;
        let path = entry.path();
        if path.is_file() && !is_temp_download(&path) {
            if let Ok(meta) = fs::metadata(&path) {
                if meta.len() > 0 {
                    by_size.entry(meta.len()).or_default().push(path);
                }
            }
        }
    }

    let mut groups = Vec::new();
    for (size, paths) in by_size {
        if paths.len() < 2 {
            continue;
        }
        let mut by_hash: HashMap<[u8; 32], Vec<PathBuf>> = HashMap::new();
        for p in paths {
            if let Ok(h) = hash_file_blake3(&p) {
                by_hash.entry(*h.as_bytes()).or_default().push(p);
            }
        }
        for (_, mut same) in by_hash {
            if same.len() > 1 {
                same.sort_by_key(|p| {
                    p.file_name()
                        .and_then(|n| n.to_str())
                        .map(|s| s.len())
                        .unwrap_or(usize::MAX)
                });
                let keep = same.remove(0);
                groups.push(DuplicateGroup {
                    size,
                    keep,
                    duplicates: same,
                });
            }
        }
    }
    Ok(groups)
}


pub fn folder_matches_course_context(path: &Path) -> bool {
    let course_tokens = [
        "ders", "dersler", "modul", "diferansiyel", "metrik",
        "esogu", "matbil", "calculus", "hafta", "vize", "final", "slayt"
    ];
    let lower_path = path.to_string_lossy().to_lowercase();
    course_tokens.iter().any(|t| lower_path.contains(t))
}

pub fn reorganize_existing_files(
    root: &Path,
    rules: &[Rule],
    min_age: Duration,
    journal_path: &Path,
) -> Result<PlanReport, OrganizerError> {
    let mut moves = Vec::new();
    let mut skipped = Vec::new();
    let mut stack = vec![root.to_path_buf()];

    while let Some(dir) = stack.pop() {
        let Ok(entries) = fs::read_dir(&dir) else { continue; };
        for entry in entries.flatten() {
            let path = entry.path();
            if path.is_dir() {
                if let Some(name) = path.file_name().and_then(|n| n.to_str()) {
                    if !name.starts_with('.') {
                        stack.push(path);
                    }
                }
                continue;
            }
            if !path.is_file() { continue; }
            if let Some(name) = path.file_name().and_then(|n| n.to_str()) {
                if name.starts_with('.') { continue; }
            }
            let mut ctx = DownloadContext {
                source_url: None,
                domain: None,
            };
            if folder_matches_course_context(&path) {
                ctx.domain = Some("course-folder".to_string());
            }
            match plan_single_file(&path, &ctx, rules, min_age) {
                Ok(mv) => {
                    if mv.src != mv.dest {
                        moves.push(mv);
                    }
                }
                Err(reason) => skipped.push((path, reason)),
            }
        }
    }

    let report = PlanReport { moves, skipped };
    apply_plan(&report, journal_path)?;
    Ok(report)
}

pub fn is_transient_download(path: &Path) -> bool {
    let transient_exts = ["part", "crdownload", "tmp", "download", "opdownload"];
    if let Some(ext) = path.extension().and_then(|e| e.to_str()).map(|s| s.to_lowercase()) {
        if transient_exts.contains(&ext.as_str()) {
            return true;
        }
    }
    if let Some(name) = path.file_name().and_then(|n| n.to_str()).map(|s| s.to_lowercase()) {
        if name.starts_with(".~") || name.ends_with(".tmp") {
            return true;
        }
    }
    false
}

pub fn resolve_conflict_path(target: &Path) -> PathBuf {
    if !target.exists() {
        return target.to_path_buf();
    }
    let parent = target.parent().map(Path::to_path_buf).unwrap_or_default();
    let stem = target
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("file");
    let ext = target.extension().and_then(|e| e.to_str());

    for idx in 1..=u64::MAX {
        let candidate_name = match ext {
            Some(e) if !e.is_empty() => format!("{stem} ({idx}).{e}"),
            _ => format!("{stem} ({idx})"),
        };
        let candidate = parent.join(candidate_name);
        if !candidate.exists() {
            return candidate;
        }
    }
    target.to_path_buf()
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicU64, Ordering};

    struct TestDir(PathBuf);

    impl TestDir {
        fn new() -> Self {
            static NEXT_DIR: AtomicU64 = AtomicU64::new(0);
            let path = std::env::temp_dir().join(format!(
                "canopy-core-test-{}-{}",
                std::process::id(),
                NEXT_DIR.fetch_add(1, Ordering::Relaxed)
            ));
            fs::create_dir_all(&path).unwrap();
            Self(path)
        }
    }

    impl Drop for TestDir {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    #[test]
    fn apply_plan_rolls_back_completed_moves_when_later_move_fails() {
        let temp = TestDir::new();
        let source = temp.0.join("first.txt");
        let missing_source = temp.0.join("missing.txt");
        let destination = temp.0.join("organized");
        let journal = temp.0.join("journal.json");
        fs::write(&source, b"preserve me").unwrap();

        let report = PlanReport {
            moves: vec![
                PlannedMove {
                    rule_id: "text".into(),
                    src: source.clone(),
                    dest: destination.join("first.txt"),
                },
                PlannedMove {
                    rule_id: "text".into(),
                    src: missing_source,
                    dest: destination.join("missing.txt"),
                },
            ],
            skipped: Vec::new(),
        };

        assert!(apply_plan(&report, &journal).is_err());
        assert_eq!(fs::read(&source).unwrap(), b"preserve me");
        assert!(!destination.join("first.txt").exists());
        assert!(!journal.exists());
    }

    #[test]
    fn conflict_resolution_does_not_fall_back_to_an_existing_destination() {
        let temp = TestDir::new();
        let destination = temp.0.join("file.txt");
        fs::write(&destination, b"original").unwrap();
        for index in 1..10_000 {
            fs::write(temp.0.join(format!("file ({index}).txt")), b"occupied").unwrap();
        }

        assert_eq!(
            resolve_conflict(&destination),
            temp.0.join("file (10000).txt")
        );
    }
}
