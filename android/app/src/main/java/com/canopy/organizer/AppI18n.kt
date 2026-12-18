package com.canopy.organizer

import android.content.Context
import org.json.JSONObject
import java.util.Locale

data class UiStrings(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val searchLangPlaceholder: String,
    val tabPlan: String,
    val tabService: String,
    val tabRules: String,
    val tabDupes: String,
    val plan: String,
    val apply: String,
    val undo: String,
    val save: String,
    val reset: String,
    val scan: String,
    val copy: String,
    val grant: String,
    val permFiles: String,
    val permNotif: String,
    val permShizuku: String,
    val watcher: String,
    val bridge: String,
    val shizuku: String,
    val port: String,
    val statusReady: String,
    val statusNoMoves: String,
    val statusNoDupes: String,
    val statusSaved: String,
    val statusCopied: String,
    val statusReset: String,
    val plannedCount: (Int) -> String,
    val movedCount: (Int) -> String,
    val undoneCount: (Int) -> String,
    val groupsCount: (Int) -> String,
    val keep: String,
    val active: String,
    val off: String,
    val autoLang: String
)

object AppI18n {
    private val englishFallback = UiStrings(
        code = "en",
        nativeName = "English",
        englishName = "English",
        searchLangPlaceholder = "Search language (name, code)...",
        tabPlan = "Plan",
        tabService = "Service",
        tabRules = "Rules",
        tabDupes = "Duplicates",
        plan = "Plan",
        apply = "Apply",
        undo = "Undo",
        save = "Save",
        reset = "Reset",
        scan = "Scan",
        copy = "Copy",
        grant = "Grant",
        permFiles = "File access required",
        permNotif = "Notifications required",
        permShizuku = "Shizuku permission required",
        watcher = "Watcher",
        bridge = "HTTP Bridge",
        shizuku = "Shizuku",
        port = "Port",
        statusReady = "Ready",
        statusNoMoves = "No pending moves",
        statusNoDupes = "No duplicates",
        statusSaved = "Saved",
        statusCopied = "Copied",
        statusReset = "Defaults restored",
        plannedCount = { "$it moves" },
        movedCount = { "$it moved" },
        undoneCount = { "$it undone" },
        groupsCount = { "$it groups" },
        keep = "Keep",
        active = "Active",
        off = "Off",
        autoLang = "System"
    )

    private val builtInOverrides: Map<String, UiStrings> = listOf(
        UiStrings(
            "tr", "Türkçe", "Turkish", "Dil ara (ad, kod)...",
            "Plan", "Servis", "Kurallar", "Kopyalar",
            "Planla", "Uygula", "Geri Al", "Kaydet", "Sıfırla", "Tara", "Kopyala", "İzin Ver",
            "Dosya erişimi gerekli", "Bildirim izni gerekli", "Shizuku izni gerekli",
            "İzleyici", "HTTP Köprü", "Shizuku", "Port",
            "Hazır", "Bekleyen işlem yok", "Kopya bulunamadı", "Kaydedildi", "Kopyalandı", "Varsayılan yüklendi",
            { "$it işlem" }, { "$it taşındı" }, { "$it geri alındı" }, { "$it grup" },
            "Tut", "Aktif", "Kapalı", "Sistem"
        ),
        englishFallback,
        UiStrings(
            "de", "Deutsch", "German", "Sprache suchen (Name, Code)...",
            "Plan", "Dienst", "Regeln", "Duplikate",
            "Planen", "Anwenden", "Rückgängig", "Speichern", "Zurücksetzen", "Scannen", "Kopieren", "Erlauben",
            "Dateizugriff erforderlich", "Benachrichtigungen erforderlich", "Shizuku-Berechtigung erforderlich",
            "Überwachung", "HTTP-Brücke", "Shizuku", "Port",
            "Bereit", "Keine Änderungen", "Keine Duplikate", "Gespeichert", "Kopiert", "Standard geladen",
            { "$it Dateien" }, { "$it verschoben" }, { "$it widerrufen" }, { "$it Gruppen" },
            "Behalten", "Aktiv", "Aus", "System"
        ),
        UiStrings(
            "fr", "Français", "French", "Rechercher une langue (nom, code)...",
            "Plan", "Service", "Règles", "Doublons",
            "Planifier", "Appliquer", "Annuler", "Enregistrer", "Réinitialiser", "Analyser", "Copier", "Autoriser",
            "Accès fichiers requis", "Notifications requises", "Autorisation Shizuku requise",
            "Moniteur", "Pont HTTP", "Shizuku", "Port",
            "Prêt", "Aucun déplacement", "Aucun doublon", "Enregistré", "Copié", "Défauts restaurés",
            { "$it fichiers" }, { "$it déplacés" }, { "$it annulés" }, { "$it groupes" },
            "Garder", "Actif", "Arrêt", "Système"
        ),
        UiStrings(
            "es", "Español", "Spanish", "Buscar idioma (nombre, código)...",
            "Plan", "Servicio", "Reglas", "Duplicados",
            "Planificar", "Aplicar", "Deshacer", "Guardar", "Restablecer", "Escanear", "Copiar", "Permitir",
            "Acceso a archivos requerido", "Notificaciones requeridas", "Permiso Shizuku requerido",
            "Monitor", "Puente HTTP", "Shizuku", "Puerto",
            "Listo", "Sin cambios", "Sin duplicados", "Guardado", "Copiado", "Restablecido",
            { "$it archivos" }, { "$it movidos" }, { "$it deshechos" }, { "$it grupos" },
            "Conservar", "Activo", "Inactivo", "Sistema"
        ),
        UiStrings(
            "it", "Italiano", "Italian", "Cerca lingua (nome, codice)...",
            "Piano", "Servizio", "Regole", "Duplicati",
            "Pianifica", "Applica", "Annulla", "Salva", "Ripristina", "Scansiona", "Copia", "Consenti",
            "Accesso file richiesto", "Notifiche richieste", "Permesso Shizuku richiesto",
            "Monitor", "Bridge HTTP", "Shizuku", "Porta",
            "Pronto", "Nessuna operazione", "Nessun duplicato", "Salvato", "Copiato", "Predefiniti caricati",
            { "$it file" }, { "$it spostati" }, { "$it annullati" }, { "$it gruppi" },
            "Mantieni", "Attivo", "Off", "Sistema"
        ),
        UiStrings(
            "pt", "Português", "Portuguese", "Buscar idioma (nome, código)...",
            "Plano", "Serviço", "Regras", "Duplicados",
            "Planejar", "Aplicar", "Desfazer", "Salvar", "Redefinir", "Verificar", "Copiar", "Permitir",
            "Acesso a arquivos necessário", "Notificações necessárias", "Permissão Shizuku necessária",
            "Monitor", "Ponte HTTP", "Shizuku", "Porta",
            "Pronto", "Sem pendências", "Sem duplicados", "Salvo", "Copiado", "Padrão restaurado",
            { "$it arquivos" }, { "$it movidos" }, { "$it desfeitos" }, { "$it grupos" },
            "Manter", "Ativo", "Desligado", "Sistema"
        ),
        UiStrings(
            "ru", "Русский", "Russian", "Поиск языка (название, код)...",
            "План", "Служба", "Правила", "Дубликаты",
            "План", "Применить", "Отменить", "Сохранить", "Сбросить", "Сканировать", "Копировать", "Разрешить",
            "Нужен доступ к файлам", "Нужны уведомления", "Нужен доступ Shizuku",
            "Монитор", "HTTP-мост", "Shizuku", "Порт",
            "Готово", "Нет задач", "Дубликатов нет", "Сохранено", "Скопировано", "Сброшено",
            { "$it файлов" }, { "Перемещено: $it" }, { "Отменено: $it" }, { "Групп: $it" },
            "Оставить", "Вкл", "Выкл", "Система"
        ),
        UiStrings(
            "ar", "العربية", "Arabic", "ابحث عن لغة (الاسم، الرمز)...",
            "الخطة", "الخدمة", "القواعد", "المكررات",
            "تخطيط", "تطبيق", "تراجع", "حفظ", "إعادة", "فحص", "نسخ", "سماح",
            "مطلوب إذن الملفات", "مطلوب إذن الإشعارات", "مطلوب إذن Shizuku",
            "المراقب", "جسر HTTP", "Shizuku", "المنفذ",
            "جاهز", "لا توجد عمليات", "لا توجد مكررات", "تم الحفظ", "تم النسخ", "تمت الاستعادة",
            { "$it عناصر" }, { "نُقل $it" }, { "تراجع $it" }, { "$it مجموعات" },
            "احتفاظ", "نشط", "متوقف", "النظام"
        ),
        UiStrings(
            "hi", "हिन्दी", "Hindi", "भाषा खोजें (नाम, कोड)...",
            "योजना", "सेवा", "नियम", "डुप्लिकेट",
            "योजना", "लागू करें", "पूर्ववत", "सहेजें", "रीसेट", "स्कैन", "कॉपी", "अनुमति दें",
            "फ़ाइल पहुँच आवश्यक", "सूचना अनुमति आवश्यक", "Shizuku अनुमति आवश्यक",
            "वॉचर", "HTTP ब्रिज", "Shizuku", "पोर्ट",
            "तैयार", "कोई कार्य नहीं", "कोई डुप्लिकेट नहीं", "सहेजा गया", "कॉपी किया गया", "रीसेट किया गया",
            { "$it फ़ाइलें" }, { "$it स्थानांतरित" }, { "$it पूर्ववत" }, { "$it समूह" },
            "रखें", "सक्रिय", "बंद", "सिस्टम"
        ),
        UiStrings(
            "ja", "日本語", "Japanese", "言語を検索 (名前、コード)...",
            "計画", "サービス", "ルール", "重複",
            "計画", "適用", "戻す", "保存", "初期化", "スキャン", "コピー", "許可",
            "ファイルアクセスが必要です", "通知権限が必要です", "Shizuku権限が必要です",
            "監視", "HTTPブリッジ", "Shizuku", "ポート",
            "準備完了", "移動予定なし", "重複なし", "保存しました", "コピーしました", "初期化しました",
            { "$it 件" }, { "$it 件移動" }, { "$it 件取消" }, { "$it グループ" },
            "保持", "有効", "停止", "システム"
        ),
        UiStrings(
            "ko", "한국어", "Korean", "언어 검색 (이름, 코드)...",
            "계획", "서비스", "규칙", "중복",
            "계획", "적용", "취소", "저장", "초기화", "스캔", "복사", "허용",
            "파일 접근 권한 필요", "알림 권한 필요", "Shizuku 권한 필요",
            "감시", "HTTP 브리지", "Shizuku", "포트",
            "준비됨", "대기 항목 없음", "중복 없음", "저장됨", "복사됨", "초기화됨",
            { "$it 건" }, { "$it 건 이동" }, { "$it 건 취소" }, { "$it 그룹" },
            "유지", "활성", "꺼짐", "시스템"
        ),
        UiStrings(
            "pl", "Polski", "Polish", "Szukaj języka (nazwa, kod)...",
            "Plan", "Usługa", "Reguły", "Duplikaty",
            "Planuj", "Zastosuj", "Cofnij", "Zapisz", "Resetuj", "Skanuj", "Kopiuj", "Zezwól",
            "Wymagany dostęp do plików", "Wymagane powiadomienia", "Wymagane uprawnienie Shizuku",
            "Monitor", "Most HTTP", "Shizuku", "Port",
            "Gotowe", "Brak zadań", "Brak duplikatów", "Zapisano", "Skopiowano", "Przywrócono",
            { "$it plików" }, { "Przeniesiono: $it" }, { "Cofnięto: $it" }, { "Grupy: $it" },
            "Zachowaj", "Aktywny", "Wył.", "System"
        ),
        UiStrings(
            "nl", "Nederlands", "Dutch", "Taal zoeken (naam, code)...",
            "Plan", "Service", "Regels", "Duplicaten",
            "Plannen", "Toepassen", "Ongedaan", "Opslaan", "Herstellen", "Scannen", "Kopiëren", "Toestaan",
            "Bestandstoegang vereist", "Meldingen vereist", "Shizuku-toegang vereist",
            "Monitor", "HTTP-bridge", "Shizuku", "Poort",
            "Gereed", "Geen acties", "Geen duplicaten", "Opgeslagen", "Gekopieerd", "Hersteld",
            { "$it items" }, { "$it verplaatst" }, { "$it hersteld" }, { "$it groepen" },
            "Bewaren", "Actief", "Uit", "Systeem"
        ),
        UiStrings(
            "sv", "Svenska", "Swedish", "Sök språk (namn, kod)...",
            "Plan", "Tjänst", "Regler", "Dubbletter",
            "Planera", "Verkställ", "Ångra", "Spara", "Återställ", "Skanna", "Kopiera", "Tillåt",
            "Filåtkomst krävs", "Aviseringar krävs", "Shizuku-behörighet krävs",
            "Övervakare", "HTTP-brygga", "Shizuku", "Port",
            "Redo", "Inga ändringar", "Inga dubbletter", "Sparat", "Kopierat", "Återställt",
            { "$it filer" }, { "$it flyttade" }, { "$it ångrade" }, { "$it grupper" },
            "Behåll", "Aktiv", "Av", "System"
        ),
        UiStrings(
            "nb", "Norsk", "Norwegian", "Søk etter språk (navn, kode)...",
            "Plan", "Tjeneste", "Regler", "Duplikater",
            "Planlegg", "Bruk", "Angre", "Lagre", "Tilbakestill", "Skann", "Kopier", "Tillat",
            "Filtilgang kreves", "Varsler kreves", "Shizuku-tilgang kreves",
            "Overvåker", "HTTP-bro", "Shizuku", "Port",
            "Klar", "Ingen endringer", "Ingen duplikater", "Lagret", "Kopiert", "Tilbakestilt",
            { "$it filer" }, { "$it flyttet" }, { "$it angret" }, { "$it grupper" },
            "Behold", "Aktiv", "Av", "System"
        ),
        UiStrings(
            "fi", "Suomi", "Finnish", "Etsi kieltä (nimi, koodi)...",
            "Suunnitelma", "Palvelu", "Säännöt", "Kaksoiskappaleet",
            "Suunnittele", "Käytä", "Kumoa", "Tallenna", "Palauta", "Skannaa", "Kopioi", "Salli",
            "Tiedosto-oikeus vaaditaan", "Ilmoituslupa vaaditaan", "Shizuku-lupa vaaditaan",
            "Valvoja", "HTTP-silta", "Shizuku", "Portti",
            "Valmis", "Ei siirtoja", "Ei kaksoiskappaleita", "Tallennettu", "Kopioitu", "Palautettu",
            { "$it tiedostoa" }, { "$it siirretty" }, { "$it kumottu" }, { "$it ryhmää" },
            "Säilytä", "Päällä", "Pois", "Järjestelmä"
        ),
        UiStrings(
            "cs", "Čeština", "Czech", "Hledat jazyk (název, kód)...",
            "Plán", "Služba", "Pravidla", "Duplikáty",
            "Plánovat", "Použít", "Zpět", "Uložit", "Obnovit", "Skenovat", "Kopírovat", "Povolit",
            "Vyžadován přístup k souborům", "Vyžadována oznámení", "Vyžadováno Shizuku",
            "Hlídač", "HTTP most", "Shizuku", "Port",
            "Připraveno", "Žádné přesuny", "Žádné duplikáty", "Uloženo", "Zkopírováno", "Obnoveno",
            { "$it souborů" }, { "Přesunuto: $it" }, { "Vráceno: $it" }, { "Skupin: $it" },
            "Ponechat", "Aktivní", "Vyp.", "Systém"
        ),
        UiStrings(
            "uk", "Українська", "Ukrainian", "Пошук мови (назва, код)...",
            "План", "Служба", "Правила", "Дублікати",
            "План", "Застосувати", "Скасувати", "Зберегти", "Скинути", "Сканувати", "Копіювати", "Дозволити",
            "Потрібен доступ до файлів", "Потрібні сповіщення", "Потрібен дозвіл Shizuku",
            "Монітор", "HTTP-міст", "Shizuku", "Порт",
            "Готово", "Немає змін", "Дублікатів немає", "Збережено", "Скопійовано", "Скинуто",
            { "$it файлів" }, { "Переміщено: $it" }, { "Скасовано: $it" }, { "Груп: $it" },
            "Залишити", "Увімк", "Вимк", "Система"
        )
    ).associateBy { it.code }

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var catalog: List<UiStrings> = builtInOverrides.values.sortedBy { it.englishName }

    val all: List<UiStrings>
        get() = catalog

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val assetManager = context.assets
            val files = try {
                assetManager.list("locales")
                    ?.filter { it.endsWith(".json") }
                    ?.sorted()
                    .orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }

            if (files.isNotEmpty()) {
                val parsed = mutableListOf<UiStrings>()
                for (fileName in files) {
                    try {
                        val jsonText = assetManager.open("locales/$fileName")
                            .bufferedReader(Charsets.UTF_8)
                            .use { it.readText() }
                        val obj = JSONObject(jsonText)
                        val code = obj.optString("_lang_code", fileName.removeSuffix(".json"))
                            .lowercase(Locale.ROOT)
                            .ifBlank { fileName.removeSuffix(".json").lowercase(Locale.ROOT) }
                        val override = builtInOverrides[code]
                        if (override != null) {
                            // Prefer desktop JSON metadata & search placeholder if available
                            val nativeName = obj.optString("_lang_native", override.nativeName)
                                .ifBlank { override.nativeName }
                            val englishName = obj.optString("_lang_en", override.englishName)
                                .ifBlank { override.englishName }
                            val searchHint = obj.optString("search.lang_placeholder", override.searchLangPlaceholder)
                                .ifBlank { override.searchLangPlaceholder }
                            parsed += override.copy(
                                nativeName = nativeName,
                                englishName = englishName,
                                searchLangPlaceholder = searchHint
                            )
                        } else {
                            parsed += fromJson(code, obj)
                        }
                    } catch (_: Throwable) {
                        // Skip malformed locale file without crashing startup
                    }
                }
                if (parsed.isNotEmpty()) {
                    catalog = parsed.sortedWith(
                        compareBy<UiStrings> { it.englishName.lowercase(Locale.ROOT) }
                            .thenBy { it.code }
                    )
                }
            }
            loaded = true
        }
    }

    private fun fromJson(code: String, obj: JSONObject): UiStrings {
        fun str(key: String, fallback: String): String =
            obj.optString(key, "").trim().ifBlank { fallback }

        val nativeName = str("_lang_native", code.uppercase(Locale.ROOT))
        val englishName = str("_lang_en", nativeName)
        val filesCountTpl = str("logs.files_count", "{count} files")
        val applyDoneTpl = str("apply.done", "{count} moved")
        val undoDoneTpl = str("undo.done", "{count} undone")
        val rawKeep = str("dupes.group", "")
            .substringAfterLast("—", "")
            .substringBefore(":", "")
            .trim()
            .ifBlank { englishFallback.keep }

        return UiStrings(
            code = code,
            nativeName = nativeName,
            englishName = englishName,
            searchLangPlaceholder = str("search.lang_placeholder", englishFallback.searchLangPlaceholder),
            tabPlan = str("tab.preview", englishFallback.tabPlan),
            tabService = englishFallback.tabService,
            tabRules = str("tab.rules", englishFallback.tabRules),
            tabDupes = str("tab.duplicates", englishFallback.tabDupes),
            plan = str("btn.refresh", englishFallback.plan),
            apply = str("btn.apply", englishFallback.apply),
            undo = str("btn.undo", englishFallback.undo),
            save = str("btn.save", englishFallback.save),
            reset = str("btn.clear", englishFallback.reset),
            scan = str("btn.scan_dupes", englishFallback.scan),
            copy = englishFallback.copy,
            grant = englishFallback.grant,
            permFiles = englishFallback.permFiles,
            permNotif = englishFallback.permNotif,
            permShizuku = englishFallback.permShizuku,
            watcher = englishFallback.watcher,
            bridge = englishFallback.bridge,
            shizuku = englishFallback.shizuku,
            port = englishFallback.port,
            statusReady = englishFallback.statusReady,
            statusNoMoves = str("empty.preview", englishFallback.statusNoMoves),
            statusNoDupes = str("dupes.none", englishFallback.statusNoDupes),
            statusSaved = englishFallback.statusSaved,
            statusCopied = englishFallback.statusCopied,
            statusReset = englishFallback.statusReset,
            plannedCount = { count -> filesCountTpl.replace("{count}", count.toString()) },
            movedCount = { count -> applyDoneTpl.replace("{count}", count.toString()) },
            undoneCount = { count -> undoDoneTpl.replace("{count}", count.toString()) },
            groupsCount = { count -> "$count ${str("tab.duplicates", "groups")}" },
            keep = rawKeep,
            active = englishFallback.active,
            off = englishFallback.off,
            autoLang = englishFallback.autoLang
        )
    }

    fun resolve(storedCode: String): UiStrings {
        val code = if (storedCode == "auto") {
            Locale.getDefault().language.lowercase(Locale.ROOT)
        } else {
            storedCode.lowercase(Locale.ROOT)
        }
        return catalog.firstOrNull { it.code == code }
            ?: builtInOverrides[code]
            ?: catalog.firstOrNull { it.code == "en" }
            ?: englishFallback
    }
}
