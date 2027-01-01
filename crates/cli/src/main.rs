use clap::{Parser, Subcommand};
use organizer_core::i18n::{Locale, Translator};
use organizer_core::{apply_plan, build_plan, find_duplicates, undo_last, AppConfig, Rule, SkipReason};
use std::fs;
use std::path::PathBuf;
use std::time::Duration;

#[derive(Parser)]
#[command(
    name = "organizer",
    about = "Safe multi-language Downloads organizer",
    version
)]
struct Cli {
    #[arg(long)]
    lang: Option<String>,

    #[arg(long)]
    config: Option<PathBuf>,

    #[command(subcommand)]
    command: Commands,
}

#[derive(Subcommand)]
enum Commands {
    /// Varsayılan config.toml dosyasını oluşturur
    Init,
    /// Dosyalara dokunmadan taşınacakları listeler (dry-run)
    Plan {
        #[arg(long)]
        verbose: bool,
    },
    /// Planı uygular ve undo günlüğüne kaydeder
    Apply,
    /// Son yapılan taşıma grubunu geri alır
    Undo,
    /// Blake3 hash ile yinelenen dosyaları listeler
    Dupes,
}

fn default_paths() -> (PathBuf, PathBuf) {
    let base = dirs::config_dir()
        .unwrap_or_else(|| PathBuf::from("."))
        .join("download-organizer");
    (base.join("config.toml"), base.join("journal.json"))
}

fn load_or_create_config(path: &PathBuf) -> Result<AppConfig, Box<dyn std::error::Error>> {
    if path.exists() {
        let raw = fs::read_to_string(path)?;
        return Ok(toml::from_str(&raw)?);
    }
    let downloads = dirs::download_dir().unwrap_or_else(|| PathBuf::from("./Downloads"));
    let cfg = AppConfig {
        locale: "auto".to_string(),
        source_dir: downloads.clone(),
        extra_dirs: vec![],
        ignore_patterns: vec![],
        notify_on_move: true,
        extension: organizer_core::ExtensionConfig::default(),
        stability_wait_secs: 5,
        rules: vec![
            Rule {
                id: "github_releases".to_string(),
                priority: 50,
                extensions: vec![],
                name_contains: vec![],
                domains: vec!["github.com".into(), "githubusercontent.com".into()],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: downloads.join("GitHub"),
            },
            Rule {
                id: "archives".to_string(),
                priority: 50,
                extensions: vec!["zip".into(), "tar".into(), "gz".into(), "7z".into(), "rar".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: downloads.join("Archives"),
            },
            Rule {
                id: "documents".to_string(),
                priority: 50,
                extensions: vec!["pdf".into(), "docx".into(), "xlsx".into(), "pptx".into(), "txt".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: downloads.join("Documents"),
            },
            Rule {
                id: "images".to_string(),
                priority: 50,
                extensions: vec!["png".into(), "jpg".into(), "jpeg".into(), "webp".into(), "svg".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: downloads.join("Images"),
            },
            Rule {
                id: "packages".to_string(),
                priority: 50,
                extensions: vec!["deb".into(), "appimage".into(), "iso".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: downloads.join("Packages"),
            },
        ],
    };
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent)?;
    }
    fs::write(path, toml::to_string_pretty(&cfg)?)?;
    Ok(cfg)
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let cli = Cli::parse();
    let (default_cfg, journal_path) = default_paths();
    let cfg_path = cli.config.unwrap_or(default_cfg);
    let cfg = load_or_create_config(&cfg_path)?;

    let locale = if let Some(l) = &cli.lang {
        Locale::from_code(l)
    } else if cfg.locale != "auto" {
        Locale::from_code(&cfg.locale)
    } else {
        Locale::from_env()
    };
    let tr = Translator::new(locale);

    match cli.command {
        Commands::Init => {
            println!("{}", tr.t("init.done", &[("path", &cfg_path.display().to_string())]));
        }
        Commands::Plan { verbose } => {
            let report = build_plan(
                &cfg.source_dir,
                &cfg.rules,
                Duration::from_secs(cfg.stability_wait_secs),
            )?;
            for mv in &report.moves {
                println!(
                    "{}",
                    tr.t(
                        "action.move",
                        &[
                            ("src", &mv.src.display().to_string()),
                            ("dest", &mv.dest.display().to_string()),
                            ("rule", &mv.rule_id),
                        ]
                    )
                );
            }
            if verbose {
                for (path, reason) in &report.skipped {
                    let key = match reason {
                        SkipReason::TempDownload => "skip.downloading",
                        SkipReason::UnstableFile => "skip.unstable",
                        SkipReason::NoMatchingRule => "skip.no_rule",
                    };
                    println!("{}", tr.t(key, &[("file", &path.display().to_string())]));
                }
            }
            println!(
                "{}",
                tr.t(
                    "plan.summary",
                    &[
                        ("count", &report.moves.len().to_string()),
                        ("skipped", &report.skipped.len().to_string()),
                    ]
                )
            );
        }
        Commands::Apply => {
            let report = build_plan(
                &cfg.source_dir,
                &cfg.rules,
                Duration::from_secs(cfg.stability_wait_secs),
            )?;
            let batch = apply_plan(&report, &journal_path)?;
            println!("{}", tr.t("apply.done", &[("count", &batch.moves.len().to_string())]));
        }
        Commands::Undo => match undo_last(&journal_path) {
            Ok(count) => println!("{}", tr.t("undo.done", &[("count", &count.to_string())])),
            Err(_) => eprintln!("{}", tr.t("err.journal_empty", &[])),
        },
        Commands::Dupes => {
            let groups = find_duplicates(&cfg.source_dir)?;
            if groups.is_empty() {
                println!("{}", tr.t("dupes.none", &[]));
            } else {
                for g in groups {
                    println!(
                        "{}",
                        tr.t(
                            "dupes.group",
                            &[
                                ("size", &g.size.to_string()),
                                ("keep", &g.keep.display().to_string()),
                            ]
                        )
                    );
                    for dup in g.duplicates {
                        println!("{}", tr.t("dupes.item", &[("path", &dup.display().to_string())]));
                    }
                }
            }
        }
    }

    Ok(())
}
