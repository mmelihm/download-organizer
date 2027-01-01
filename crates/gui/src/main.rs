use eframe::egui::{self, Color32, RichText, Rounding, Stroke};
use organizer_core::i18n::{Locale, Translator};
use organizer_core::{
    apply_plan, build_plan_with_folders, find_duplicates, undo_last, AppConfig, DuplicateGroup, JournalBatch,
    PlanReport, PlannedMove, Rule,
};
use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;
use std::time::Duration;

const CANOPY_LOGO_PNG: &[u8] = include_bytes!("../../../assets/canopy.png");

const EMERALD_PRIMARY: Color32 = Color32::from_rgb(22, 163, 74);
const EMERALD_DARK: Color32 = Color32::from_rgb(21, 128, 61);
const EMERALD_SUBTLE: Color32 = Color32::from_rgb(20, 62, 39);
const CARD_BG: Color32 = Color32::from_rgb(25, 29, 28);
const CARD_BORDER: Color32 = Color32::from_rgb(46, 58, 52);

#[derive(PartialEq)]
enum Tab {
    Preview,
    Skipped,
    Rules,
    Duplicates,
    Logs,
}

struct OrganizerApp {
    cfg_path: PathBuf,
    journal_path: PathBuf,
    cfg: AppConfig,
    locale: Locale,
    tab: Tab,
    selected: Vec<bool>,
    report: PlanReport,
    dupes: Vec<DuplicateGroup>,
    search_query: String,
    status_msg: String,
    is_fullscreen: bool,
    lang_search: String,
    organize_folders: bool,
    logo_tex: Option<egui::TextureHandle>,
    new_rule_id: String,
    new_rule_exts: String,
    new_rule_domains: String,
    ext_skip_domains_buf: String,
    new_rule_min_age_days: String,
    new_rule_rename_template: String,
    new_rule_name_contains: String,
    new_rule_exclude_keywords: String,
    new_rule_exclude_domains: String,
    new_rule_pattern: String,
    new_rule_min_size_mb: String,
    new_rule_priority: i32,
    new_rule_folder: String,
}

fn load_logo_texture(ctx: &egui::Context) -> Option<egui::TextureHandle> {
    let img = image::load_from_memory(CANOPY_LOGO_PNG).ok()?.into_rgba8();
    let size = [img.width() as usize, img.height() as usize];
    let color_image = egui::ColorImage::from_rgba_unmultiplied(size, img.as_raw());
    Some(ctx.load_texture("canopy_logo", color_image, egui::TextureOptions::LINEAR))
}

impl OrganizerApp {
    fn new(cc: &eframe::CreationContext<'_>) -> Self {
        let mut style = (*cc.egui_ctx.style()).clone();
        style.text_styles.insert(
            egui::TextStyle::Body,
            egui::FontId::new(14.0, egui::FontFamily::Proportional),
        );
        style.text_styles.insert(
            egui::TextStyle::Button,
            egui::FontId::new(13.5, egui::FontFamily::Proportional),
        );
        style.text_styles.insert(
            egui::TextStyle::Heading,
            egui::FontId::new(18.5, egui::FontFamily::Proportional),
        );
        style.spacing.item_spacing = egui::vec2(10.0, 8.0);
        style.spacing.button_padding = egui::vec2(12.0, 6.0);

        style.visuals.selection.bg_fill = EMERALD_PRIMARY;
        style.visuals.selection.stroke = Stroke::new(1.0_f32, Color32::WHITE);
        style.visuals.widgets.active.bg_fill = EMERALD_DARK;
        style.visuals.widgets.hovered.bg_stroke = Stroke::new(1.0_f32, EMERALD_PRIMARY);

        cc.egui_ctx.set_style(style);

        let base = dirs::config_dir()
            .unwrap_or_else(|| PathBuf::from("."))
            .join("download-organizer");
        let cfg_path = base.join("config.toml");
        let journal_path = base.join("journal.json");

        let defaults = || {
            let downloads = dirs::download_dir().unwrap_or_else(|| PathBuf::from("./Downloads"));
            AppConfig {
                locale: "tr".into(),
                source_dir: downloads,
                extra_dirs: vec![],
                ignore_patterns: vec![],
                notify_on_move: true,
                extension: organizer_core::ExtensionConfig::default(),
                stability_wait_secs: 5,
                rules: vec![],
            }
        };
        let (cfg, config_error) = match fs::read_to_string(&cfg_path) {
            Ok(raw) => match toml::from_str(&raw) {
                Ok(cfg) => (cfg, None),
                Err(error) => (defaults(), Some(format!("Could not parse config: {error}"))),
            },
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => (defaults(), None),
            Err(error) => (defaults(), Some(format!("Could not read config: {error}"))),
        };

        let locale = if cfg.locale == "auto" {
            Locale::from_env()
        } else {
            Locale::from_code(&cfg.locale)
        };

        let mut app = Self {
            cfg_path,
            journal_path,
            cfg,
            locale,
            tab: Tab::Preview,
            selected: vec![],
            report: PlanReport {
                moves: vec![],
                skipped: vec![],
            },
            dupes: vec![],
            search_query: String::new(),
            status_msg: String::new(),
            is_fullscreen: false,
            lang_search: String::new(),
            organize_folders: true,
            logo_tex: load_logo_texture(&cc.egui_ctx),
            new_rule_id: String::new(),
            new_rule_exts: String::new(),
            new_rule_domains: String::new(),
            ext_skip_domains_buf: String::new(),
            new_rule_min_age_days: String::new(),
            new_rule_rename_template: String::new(),
            new_rule_name_contains: String::new(),
            new_rule_exclude_keywords: String::new(),
            new_rule_exclude_domains: String::new(),
            new_rule_pattern: String::new(),
            new_rule_min_size_mb: String::new(),
            new_rule_priority: 50,
            new_rule_folder: String::new(),
        };
        app.refresh_plan();
        if let Some(error) = config_error {
            app.status_msg = error;
        }
        app
    }

    fn refresh_plan(&mut self) {
        let tr = Translator::new(self.locale);
        match build_plan_with_folders(
            &self.cfg.source_dir,
            &self.cfg.rules,
            Duration::from_secs(self.cfg.stability_wait_secs),
            self.organize_folders,
        ) {
            Ok(rep) => {
                self.selected = vec![true; rep.moves.len()];
                self.status_msg = tr.t(
                    "plan.summary",
                    &[
                        ("count", &rep.moves.len().to_string()),
                        ("skipped", &rep.skipped.len().to_string()),
                    ],
                );
                self.report = rep;
            }
            Err(e) => self.status_msg = e.to_string(),
        }
    }

    fn apply_smart_preset(&mut self) {
        let dir = &self.cfg.source_dir;
        self.cfg.rules = vec![
            Rule {
                id: "documents".into(),
                priority: 50,
                extensions: vec!["pdf".into(), "docx".into(), "doc".into(), "xlsx".into(), "pptx".into(), "txt".into(), "csv".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: dir.join("Documents"),
            },
            Rule {
                id: "images".into(),
                priority: 50,
                extensions: vec!["png".into(), "jpg".into(), "jpeg".into(), "webp".into(), "gif".into(), "svg".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: dir.join("Images"),
            },
            Rule {
                id: "media".into(),
                priority: 50,
                extensions: vec!["mp3".into(), "wav".into(), "flac".into(), "ogg".into(), "mp4".into(), "mkv".into(), "webm".into(), "avi".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: dir.join("Media"),
            },
            Rule {
                id: "archives".into(),
                priority: 50,
                extensions: vec!["zip".into(), "tar".into(), "gz".into(), "7z".into(), "rar".into(), "xz".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: dir.join("Archives"),
            },
            Rule {
                id: "packages".into(),
                priority: 50,
                extensions: vec!["deb".into(), "rpm".into(), "appimage".into(), "iso".into(), "exe".into(), "msi".into()],
                name_contains: vec![],
                domains: vec![],
                exclude_keywords: vec![],
                exclude_domains: vec![],
                pattern: None,
                rename_template: None,
                min_size_mb: None,
                min_age_days: None,
                target_dir: dir.join("Packages"),
            },
        ];
        let save_result = self.save_config();
        self.refresh_plan();
        if let Err(error) = save_result {
            self.status_msg = format!("Could not save config: {error}");
        }
    }

    fn save_config(&mut self) -> Result<(), Box<dyn std::error::Error>> {
        if let Some(parent) = self.cfg_path.parent() {
            fs::create_dir_all(parent)?;
        }
        fs::write(&self.cfg_path, toml::to_string_pretty(&self.cfg)?)?;
        Ok(())
    }
}

fn rule_badge_color(rule_id: &str) -> Color32 {
    match rule_id {
        "images" | "ai_whatsapp" => Color32::from_rgb(22, 135, 72),
        "documents" | "ders_notlari" => Color32::from_rgb(20, 118, 96),
        "archives" | "folders" => Color32::from_rgb(132, 112, 34),
        "packages" | "mods_games" => Color32::from_rgb(56, 122, 62),
        "media" | "scripts_roms" => Color32::from_rgb(28, 128, 110),
        _ => Color32::from_rgb(34, 110, 82),
    }
}

fn nav_tab_button(ui: &mut egui::Ui, active: bool, label: &str) -> bool {
    let fill = if active {
        EMERALD_SUBTLE
    } else {
        Color32::from_rgb(32, 36, 35)
    };
    let stroke = if active {
        Stroke::new(1.2_f32, EMERALD_PRIMARY)
    } else {
        Stroke::new(1.0_f32, CARD_BORDER)
    };
    let text_color = if active {
        Color32::from_rgb(134, 239, 172)
    } else {
        Color32::LIGHT_GRAY
    };

    ui.add(
        egui::Button::new(RichText::new(label).color(text_color).strong())
            .fill(fill)
            .stroke(stroke)
            .rounding(Rounding::same(6.0)),
    )
    .clicked()
}

impl eframe::App for OrganizerApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        install_unicode_fonts(ctx);
        if ctx.input(|i| i.key_pressed(egui::Key::F11)) {
            self.is_fullscreen = !self.is_fullscreen;
            ctx.send_viewport_cmd(egui::ViewportCommand::Fullscreen(self.is_fullscreen));
        }

        let tr = Translator::new(self.locale);
        let selected_count = self.selected.iter().filter(|&&b| b).count();

        egui::TopBottomPanel::top("top_bar").show(ctx, |ui| {
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                if let Some(tex) = &self.logo_tex {
                    ui.add(egui::Image::new(tex).fit_to_exact_size(egui::vec2(26.0, 26.0)));
                }
                ui.heading(
                    RichText::new("Canopy")
                        .strong()
                        .color(Color32::from_rgb(134, 239, 172)),
                );
                ui.add_space(8.0);

                if ui
                    .button(format!("📂 {}", self.cfg.source_dir.display()))
                    .on_hover_text(&tr.t("btn.change_folder", &[]))
                    .clicked()
                {
                    if let Some(folder) = rfd::FileDialog::new().pick_folder() {
                        self.cfg.source_dir = folder;
                        let save_result = self.save_config();
                        self.refresh_plan();
                        if let Err(error) = save_result {
                            self.status_msg = format!("Could not save config: {error}");
                        }
                    }
                }

                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    let ctrl_h = 28.0_f32;

                    let fs_label = if self.is_fullscreen {
                        &format!("🗗 {}", tr.t("btn.exit_fullscreen", &[]))
                    } else {
                        &format!("⛶ {}", tr.t("btn.fullscreen", &[]))
                    };
                    if ui
                        .add_sized(
                            [136.0, ctrl_h],
                            egui::Button::new(fs_label).rounding(Rounding::same(6.0)),
                        )
                        .clicked()
                    {
                        self.is_fullscreen = !self.is_fullscreen;
                        ctx.send_viewport_cmd(egui::ViewportCommand::Fullscreen(self.is_fullscreen));
                    }

                    let meta = self.locale.meta();
                    let current_loc_label = format!("🌐 {} ({})", meta.code.to_uppercase(), meta.native);
                    ui.add_sized([150.0, ctrl_h], |ui: &mut egui::Ui| {
                        egui::ComboBox::from_id_salt("locale_combo")
                            .width(150.0)
                            .selected_text(current_loc_label)
                            .show_ui(ui, |ui| {
                                ui.set_min_width(270.0);
                                let search_resp = ui.add(
                                    egui::TextEdit::singleline(&mut self.lang_search)
                                        .hint_text(tr.t("search.lang_placeholder", &[])),
                                );
                                if ui.memory(|m| m.focused().is_none()) {
                                    search_resp.request_focus();
                                }
                                ui.separator();
                                let norm = |s: &str| -> String {
                                    s.replace('İ', "i")
                                        .replace('I', "ı")
                                        .replace('ı', "i")
                                        .to_lowercase()
                                };
                                let q = norm(self.lang_search.trim());
                                egui::ScrollArea::vertical().max_height(300.0).show(ui, |ui| {
                                    for item in Locale::ALL {
                                        let matches = q.is_empty()
                                            || norm(item.code).contains(&q)
                                            || norm(item.native).contains(&q)
                                            || norm(item.en_name).contains(&q)
                                            || norm(item.tr_name).contains(&q);
                                        if !matches {
                                            continue;
                                        }
                                        let row_txt = format!(
                                            "{} — {} [{}]",
                                            item.native, item.en_name, item.code
                                        );
                                        if ui.selectable_value(&mut self.locale, item.locale, row_txt).clicked() {
                                            self.cfg.locale = item.code.to_string();
                                            self.status_msg.clear();
                                            let save_result = self.save_config();
                                            self.refresh_plan();
                                            if let Err(error) = save_result {
                                                self.status_msg = format!("Could not save config: {error}");
                                            }
                                            ui.ctx().request_repaint();
                                        }
                                    }
                                });
                            })
                            .response
                    });

                    if ui
                        .add_sized(
                            [92.0, ctrl_h],
                            egui::Button::new(&format!("↩ {}", tr.t("btn.undo", &[]))).rounding(Rounding::same(6.0)),
                        )
                        .clicked()
                    {
                        match undo_last(&self.journal_path) {
                            Ok(count) => {
                                self.refresh_plan();
                                self.status_msg =
                                    tr.t("undo.done", &[("count", &count.to_string())]);
                            }
                            Err(_) => self.status_msg = tr.t("err.journal_empty", &[]),
                        }
                    }

                    let apply_btn = egui::Button::new(
                        RichText::new(format!("✨ {} ({selected_count})", tr.t("btn.apply", &[])))
                            .strong()
                            .color(Color32::WHITE),
                    )
                    .fill(if selected_count > 0 {
                        EMERALD_PRIMARY
                    } else {
                        Color32::from_gray(65)
                    })
                    .rounding(Rounding::same(6.0));

                    let apply_res = ui.add_enabled_ui(selected_count > 0, |ui| {
                        ui.add_sized([124.0, ctrl_h], apply_btn)
                    });
                    if apply_res.inner.clicked() {
                        let chosen: Vec<PlannedMove> = self
                            .report
                            .moves
                            .iter()
                            .enumerate()
                            .filter(|(idx, _)| self.selected.get(*idx).copied().unwrap_or(false))
                            .map(|(_, mv)| mv.clone())
                            .collect();
                        if !chosen.is_empty() {
                            let filtered_report = PlanReport {
                                moves: chosen,
                                skipped: self.report.skipped.clone(),
                            };
                            match apply_plan(&filtered_report, &self.journal_path) {
                                Ok(batch) => {
                                    let moved_count = batch.moves.len();
                                    self.refresh_plan();
                                    self.status_msg = tr.t(
                                        "apply.done",
                                        &[("count", &moved_count.to_string())],
                                    );
                                }
                                Err(e) => self.status_msg = e.to_string(),
                            }
                        }
                    }
                });
            });

            ui.add_space(6.0);
            ui.horizontal(|ui| {
                if nav_tab_button(
                    ui,
                    self.tab == Tab::Preview,
                    &format!("📋 {} ({})", tr.t("tab.preview", &[]), self.report.moves.len()),
                ) {
                    self.tab = Tab::Preview;
                }
                if nav_tab_button(
                    ui,
                    self.tab == Tab::Skipped,
                    &format!("⚠ {} ({})", tr.t("tab.skipped", &[]), self.report.skipped.len()),
                ) {
                    self.tab = Tab::Skipped;
                }
                if nav_tab_button(
                    ui,
                    self.tab == Tab::Rules,
                    &format!("⚙ {} ({})", tr.t("tab.rules", &[]), self.cfg.rules.len()),
                ) {
                    self.tab = Tab::Rules;
                }
                if nav_tab_button(ui, self.tab == Tab::Duplicates, &format!("👯 {}", tr.t("tab.duplicates", &[]))) {
                    self.tab = Tab::Duplicates;
                }
                if nav_tab_button(ui, self.tab == Tab::Logs, &format!("📜 {}", tr.t("logs.tab", &[]))) {
                    self.tab = Tab::Logs;
                }

                if self.tab == Tab::Preview {
                    ui.separator();
                    ui.add(
                        egui::TextEdit::singleline(&mut self.search_query)
                            .hint_text(&tr.t("search.file_placeholder", &[]))
                            .desired_width(210.0),
                    );
                    if ui.button(&tr.t("btn.select_all", &[])).clicked() {
                        self.selected.fill(true);
                    }
                    if ui.button(&tr.t("btn.clear", &[])).clicked() {
                        self.selected.fill(false);
                    }
                    if ui.button(&format!("🔄 {}", tr.t("btn.refresh", &[]))).clicked() {
                        self.refresh_plan();
                    }
                    if ui
                        .checkbox(&mut self.organize_folders, &tr.t("chk.gather_folders", &[]))
                        .changed()
                    {
                        self.refresh_plan();
                    }
                }
            });
            ui.add_space(6.0);
        });

        egui::TopBottomPanel::bottom("status_bar").show(ctx, |ui| {
            ui.add_space(3.0);
            ui.horizontal(|ui| {
                ui.label(
                    RichText::new(&self.status_msg).color(Color32::from_rgb(167, 243, 208)),
                );
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    ui.weak(tr.t(
                        "skipped.count",
                        &[("count", &self.report.skipped.len().to_string())],
                    ));
                });
            });
            ui.add_space(3.0);
        });

        egui::CentralPanel::default().show(ctx, |ui| match self.tab {
            Tab::Preview => {
                if self.report.moves.is_empty() {
                    ui.centered_and_justified(|ui| {
                        ui.vertical_centered(|ui| {
                            ui.add_space(80.0);
                            ui.heading(
                                RichText::new(&tr.t("empty.preview", &[]))
                                    .color(Color32::from_rgb(134, 239, 172)),
                            );
                            if !self.report.skipped.is_empty() {
                                ui.add_space(10.0);
                                let btn = egui::Button::new(
                                    RichText::new(format!(
                                        "✨ Kural dışı kalan {} dosya için Akıllı Kuralları Yükle",
                                        self.report.skipped.len()
                                    ))
                                    .strong()
                                    .color(Color32::WHITE),
                                )
                                .fill(EMERALD_PRIMARY);
                                if ui.add(btn).clicked() {
                                    self.apply_smart_preset();
                                }
                            }
                        });
                    });
                    return;
                }

                let query = self.search_query.to_lowercase();
                let mut grouped: BTreeMap<String, Vec<usize>> = BTreeMap::new();
                for (idx, mv) in self.report.moves.iter().enumerate() {
                    let name = mv
                        .src
                        .file_name()
                        .and_then(|n| n.to_str())
                        .unwrap_or_default()
                        .to_lowercase();
                    if !query.is_empty() && !name.contains(&query) {
                        continue;
                    }
                    grouped.entry(mv.rule_id.clone()).or_default().push(idx);
                }

                let groups_vec: Vec<(String, Vec<usize>)> = grouped.into_iter().collect();
                let avail_width = ui.available_width();
                let cols = if avail_width >= 1380.0 {
                    3
                } else if avail_width >= 880.0 {
                    2
                } else {
                    1
                };
                let col_width = ((avail_width - (cols as f32 - 1.0) * 14.0) / cols as f32).max(280.0);
                let card_body_height = 240.0_f32;

                egui::ScrollArea::vertical().show(ui, |ui| {
                    for chunk in groups_vec.chunks(cols) {
                        ui.horizontal_top(|ui| {
                            for (rule_id, indices) in chunk {
                                ui.allocate_ui_with_layout(
                                    egui::vec2(col_width, 0.0),
                                    egui::Layout::top_down(egui::Align::Min),
                                    |ui| {
                                        let group_selected =
                                            indices.iter().filter(|&&i| self.selected[i]).count();
                                        let target_folder = self
                                            .report
                                            .moves
                                            .get(indices[0])
                                            .and_then(|m| m.dest.parent())
                                            .and_then(|p| p.file_name())
                                            .and_then(|n| n.to_str())
                                            .unwrap_or(rule_id);

                                        egui::Frame::group(ui.style())
                                            .fill(CARD_BG)
                                            .rounding(Rounding::same(10.0))
                                            .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                                            .inner_margin(12.0)
                                            .show(ui, |ui| {
                                                ui.set_min_width(col_width - 26.0);
                                                ui.set_max_width(col_width - 26.0);

                                                ui.horizontal(|ui| {
                                                    let mut all_checked =
                                                        group_selected == indices.len();
                                                    if ui.checkbox(&mut all_checked, "").changed() {
                                                        for &i in indices {
                                                            self.selected[i] = all_checked;
                                                        }
                                                    }

                                                    egui::Frame::none()
                                                        .fill(rule_badge_color(rule_id))
                                                        .rounding(Rounding::same(6.0))
                                                        .inner_margin(egui::vec2(9.0, 3.0))
                                                        .show(ui, |ui| {
                                                            ui.label(
                                                                RichText::new(format!(
                                                                    "📁 {target_folder}"
                                                                ))
                                                                .strong()
                                                                .color(Color32::WHITE),
                                                            );
                                                        });

                                                    ui.with_layout(
                                                        egui::Layout::right_to_left(
                                                            egui::Align::Center,
                                                        ),
                                                        |ui| {
                                                            ui.label(
                                                                RichText::new(format!(
                                                                    "{group_selected} / {}",
                                                                    indices.len()
                                                                ))
                                                                .color(Color32::from_rgb(
                                                                    156, 163, 175,
                                                                )),
                                                            );
                                                        },
                                                    );
                                                });

                                                ui.separator();

                                                egui::ScrollArea::vertical()
                                                    .id_salt(format!("scroll_{rule_id}"))
                                                    .auto_shrink([false, false])
                                                    .max_height(card_body_height)
                                                    .min_scrolled_height(card_body_height)
                                                    .show(ui, |ui| {
                                                        ui.set_min_width(ui.available_width());
                                                        for &idx in indices {
                                                            let mv = &self.report.moves[idx];
                                                            let file_name = mv
                                                                .src
                                                                .file_name()
                                                                .and_then(|n| n.to_str())
                                                                .unwrap_or_default();
                                                            ui.horizontal(|ui| {
                                                                ui.checkbox(
                                                                    &mut self.selected[idx],
                                                                    "",
                                                                );
                                                                ui.add(
                                                                    egui::Label::new(file_name)
                                                                        .truncate(),
                                                                )
                                                                .on_hover_text(file_name);
                                                            });
                                                        }
                                                    });
                                            });
                                    },
                                );
                            }
                        });
                        ui.add_space(12.0);
                    }
                });
            }
            Tab::Skipped => {
                let max_w = ui.available_width().min(960.0);
                ui.vertical_centered(|ui| {
                    ui.set_max_width(max_w);
                    egui::Frame::group(ui.style())
                        .fill(CARD_BG)
                        .rounding(Rounding::same(10.0))
                        .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                        .inner_margin(14.0)
                        .show(ui, |ui| {
                            ui.horizontal(|ui| {
                                ui.heading(&tr.t("skipped.unmatched_title", &[]));
                                ui.with_layout(
                                    egui::Layout::right_to_left(egui::Align::Center),
                                    |ui| {
                                        let smart_btn = egui::Button::new(
                                            RichText::new(&tr.t("btn.smart_pack_full", &[]))
                                                .strong()
                                                .color(Color32::WHITE),
                                        )
                                        .fill(EMERALD_PRIMARY);
                                        if ui.add(smart_btn).clicked() {
                                            self.apply_smart_preset();
                                            self.tab = Tab::Preview;
                                        }
                                    },
                                );
                            });
                            ui.separator();
                            if self.report.skipped.is_empty() {
                                ui.label(&tr.t("skipped.all_matched", &[]));
                            } else {
                                egui::ScrollArea::vertical().show(ui, |ui| {
                                    let skipped_clone = self.report.skipped.clone();
                                    for (path, _) in skipped_clone {
                                        let fname = path
                                            .file_name()
                                            .and_then(|n| n.to_str())
                                            .unwrap_or_default()
                                            .to_string();
                                        let ext = path
                                            .extension()
                                            .and_then(|e| e.to_str())
                                            .unwrap_or("")
                                            .to_lowercase();
                                        ui.horizontal(|ui| {
                                            ui.label(&fname);
                                            if !ext.is_empty() {
                                                ui.with_layout(
                                                    egui::Layout::right_to_left(
                                                        egui::Align::Center,
                                                    ),
                                                    |ui| {
                                                        if ui
                                                            .button(format!(
                                                                "{}", &tr.t("auto.ui_1", &[])
                                                            ))
                                                            .clicked()
                                                        {
                                                            self.new_rule_id = ext.clone();
                                                            self.new_rule_exts = ext.clone();
                                                            self.new_rule_folder =
                                                                ext.to_uppercase();
                                                            self.tab = Tab::Rules;
                                                        }
                                                    },
                                                );
                                            }
                                        });
                                    }
                                });
                            }
                        });

                    ui.add_space(10.0);

                });
            }
            Tab::Rules => {
                let max_w = ui.available_width().min(960.0);
                ui.vertical_centered(|ui| {
                    ui.set_max_width(max_w);

                    egui::Frame::group(ui.style())
                        .fill(CARD_BG)
                        .rounding(Rounding::same(10.0))
                        .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                        .inner_margin(14.0)
                        .show(ui, |ui| {
                            ui.horizontal(|ui| {
                                ui.heading(&tr.t("rule.add_title", &[]));
                                ui.with_layout(
                                    egui::Layout::right_to_left(egui::Align::Center),
                                    |ui| {
                                        let smart_btn = egui::Button::new(
                                            RichText::new(&tr.t("btn.smart_pack", &[]))
                                                .strong()
                                                .color(Color32::WHITE),
                                        )
                                        .fill(EMERALD_PRIMARY);
                                        if ui.add(smart_btn).clicked() {
                                            self.apply_smart_preset();
                                            self.tab = Tab::Preview;
                                        }
                                    },
                                );
                            });
                            ui.add_space(6.0);
                            egui::Grid::new("rule_form_grid")
                                .num_columns(4)
                                .spacing([14.0, 10.0])
                                .show(ui, |ui| {

                                    ui.label(&tr.t("rule.name", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_id).hint_text(&tr.t("hint.rule_name", &[])));
                                    ui.label(&tr.t("rule.extensions", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_exts).hint_text(&tr.t("hint.extensions", &[])));
                                    ui.end_row();

                                    ui.label(&tr.t("rule.site_domain", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_domains).hint_text(&tr.t("hint.site_domains", &[])));
                                    ui.label(&tr.t("rule.target_folder", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_folder).hint_text(&tr.t("hint.target_folder", &[])));
                                    ui.end_row();

                                    ui.label(&tr.t("rule.name_contains", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_name_contains).hint_text(&tr.t("hint.name_contains", &[])));
                                    ui.label(&tr.t("rule.exclude_keywords", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_exclude_keywords).hint_text(&tr.t("hint.exclude_keywords", &[])));
                                    ui.end_row();

                                    ui.label(&tr.t("rule.exclude_domains", &[]));
                                    ui.add_sized([280.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_exclude_domains).hint_text(&tr.t("hint.exclude_domains", &[])));
                                    ui.label(&tr.t("rule.pattern_size_prio", &[]));
                                    ui.horizontal(|ui| {
                                        ui.spacing_mut().item_spacing.x = 8.0;
                                        ui.add_sized([175.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_pattern).hint_text(&tr.t("hint.pattern_week", &[])));
                                        ui.add_sized([72.0, 22.0], egui::TextEdit::singleline(&mut self.new_rule_min_size_mb).hint_text(&tr.t("rule.min_mb", &[])));
                                        ui.label(&tr.t("rule.priority", &[]));
                                        ui.add(
                                            egui::DragValue::new(&mut self.new_rule_priority)
                                                .speed(1.0),
                                        );
                                    });
                                    ui.end_row();
                                });

                            ui.add_space(10.0);

                            egui::Frame::group(ui.style())
                                .fill(Color32::from_rgba_unmultiplied(255, 255, 255, 6))
                                .rounding(Rounding::same(8.0))
                                .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                                .inner_margin(12.0)
                                .show(ui, |ui| {
                                    ui.heading(&tr.t("ext.settings_title", &[]));
                                    ui.add_space(6.0);
                                    ui.horizontal_wrapped(|ui| {
                                        ui.spacing_mut().item_spacing.x = 14.0;
                                        ui.checkbox(&mut self.cfg.extension.enabled, &tr.t("ext.enabled", &[]));
                                        ui.checkbox(
                                            &mut self.cfg.extension.auto_move_on_complete,
                                            &tr.t("ext.auto_move", &[]),
                                        );
                                        if ui.button(&tr.t("ext.save", &[])).clicked() {
                                            self.cfg.extension.skip_domains = self.ext_skip_domains_buf
                                                .split(',')
                                                .map(|s| s.trim().to_string())
                                                .filter(|s| !s.is_empty())
                                                .collect();
                                            if let Err(error) = self.save_config() {
                                                self.status_msg = format!("Could not save config: {error}");
                                            }
                                        }
                                    });
                                    ui.add_space(6.0);
                                    ui.horizontal(|ui| {
                                        ui.label(&tr.t("rule.exclude_domains", &[]));
                                        if self.ext_skip_domains_buf.is_empty()
                                            && !self.cfg.extension.skip_domains.is_empty()
                                        {
                                            self.ext_skip_domains_buf =
                                                self.cfg.extension.skip_domains.join(", ");
                                        }
                                        ui.add(
                                            egui::TextEdit::singleline(&mut self.ext_skip_domains_buf)
                                                .hint_text(&tr.t("hint.exclude_sites", &[]))
                                                .desired_width(380.0),
                                        );
                                    });
                                });

                            ui.add_space(8.0);
                            let add_btn = egui::Button::new(
                                RichText::new(&tr.t("btn.add_rule", &[]))
                                    .strong()
                                    .color(Color32::WHITE),
                            )
                            .fill(EMERALD_PRIMARY);

                            if ui.add(add_btn).clicked() && !self.new_rule_id.is_empty() {
                                let exts: Vec<String> = self
                                    .new_rule_exts
                                    .split(',')
                                    .map(|s| s.trim().trim_start_matches('.').to_string())
                                    .filter(|s| !s.is_empty())
                                    .collect();
                                let domains: Vec<String> = self
                                    .new_rule_domains
                                    .split(',')
                                    .map(|s| s.trim().to_string())
                                    .filter(|s| !s.is_empty())
                                    .collect();
                                let folder_name = if self.new_rule_folder.is_empty() {
                                    self.new_rule_id.clone()
                                } else {
                                    self.new_rule_folder.clone()
                                };
                                self.cfg.rules.push(Rule {
                                    id: self.new_rule_id.clone(),
                                    extensions: exts,
                                    name_contains: self.new_rule_name_contains.split(',').map(|s| s.trim().to_string()).filter(|s| !s.is_empty()).collect(),
                                    domains,
                                    target_dir: self.cfg.source_dir.join(folder_name),
                                    priority: self.new_rule_priority,
                                    exclude_keywords: self.new_rule_exclude_keywords.split(',').map(|s| s.trim().to_string()).filter(|s| !s.is_empty()).collect(),
                                    exclude_domains: self.new_rule_exclude_domains.split(',').map(|s| s.trim().to_string()).filter(|s| !s.is_empty()).collect(),
                        pattern: if self.new_rule_pattern.trim().is_empty() { None } else { Some(self.new_rule_pattern.trim().to_string()) },
                        rename_template: if self.new_rule_rename_template.trim().is_empty() { None } else { Some(self.new_rule_rename_template.trim().to_string()) },
                        min_size_mb: self.new_rule_min_size_mb.trim().parse::<f64>().ok(),
                        min_age_days: self.new_rule_min_age_days.trim().parse::<u64>().ok(),
                                });
                                self.new_rule_id.clear();
                                self.new_rule_exts.clear();
                                self.new_rule_domains.clear();
                                self.new_rule_folder.clear();
                                let save_result = self.save_config();
                                self.refresh_plan();
                                if let Err(error) = save_result {
                                    self.status_msg = format!("Could not save config: {error}");
                                }
                            }
                        });

                    ui.add_space(12.0);
                    egui::ScrollArea::vertical().show(ui, |ui| {
                        let mut remove_idx: Option<usize> = None;
                        for (i, r) in self.cfg.rules.iter().enumerate() {
                            egui::Frame::none()
                                .fill(CARD_BG)
                                .rounding(Rounding::same(8.0))
                                .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                                .inner_margin(10.0)
                                .show(ui, |ui| {
                                    ui.horizontal(|ui| {
                                        egui::Frame::none()
                                            .fill(rule_badge_color(&r.id))
                                            .rounding(Rounding::same(5.0))
                                            .inner_margin(egui::vec2(8.0, 2.0))
                                            .show(ui, |ui| {
                                                ui.label(
                                                    RichText::new(&r.id)
                                                        .strong()
                                                        .color(Color32::WHITE),
                                                );
                                            });

                                        ui.add_space(4.0);

                                        if !r.extensions.is_empty() {
                                            let exts_joined = r.extensions.join(", ");
                                            ui.label(tr.t("skipped.ext_label", &[("ext", exts_joined.as_str())]));
                                        }
                                        if !r.domains.is_empty() {
                                            let sites_joined = r.domains.join(", ");
                                            ui.label(tr.t("rule.site_value", &[("site", sites_joined.as_str())]));
                                        }

                                        ui.with_layout(
                                            egui::Layout::right_to_left(egui::Align::Center),
                                            |ui| {
                                                if ui.button(&format!("🗑 {}", tr.t("btn.delete", &[]))).clicked() {
                                                    remove_idx = Some(i);
                                                }
                                                ui.label(
                                                    RichText::new(format!(
                                                        "→ 📁 {}",
                                                        r.target_dir
                                                            .file_name()
                                                            .and_then(|n| n.to_str())
                                                            .unwrap_or("")
                                                    ))
                                                    .color(Color32::from_rgb(134, 239, 172)),
                                                );
                                            },
                                        );
                                    });
                                });
                            ui.add_space(4.0);
                        }
                        if let Some(i) = remove_idx {
                            self.cfg.rules.remove(i);
                            let save_result = self.save_config();
                            self.refresh_plan();
                            if let Err(error) = save_result {
                                self.status_msg = format!("Could not save config: {error}");
                            }
                        }
                    });
                });
            }
            Tab::Duplicates => {
                let _max_w = ui.available_width().min(960.0);
                ui.vertical_centered(|ui| {
                    let scan_btn = egui::Button::new(
                        RichText::new(&tr.t("btn.scan_dupes", &[]))
                            .strong()
                            .color(Color32::WHITE),
                    )
                    .fill(EMERALD_PRIMARY);

                    if ui.add(scan_btn).clicked() {
                        if let Ok(d) = find_duplicates(&self.cfg.source_dir) {
                            self.dupes = d;
                        }
                    }
                    ui.add_space(10.0);
                    egui::ScrollArea::vertical().show(ui, |ui| {
                        if self.dupes.is_empty() {
                            ui.label(tr.t("dupes.none", &[]));
                        }
                        let mut dupes_to_delete: Vec<PathBuf> = Vec::new();
                        for g in self.dupes.clone() {
                            egui::Frame::group(ui.style())
                                .fill(CARD_BG)
                                .rounding(Rounding::same(8.0))
                                .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                                .inner_margin(10.0)
                                .show(ui, |ui| {
                                    ui.strong(tr.t(
                                        "dupes.group",
                                        &[
                                            ("size", &g.size.to_string()),
                                            ("keep", &g.keep.display().to_string()),
                                        ],
                                    ));
                                    for dup in &g.duplicates {
                                        ui.horizontal(|ui| {
                                            ui.label(tr.t(
                                                "dupes.item",
                                                &[("path", &dup.display().to_string())],
                                            ));
                                            if ui.small_button(&format!("🗑 {}", tr.t("btn.delete", &[]))).clicked() {
                                                dupes_to_delete.push(dup.clone());
                                            }
                                        });
                                    }
                                });
                            ui.add_space(6.0);
                        }
                        if !dupes_to_delete.is_empty() {
                            let mut removed = 0usize;
                            for dp in dupes_to_delete {
                                if fs::remove_file(&dp).is_ok() {
                                    removed += 1;
                                }
                            }
                            if removed > 0 {
                                self.dupes = find_duplicates(&self.cfg.source_dir).unwrap_or_default();
                                self.status_msg = tr.t("dupes.removed", &[("removed", &removed.to_string())]);
                            }
                        }
                    });
                });
            }
            Tab::Logs => {
                let batches: Vec<JournalBatch> = load_journal_batches(&self.journal_path)
                    .into_iter()
                    .filter(|b| !b.moves.is_empty())
                    .collect();
                let total_moves: usize = batches.iter().map(|b| b.moves.len()).sum();

                ui.horizontal(|ui| {
                    ui.heading(&tr.t("logs.title", &[]));
                    ui.add_space(8.0);
                    ui.colored_label(
                        Color32::from_rgb(155, 168, 180),
                        tr.t("logs.summary", &[("batches", &batches.len().to_string()), ("moves", &total_moves.to_string())]),
                    );
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui.button(&format!("↻ {}", tr.t("btn.refresh", &[]))).clicked() {
                            self.refresh_plan();
                        }
                    });
                });
                ui.add_space(10.0);

                if batches.is_empty() {
                    egui::Frame::group(ui.style())
                        .fill(Color32::from_rgba_unmultiplied(255, 255, 255, 5))
                        .rounding(Rounding::same(10.0))
                        .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                        .inner_margin(18.0)
                        .show(ui, |ui| {
                            ui.set_min_width(ui.available_width());
                            ui.label(&tr.t("logs.empty", &[]));
                        });
                } else {
                    egui::ScrollArea::vertical()
                        .auto_shrink([false, false])
                        .show(ui, |ui| {
                            ui.set_width(ui.available_width());
                            for batch in batches.iter().rev() {
                                egui::Frame::group(ui.style())
                                    .fill(Color32::from_rgba_unmultiplied(255, 255, 255, 5))
                                    .rounding(Rounding::same(10.0))
                                    .stroke(Stroke::new(1.0_f32, CARD_BORDER))
                                    .inner_margin(14.0)
                                    .show(ui, |ui| {
                                        ui.set_width(ui.available_width());
                                        ui.horizontal(|ui| {
                                            ui.colored_label(
                                                Color32::from_rgb(120, 210, 165),
                                                format!("🕒 {}", batch.timestamp.format("%Y-%m-%d %H:%M:%S UTC")),
                                            );
                                            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                                ui.colored_label(
                                                    Color32::from_rgb(160, 172, 184),
                                                    tr.t("logs.files_count", &[("count", &batch.moves.len().to_string())]),
                                                );
                                            });
                                        });
                                        ui.add_space(8.0);
                                        ui.separator();
                                        ui.add_space(6.0);

                                        for mv in &batch.moves {
                                                let fallback_ui_2 = tr.t("auto.ui_2", &[]);
                                            let src_name = mv
                                                .src
                                                .file_name()
                                                .and_then(|n| n.to_str())
                                                .unwrap_or(fallback_ui_2.as_str());
                                            let dest_parent = mv
                                                .dest
                                                .parent()
                                                .map(|p| p.display().to_string())
                                                .unwrap_or_else(|| mv.dest.display().to_string());

                                            egui::Frame::none()
                                                .fill(Color32::from_rgba_unmultiplied(0, 0, 0, 28))
                                                .rounding(Rounding::same(6.0))
                                                .inner_margin(egui::Margin::symmetric(10.0, 6.0))
                                                .show(ui, |ui| {
                                                    ui.set_width(ui.available_width());
                                                    ui.horizontal_wrapped(|ui| {
                                                        ui.colored_label(
                                                            Color32::from_rgb(125, 195, 255),
                                                            format!("[{}]", mv.rule_id),
                                                        );
                                                        ui.strong(src_name);
                                                        ui.colored_label(
                                                            Color32::from_rgb(140, 152, 165),
                                                            "→",
                                                        );
                                                        ui.colored_label(
                                                            Color32::from_rgb(185, 196, 208),
                                                            dest_parent,
                                                        );
                                                    });
                                                });
                                            ui.add_space(4.0);
                                        }
                                    });
                                ui.add_space(10.0);
                            }
                        });
                }
            }
        });
    }
}


fn load_journal_batches(journal_path: &std::path::Path) -> Vec<JournalBatch> {
    let Ok(raw) = std::fs::read_to_string(journal_path) else {
        return Vec::new();
    };
    serde_json::from_str::<Vec<JournalBatch>>(&raw).unwrap_or_default()
}


fn install_unicode_fonts(ctx: &egui::Context) {
    static FONTS_INSTALLED: std::sync::OnceLock<()> = std::sync::OnceLock::new();
    if FONTS_INSTALLED.get().is_some() {
        return;
    }
    let candidates = [
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
        "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/truetype/noto/NotoSansJP-Regular.ttf",
        "/usr/share/fonts/truetype/noto/NotoSansKR-Regular.ttf",
        "/usr/share/fonts/truetype/noto/NotoSansSC-Regular.ttf",
        "/usr/share/fonts/truetype/noto/NotoSansDevanagari-Regular.ttf",
        "/usr/share/fonts/truetype/noto/NotoSansMongolian-Regular.ttf",
        "/usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf",
        "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    ];
    let mut fonts = egui::FontDefinitions::default();
    let mut added_any = false;
    for (idx, path) in candidates.iter().enumerate() {
        if let Ok(bytes) = std::fs::read(path) {
            let fname = format!("canopy_unicode_{idx}");
            fonts.font_data.insert(fname.clone(), egui::FontData::from_owned(bytes));
            if let Some(fam) = fonts.families.get_mut(&egui::FontFamily::Proportional) {
                fam.push(fname.clone());
            }
            if let Some(fam) = fonts.families.get_mut(&egui::FontFamily::Monospace) {
                fam.push(fname);
            }
            added_any = true;
        }
    }
    if added_any {
        ctx.set_fonts(fonts);
    }
    let _ = FONTS_INSTALLED.set(());
}

fn load_app_icon() -> Option<egui::IconData> {
    let img = image::load_from_memory(CANOPY_LOGO_PNG).ok()?.into_rgba8();
    let (width, height) = img.dimensions();
    Some(egui::IconData {
        rgba: img.into_raw(),
        width,
        height,
    })
}

fn main() -> eframe::Result {
    let mut viewport = egui::ViewportBuilder::default()
        .with_inner_size([1180.0, 720.0])
        .with_maximized(true)
        .with_app_id("canopy");
    if let Some(icon) = load_app_icon() {
        viewport = viewport.with_icon(icon);
    }
    let options = eframe::NativeOptions {
        viewport,
        ..Default::default()
    };
    eframe::run_native(
        "Canopy",
        options,
        Box::new(|cc| Ok(Box::new(OrganizerApp::new(cc)))),
    )
}
