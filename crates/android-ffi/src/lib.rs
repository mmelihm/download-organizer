use organizer_core::{
    apply_plan, build_plan, find_duplicates, plan_single_file, undo_last, AppConfig,
    DownloadContext, ExtensionConfig, PlanReport, Rule, SkipReason,
};
use serde::Serialize;
use std::path::{Path, PathBuf};
use std::time::Duration;

#[derive(Debug, Serialize)]
pub struct MoveDto {
    pub rule_id: String,
    pub src: String,
    pub dest: String,
}

#[derive(Debug, Serialize)]
pub struct SkippedDto {
    pub path: String,
    pub reason: String,
}

#[derive(Debug, Serialize)]
pub struct PlanResponseDto {
    pub ok: bool,
    pub moves: Vec<MoveDto>,
    pub skipped: Vec<SkippedDto>,
    pub error: Option<String>,
}

#[derive(Debug, Serialize)]
pub struct ApplyResponseDto {
    pub ok: bool,
    pub moved_count: usize,
    pub moves: Vec<MoveDto>,
    pub error: Option<String>,
}

#[derive(Debug, Serialize)]
pub struct SingleOrganizeResponseDto {
    pub ok: bool,
    pub moved: bool,
    pub rule_id: Option<String>,
    pub dest: Option<String>,
    pub reason: Option<String>,
    pub error: Option<String>,
}

#[derive(Debug, Serialize)]
pub struct UndoResponseDto {
    pub ok: bool,
    pub reverted_count: usize,
    pub error: Option<String>,
}

#[derive(Debug, Serialize)]
pub struct DuplicateGroupDto {
    pub size: u64,
    pub keep: String,
    pub duplicates: Vec<String>,
}

#[derive(Debug, Serialize)]
pub struct DuplicatesResponseDto {
    pub ok: bool,
    pub groups: Vec<DuplicateGroupDto>,
    pub error: Option<String>,
}

fn to_json<T: Serialize>(value: &T) -> String {
    serde_json::to_string(value).unwrap_or_else(|e| {
        format!(r#"{{"ok":false,"error":"serialization error: {}"}}"#, e)
    })
}

fn skip_reason_str(reason: &SkipReason) -> &'static str {
    match reason {
        SkipReason::TempDownload => "temp_download",
        SkipReason::UnstableFile => "unstable_file",
        SkipReason::NoMatchingRule => "no_matching_rule",
    }
}

pub fn default_android_config_toml(downloads_dir: &str) -> String {
    let base = PathBuf::from(downloads_dir);
    let cfg = AppConfig {
        locale: "auto".to_string(),
        source_dir: base.clone(),
        extra_dirs: vec![],
        ignore_patterns: vec![],
        notify_on_move: true,
        extension: ExtensionConfig::default(),
        stability_wait_secs: 3,
        rules: vec![
            Rule {
                id: "courses".to_string(),
                priority: 90,
                extensions: vec!["pdf".into(), "docx".into(), "pptx".into()],
                name_contains: vec![
                    "modul".into(),
                    "diferansiyel".into(),
                    "metrik".into(),
                    "ders".into(),
                    "sinav".into(),
                    "esogu".into(),
                    "matbil".into(),
                    "calculus".into(),
                ],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Documents/Dersler"),
            },
            Rule {
                id: "ai_whatsapp_images".to_string(),
                priority: 85,
                extensions: vec!["png".into(), "jpg".into(), "jpeg".into(), "webp".into()],
                name_contains: vec!["gemini".into(), "whatsapp".into(), "generated".into()],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Images/AI & WhatsApp"),
            },
            Rule {
                id: "github_releases".to_string(),
                priority: 80,
                extensions: vec![],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec!["github.com".into(), "githubusercontent.com".into()],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("GitHub"),
            },
            Rule {
                id: "android_packages".to_string(),
                priority: 75,
                extensions: vec!["apk".into(), "apks".into(), "xapk".into(), "aab".into()],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Packages/APK"),
            },
            Rule {
                id: "archives".to_string(),
                priority: 60,
                extensions: vec!["zip".into(), "tar".into(), "gz".into(), "7z".into(), "rar".into()],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Archives"),
            },
            Rule {
                id: "documents".to_string(),
                priority: 50,
                extensions: vec![
                    "pdf".into(),
                    "docx".into(),
                    "xlsx".into(),
                    "pptx".into(),
                    "txt".into(),
                    "csv".into(),
                ],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Documents"),
            },
            Rule {
                id: "images".to_string(),
                priority: 45,
                extensions: vec!["png".into(), "jpg".into(), "jpeg".into(), "webp".into(), "svg".into()],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Images"),
            },
            Rule {
                id: "media".to_string(),
                priority: 40,
                extensions: vec![
                    "mp3".into(),
                    "wav".into(),
                    "flac".into(),
                    "ogg".into(),
                    "mp4".into(),
                    "mkv".into(),
                    "webm".into(),
                    "avi".into(),
                ],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Media"),
            },
            Rule {
                id: "packages".to_string(),
                priority: 35,
                extensions: vec!["deb".into(), "appimage".into(), "iso".into(), "sh".into(), "img".into()],
                name_contains: vec![],
                exclude_keywords: vec![],
                domains: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: base.join("Packages"),
            },
        ],
    };
    toml::to_string_pretty(&cfg).unwrap_or_default()
}

pub fn plan_files_json(source_dir: &str, config_toml: &str) -> String {
    let cfg: AppConfig = match toml::from_str(config_toml) {
        Ok(c) => c,
        Err(e) => {
            return to_json(&PlanResponseDto {
                ok: false,
                moves: vec![],
                skipped: vec![],
                error: Some(format!("config parse error: {e}")),
            });
        }
    };
    let dir = if source_dir.trim().is_empty() {
        cfg.source_dir.as_path()
    } else {
        Path::new(source_dir)
    };
    match build_plan(dir, &cfg.rules, Duration::from_secs(cfg.stability_wait_secs)) {
        Ok(report) => to_json(&PlanResponseDto {
            ok: true,
            moves: report
                .moves
                .into_iter()
                .map(|m| MoveDto {
                    rule_id: m.rule_id,
                    src: m.src.to_string_lossy().to_string(),
                    dest: m.dest.to_string_lossy().to_string(),
                })
                .collect(),
            skipped: report
                .skipped
                .into_iter()
                .map(|(p, r)| SkippedDto {
                    path: p.to_string_lossy().to_string(),
                    reason: skip_reason_str(&r).to_string(),
                })
                .collect(),
            error: None,
        }),
        Err(e) => to_json(&PlanResponseDto {
            ok: false,
            moves: vec![],
            skipped: vec![],
            error: Some(e.to_string()),
        }),
    }
}

pub fn apply_plan_json(source_dir: &str, config_toml: &str, journal_path: &str) -> String {
    let cfg: AppConfig = match toml::from_str(config_toml) {
        Ok(c) => c,
        Err(e) => {
            return to_json(&ApplyResponseDto {
                ok: false,
                moved_count: 0,
                moves: vec![],
                error: Some(format!("config parse error: {e}")),
            });
        }
    };
    let dir = if source_dir.trim().is_empty() {
        cfg.source_dir.as_path()
    } else {
        Path::new(source_dir)
    };
    let report = match build_plan(dir, &cfg.rules, Duration::from_secs(cfg.stability_wait_secs)) {
        Ok(r) => r,
        Err(e) => {
            return to_json(&ApplyResponseDto {
                ok: false,
                moved_count: 0,
                moves: vec![],
                error: Some(e.to_string()),
            });
        }
    };
    if report.moves.is_empty() {
        return to_json(&ApplyResponseDto {
            ok: true,
            moved_count: 0,
            moves: vec![],
            error: None,
        });
    }
    match apply_plan(&report, Path::new(journal_path)) {
        Ok(batch) => to_json(&ApplyResponseDto {
            ok: true,
            moved_count: batch.moves.len(),
            moves: batch
                .moves
                .into_iter()
                .map(|m| MoveDto {
                    rule_id: m.rule_id,
                    src: m.src.to_string_lossy().to_string(),
                    dest: m.dest.to_string_lossy().to_string(),
                })
                .collect(),
            error: None,
        }),
        Err(e) => to_json(&ApplyResponseDto {
            ok: false,
            moved_count: 0,
            moves: vec![],
            error: Some(e.to_string()),
        }),
    }
}

pub fn organize_single_file_json(
    file_path: &str,
    domain: Option<String>,
    source_url: Option<String>,
    config_toml: &str,
    journal_path: &str,
) -> String {
    let cfg: AppConfig = match toml::from_str(config_toml) {
        Ok(c) => c,
        Err(e) => {
            return to_json(&SingleOrganizeResponseDto {
                ok: false,
                moved: false,
                rule_id: None,
                dest: None,
                reason: None,
                error: Some(format!("config parse error: {e}")),
            });
        }
    };
    let ctx = DownloadContext {
        domain: domain.filter(|s| !s.trim().is_empty()),
        source_url: source_url.filter(|s| !s.trim().is_empty()),
    };
    match plan_single_file(Path::new(file_path), &ctx, &cfg.rules, Duration::from_secs(0)) {
        Ok(mv) => {
            let report = PlanReport {
                moves: vec![mv.clone()],
                skipped: vec![],
            };
            match apply_plan(&report, Path::new(journal_path)) {
                Ok(batch) => {
                    let dest = batch
                        .moves
                        .first()
                        .map(|m| m.dest.to_string_lossy().to_string());
                    to_json(&SingleOrganizeResponseDto {
                        ok: true,
                        moved: true,
                        rule_id: Some(mv.rule_id),
                        dest,
                        reason: None,
                        error: None,
                    })
                }
                Err(e) => to_json(&SingleOrganizeResponseDto {
                    ok: false,
                    moved: false,
                    rule_id: None,
                    dest: None,
                    reason: None,
                    error: Some(e.to_string()),
                }),
            }
        }
        Err(reason) => to_json(&SingleOrganizeResponseDto {
            ok: true,
            moved: false,
            rule_id: None,
            dest: None,
            reason: Some(skip_reason_str(&reason).to_string()),
            error: None,
        }),
    }
}

pub fn undo_last_json(journal_path: &str) -> String {
    match undo_last(Path::new(journal_path)) {
        Ok(reverted) => to_json(&UndoResponseDto {
            ok: true,
            reverted_count: reverted,
            error: None,
        }),
        Err(e) => to_json(&UndoResponseDto {
            ok: false,
            reverted_count: 0,
            error: Some(e.to_string()),
        }),
    }
}

pub fn find_duplicates_json(dir: &str) -> String {
    match find_duplicates(Path::new(dir)) {
        Ok(groups) => to_json(&DuplicatesResponseDto {
            ok: true,
            groups: groups
                .into_iter()
                .map(|g| DuplicateGroupDto {
                    size: g.size,
                    keep: g.keep.to_string_lossy().to_string(),
                    duplicates: g
                        .duplicates
                        .into_iter()
                        .map(|d| d.to_string_lossy().to_string())
                        .collect(),
                })
                .collect(),
            error: None,
        }),
        Err(e) => to_json(&DuplicatesResponseDto {
            ok: false,
            groups: vec![],
            error: Some(e.to_string()),
        }),
    }
}

#[cfg(target_os = "android")]
mod android_jni {
    use super::*;
    use jni::objects::{JClass, JString};
    use jni::sys::jstring;
    use jni::JNIEnv;

    fn read_str(env: &mut JNIEnv, s: JString) -> String {
        env.get_string(&s)
            .map(|js| js.into())
            .unwrap_or_default()
    }

    fn read_opt_str(env: &mut JNIEnv, s: JString) -> Option<String> {
        if s.is_null() {
            return None;
        }
        let val = read_str(env, s);
        if val.is_empty() { None } else { Some(val) }
    }

    fn make_jstring(env: &JNIEnv, value: String) -> jstring {
        env.new_string(value)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativeVersion(
        env: JNIEnv,
        _class: JClass,
    ) -> jstring {
        make_jstring(&env, env!("CARGO_PKG_VERSION").to_string())
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativeDefaultConfigToml(
        mut env: JNIEnv,
        _class: JClass,
        downloads_dir: JString,
    ) -> jstring {
        let dir = read_str(&mut env, downloads_dir);
        make_jstring(&env, default_android_config_toml(&dir))
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativePlanFiles(
        mut env: JNIEnv,
        _class: JClass,
        source_dir: JString,
        config_toml: JString,
    ) -> jstring {
        let dir = read_str(&mut env, source_dir);
        let cfg = read_str(&mut env, config_toml);
        make_jstring(&env, plan_files_json(&dir, &cfg))
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativeApplyPlan(
        mut env: JNIEnv,
        _class: JClass,
        source_dir: JString,
        config_toml: JString,
        journal_path: JString,
    ) -> jstring {
        let dir = read_str(&mut env, source_dir);
        let cfg = read_str(&mut env, config_toml);
        let journal = read_str(&mut env, journal_path);
        make_jstring(&env, apply_plan_json(&dir, &cfg, &journal))
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativeOrganizeSingleFile(
        mut env: JNIEnv,
        _class: JClass,
        file_path: JString,
        domain: JString,
        source_url: JString,
        config_toml: JString,
        journal_path: JString,
    ) -> jstring {
        let fp = read_str(&mut env, file_path);
        let dom = read_opt_str(&mut env, domain);
        let url = read_opt_str(&mut env, source_url);
        let cfg = read_str(&mut env, config_toml);
        let journal = read_str(&mut env, journal_path);
        make_jstring(
            &env,
            organize_single_file_json(&fp, dom, url, &cfg, &journal),
        )
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativeUndoLast(
        mut env: JNIEnv,
        _class: JClass,
        journal_path: JString,
    ) -> jstring {
        let journal = read_str(&mut env, journal_path);
        make_jstring(&env, undo_last_json(&journal))
    }

    #[no_mangle]
    pub extern "system" fn Java_com_canopy_organizer_NativeBridge_nativeFindDuplicates(
        mut env: JNIEnv,
        _class: JClass,
        dir: JString,
    ) -> jstring {
        let d = read_str(&mut env, dir);
        make_jstring(&env, find_duplicates_json(&d))
    }
}
