package com.canopy.organizer

import java.util.Locale

data class UiStrings(
    val code: String,
    val nativeName: String,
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
    val all: List<UiStrings> = listOf(
        UiStrings(
            "tr", "Türkçe", "Plan", "Servis", "Kurallar", "Kopyalar",
            "Planla", "Uygula", "Geri Al", "Kaydet", "Sıfırla", "Tara", "Kopyala", "İzin Ver",
            "Dosya erişimi gerekli", "Bildirim izni gerekli", "Shizuku izni gerekli",
            "İzleyici", "HTTP Köprü", "Shizuku", "Port",
            "Hazır", "Bekleyen işlem yok", "Kopya bulunamadı", "Kaydedildi", "Kopyalandı", "Varsayılan yüklendi",
            { "$it işlem" }, { "$it taşındı" }, { "$it geri alındı" }, { "$it grup" },
            "Tut", "Aktif", "Kapalı", "Sistem"
        ),
        UiStrings(
            "en", "English", "Plan", "Service", "Rules", "Duplicates",
            "Plan", "Apply", "Undo", "Save", "Reset", "Scan", "Copy", "Grant",
            "File access required", "Notifications required", "Shizuku permission required",
            "Watcher", "HTTP Bridge", "Shizuku", "Port",
            "Ready", "No pending moves", "No duplicates", "Saved", "Copied", "Defaults restored",
            { "$it moves" }, { "$it moved" }, { "$it undone" }, { "$it groups" },
            "Keep", "Active", "Off", "System"
        ),
        UiStrings(
            "de", "Deutsch", "Plan", "Dienst", "Regeln", "Duplikate",
            "Planen", "Anwenden", "Rückgängig", "Speichern", "Zurücksetzen", "Scannen", "Kopieren", "Erlauben",
            "Dateizugriff erforderlich", "Benachrichtigungen erforderlich", "Shizuku-Berechtigung erforderlich",
            "Überwachung", "HTTP-Brücke", "Shizuku", "Port",
            "Bereit", "Keine Änderungen", "Keine Duplikate", "Gespeichert", "Kopiert", "Standard geladen",
            { "$it Dateien" }, { "$it verschoben" }, { "$it widerrufen" }, { "$it Gruppen" },
            "Behalten", "Aktiv", "Aus", "System"
        ),
        UiStrings(
            "fr", "Français", "Plan", "Service", "Règles", "Doublons",
            "Planifier", "Appliquer", "Annuler", "Enregistrer", "Réinitialiser", "Analyser", "Copier", "Autoriser",
            "Accès fichiers requis", "Notifications requises", "Autorisation Shizuku requise",
            "Moniteur", "Pont HTTP", "Shizuku", "Port",
            "Prêt", "Aucun déplacement", "Aucun doublon", "Enregistré", "Copié", "Défauts restaurés",
            { "$it fichiers" }, { "$it déplacés" }, { "$it annulés" }, { "$it groupes" },
            "Garder", "Actif", "Arrêt", "Système"
        ),
        UiStrings(
            "es", "Español", "Plan", "Servicio", "Reglas", "Duplicados",
            "Planificar", "Aplicar", "Deshacer", "Guardar", "Restablecer", "Escanear", "Copiar", "Permitir",
            "Acceso a archivos requerido", "Notificaciones requeridas", "Permiso Shizuku requerido",
            "Monitor", "Puente HTTP", "Shizuku", "Puerto",
            "Listo", "Sin cambios", "Sin duplicados", "Guardado", "Copiado", "Restablecido",
            { "$it archivos" }, { "$it movidos" }, { "$it deshechos" }, { "$it grupos" },
            "Conservar", "Activo", "Inactivo", "Sistema"
        ),
        UiStrings(
            "it", "Italiano", "Piano", "Servizio", "Regole", "Duplicati",
            "Pianifica", "Applica", "Annulla", "Salva", "Ripristina", "Scansiona", "Copia", "Consenti",
            "Accesso file richiesto", "Notifiche richieste", "Permesso Shizuku richiesto",
            "Monitor", "Bridge HTTP", "Shizuku", "Porta",
            "Pronto", "Nessuna operazione", "Nessun duplicato", "Salvato", "Copiato", "Predefiniti caricati",
            { "$it file" }, { "$it spostati" }, { "$it annullati" }, { "$it gruppi" },
            "Mantieni", "Attivo", "Off", "Sistema"
        ),
        UiStrings(
            "pt", "Português", "Plano", "Serviço", "Regras", "Duplicados",
            "Planejar", "Aplicar", "Desfazer", "Salvar", "Redefinir", "Verificar", "Copiar", "Permitir",
            "Acesso a arquivos necessário", "Notificações necessárias", "Permissão Shizuku necessária",
            "Monitor", "Ponte HTTP", "Shizuku", "Porta",
            "Pronto", "Sem pendências", "Sem duplicados", "Salvo", "Copiado", "Padrão restaurado",
            { "$it arquivos" }, { "$it movidos" }, { "$it desfeitos" }, { "$it grupos" },
            "Manter", "Ativo", "Desligado", "Sistema"
        ),
        UiStrings(
            "ru", "Русский", "План", "Служба", "Правила", "Дубликаты",
            "План", "Применить", "Отменить", "Сохранить", "Сбросить", "Сканировать", "Копировать", "Разрешить",
            "Нужен доступ к файлам", "Нужны уведомления", "Нужен доступ Shizuku",
            "Монитор", "HTTP-мост", "Shizuku", "Порт",
            "Готово", "Нет задач", "Дубликатов нет", "Сохранено", "Скопировано", "Сброшено",
            { "$it файлов" }, { "Перемещено: $it" }, { "Отменено: $it" }, { "Групп: $it" },
            "Оставить", "Вкл", "Выкл", "Система"
        ),
        UiStrings(
            "ar", "العربية", "الخطة", "الخدمة", "القواعد", "المكررات",
            "تخطيط", "تطبيق", "تراجع", "حفظ", "إعادة", "فحص", "نسخ", "سماح",
            "مطلوب إذن الملفات", "مطلوب إذن الإشعارات", "مطلوب إذن Shizuku",
            "المراقب", "جسر HTTP", "Shizuku", "المنفذ",
            "جاهز", "لا توجد عمليات", "لا توجد مكررات", "تم الحفظ", "تم النسخ", "تمت الاستعادة",
            { "$it عناصر" }, { "نُقل $it" }, { "تراجع $it" }, { "$it مجموعات" },
            "احتفاظ", "نشط", "متوقف", "النظام"
        ),
        UiStrings(
            "hi", "हिन्दी", "योजना", "सेवा", "नियम", "डुप्लिकेट",
            "योजना", "लागू करें", "पूर्ववत", "सहेजें", "रीसेट", "स्कैन", "कॉपी", "अनुमति दें",
            "फ़ाइल पहुँच आवश्यक", "सूचना अनुमति आवश्यक", "Shizuku अनुमति आवश्यक",
            "वॉचर", "HTTP ब्रिज", "Shizuku", "पोर्ट",
            "तैयार", "कोई कार्य नहीं", "कोई डुप्लिकेट नहीं", "सहेजा गया", "कॉपी किया गया", "रीसेट किया गया",
            { "$it फ़ाइलें" }, { "$it स्थानांतरित" }, { "$it पूर्ववत" }, { "$it समूह" },
            "रखें", "सक्रिय", "बंद", "सिस्टम"
        ),
        UiStrings(
            "ja", "日本語", "計画", "サービス", "ルール", "重複",
            "計画", "適用", "戻す", "保存", "初期化", "スキャン", "コピー", "許可",
            "ファイルアクセスが必要です", "通知権限が必要です", "Shizuku権限が必要です",
            "監視", "HTTPブリッジ", "Shizuku", "ポート",
            "準備完了", "移動予定なし", "重複なし", "保存しました", "コピーしました", "初期化しました",
            { "$it 件" }, { "$it 件移動" }, { "$it 件取消" }, { "$it グループ" },
            "保持", "有効", "停止", "システム"
        ),
        UiStrings(
            "ko", "한국어", "계획", "서비스", "규칙", "중복",
            "계획", "적용", "취소", "저장", "초기화", "스캔", "복사", "허용",
            "파일 접근 권한 필요", "알림 권한 필요", "Shizuku 권한 필요",
            "감시", "HTTP 브리지", "Shizuku", "포트",
            "준비됨", "대기 항목 없음", "중복 없음", "저장됨", "복사됨", "초기화됨",
            { "$it 건" }, { "$it 건 이동" }, { "$it 건 취소" }, { "$it 그룹" },
            "유지", "활성", "꺼짐", "시스템"
        ),
        UiStrings(
            "pl", "Polski", "Plan", "Usługa", "Reguły", "Duplikaty",
            "Planuj", "Zastosuj", "Cofnij", "Zapisz", "Resetuj", "Skanuj", "Kopiuj", "Zezwól",
            "Wymagany dostęp do plików", "Wymagane powiadomienia", "Wymagane uprawnienie Shizuku",
            "Monitor", "Most HTTP", "Shizuku", "Port",
            "Gotowe", "Brak zadań", "Brak duplikatów", "Zapisano", "Skopiowano", "Przywrócono",
            { "$it plików" }, { "Przeniesiono: $it" }, { "Cofnięto: $it" }, { "Grupy: $it" },
            "Zachowaj", "Aktywny", "Wył.", "System"
        ),
        UiStrings(
            "nl", "Nederlands", "Plan", "Service", "Regels", "Duplicaten",
            "Plannen", "Toepassen", "Ongedaan", "Opslaan", "Herstellen", "Scannen", "Kopiëren", "Toestaan",
            "Bestandstoegang vereist", "Meldingen vereist", "Shizuku-toegang vereist",
            "Monitor", "HTTP-bridge", "Shizuku", "Poort",
            "Gereed", "Geen acties", "Geen duplicaten", "Opgeslagen", "Gekopieerd", "Hersteld",
            { "$it items" }, { "$it verplaatst" }, { "$it hersteld" }, { "$it groepen" },
            "Bewaren", "Actief", "Uit", "Systeem"
        ),
        UiStrings(
            "sv", "Svenska", "Plan", "Tjänst", "Regler", "Dubbletter",
            "Planera", "Verkställ", "Ångra", "Spara", "Återställ", "Skanna", "Kopiera", "Tillåt",
            "Filåtkomst krävs", "Aviseringar krävs", "Shizuku-behörighet krävs",
            "Övervakare", "HTTP-brygga", "Shizuku", "Port",
            "Redo", "Inga ändringar", "Inga dubbletter", "Sparat", "Kopierat", "Återställt",
            { "$it filer" }, { "$it flyttade" }, { "$it ångrade" }, { "$it grupper" },
            "Behåll", "Aktiv", "Av", "System"
        ),
        UiStrings(
            "nb", "Norsk", "Plan", "Tjeneste", "Regler", "Duplikater",
            "Planlegg", "Bruk", "Angre", "Lagre", "Tilbakestill", "Skann", "Kopier", "Tillat",
            "Filtilgang kreves", "Varsler kreves", "Shizuku-tilgang kreves",
            "Overvåker", "HTTP-bro", "Shizuku", "Port",
            "Klar", "Ingen endringer", "Ingen duplikater", "Lagret", "Kopiert", "Tilbakestilt",
            { "$it filer" }, { "$it flyttet" }, { "$it angret" }, { "$it grupper" },
            "Behold", "Aktiv", "Av", "System"
        ),
        UiStrings(
            "fi", "Suomi", "Suunnitelma", "Palvelu", "Säännöt", "Kaksoiskappaleet",
            "Suunnittele", "Käytä", "Kumoa", "Tallenna", "Palauta", "Skannaa", "Kopioi", "Salli",
            "Tiedosto-oikeus vaaditaan", "Ilmoituslupa vaaditaan", "Shizuku-lupa vaaditaan",
            "Valvoja", "HTTP-silta", "Shizuku", "Portti",
            "Valmis", "Ei siirtoja", "Ei kaksoiskappaleita", "Tallennettu", "Kopioitu", "Palautettu",
            { "$it tiedostoa" }, { "$it siirretty" }, { "$it kumottu" }, { "$it ryhmää" },
            "Säilytä", "Päällä", "Pois", "Järjestelmä"
        ),
        UiStrings(
            "cs", "Čeština", "Plán", "Služba", "Pravidla", "Duplikáty",
            "Plánovat", "Použít", "Zpět", "Uložit", "Obnovit", "Skenovat", "Kopírovat", "Povolit",
            "Vyžadován přístup k souborům", "Vyžadována oznámení", "Vyžadováno Shizuku",
            "Hlídač", "HTTP most", "Shizuku", "Port",
            "Připraveno", "Žádné přesuny", "Žádné duplikáty", "Uloženo", "Zkopírováno", "Obnoveno",
            { "$it souborů" }, { "Přesunuto: $it" }, { "Vráceno: $it" }, { "Skupin: $it" },
            "Ponechat", "Aktivní", "Vyp.", "Systém"
        ),
        UiStrings(
            "uk", "Українська", "План", "Служба", "Правила", "Дублікати",
            "План", "Застосувати", "Скасувати", "Зберегти", "Скинути", "Сканувати", "Копіювати", "Дозволити",
            "Потрібен доступ до файлів", "Потрібні сповіщення", "Потрібен дозвіл Shizuku",
            "Монітор", "HTTP-міст", "Shizuku", "Порт",
            "Готово", "Немає змін", "Дублікатів немає", "Збережено", "Скопійовано", "Скинуто",
            { "$it файлів" }, { "Переміщено: $it" }, { "Скасовано: $it" }, { "Груп: $it" },
            "Залишити", "Увімк", "Вимк", "Система"
        )
    )

    fun resolve(storedCode: String): UiStrings {
        val code = if (storedCode == "auto") Locale.getDefault().language.lowercase() else storedCode
        return all.firstOrNull { it.code == code } ?: all.first { it.code == "en" }
    }
}
