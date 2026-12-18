pub mod i18n;

use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::fs::{self, File};
use std::io::{BufReader, Read};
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

    for idx in 1..10_000 {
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
    let mut completed = Vec::new();

    for item in &plan.moves {
        if let Some(parent) = item.dest.parent() {
            fs::create_dir_all(parent)?;
        }
        let final_dest = resolve_conflict(&item.dest);
        if fs::rename(&item.src, &final_dest).is_err() {
            fs::copy(&item.src, &final_dest)?;
            fs::remove_file(&item.src)?;
        }
        completed.push(PlannedMove {
            rule_id: item.rule_id.clone(),
            src: item.src.clone(),
            dest: final_dest,
        });
    }

    let batch = JournalBatch {
        timestamp: Utc::now(),
        moves: completed,
    };

    if let Some(parent) = journal_path.parent() {
        fs::create_dir_all(parent)?;
    }
    let mut history: Vec<JournalBatch> = if journal_path.exists() {
        serde_json::from_str(&fs::read_to_string(journal_path)?)?
    } else {
        Vec::new()
    };
    history.push(batch.clone());
    fs::write(journal_path, serde_json::to_string_pretty(&history)?)?;

    Ok(batch)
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
            if fs::rename(&mv.dest, &restore_path).is_err() {
                fs::copy(&mv.dest, &restore_path)?;
                fs::remove_file(&mv.dest)?;
            }
            reverted += 1;
        }
    }

    fs::write(journal_path, serde_json::to_string_pretty(&history)?)?;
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

    for idx in 1..10_000 {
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
