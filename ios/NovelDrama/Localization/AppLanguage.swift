import Foundation

public struct AppLanguageOption: Identifiable, Hashable {
    public let tag: String
    public let label: String
    public var id: String { tag }

    public init(tag: String, label: String) {
        self.tag = tag
        self.label = label
    }
}

/// Seven-language in-app localization layer matching the Android pure-drama white-label copy.
public enum AppLanguage {
    public static let options: [AppLanguageOption] = [
        AppLanguageOption(tag: "en", label: "English"),
        AppLanguageOption(tag: "pt-BR", label: "Português"),
        AppLanguageOption(tag: "es", label: "Español"),
        AppLanguageOption(tag: "fr", label: "Français"),
        AppLanguageOption(tag: "id", label: "Bahasa Indonesia"),
        AppLanguageOption(tag: "zh-CN", label: "简体中文"),
        AppLanguageOption(tag: "zh-TW", label: "繁體中文")
    ]

    public static func defaultTag(preferredLanguages: [String] = Locale.preferredLanguages) -> String {
        guard let first = preferredLanguages.first?.lowercased() else { return "en" }
        if first.contains("zh-hant") || first.hasPrefix("zh-tw") || first.hasPrefix("zh-hk") || first.hasPrefix("zh-mo") {
            return "zh-TW"
        }
        if first.hasPrefix("zh") { return "zh-CN" }
        if first.hasPrefix("pt") { return "pt-BR" }
        if first.hasPrefix("es") { return "es" }
        if first.hasPrefix("fr") { return "fr" }
        if first.hasPrefix("id") || first.hasPrefix("in") { return "id" }
        return "en"
    }

    /// Maps UI language tags to Dramaverse-supported content languages.
    /// Unsupported UI languages (e.g. French) fall back to English so the feed is never empty.
    public static func dramaverseContentLanguages(for uiTag: String) -> [String] {
        switch uiTag.trimmingCharacters(in: .whitespacesAndNewlines) {
        case "pt-BR", "pt":
            return ["pt"]
        case "es":
            return ["es"]
        case "id", "in":
            return ["in"]
        case "zh-TW", "zh-Hant":
            return ["zh_hant"]
        case "zh-CN", "zh-Hans", "zh":
            return ["zh_hans"]
        case "vi", "th", "ja", "ko", "ar", "en":
            return [uiTag.trimmingCharacters(in: .whitespacesAndNewlines)]
        default:
            return ["en"]
        }
    }

    public static func label(for tag: String) -> String {
        options.first(where: { $0.tag == tag })?.label ?? "English"
    }

    public static func text(_ key: String, tag: String, _ args: CVarArg...) -> String {
        let template = dictionary[key]?[tag] ?? dictionary[key]?["en"] ?? key
        guard !args.isEmpty else { return template }
        return String(format: template, locale: Locale(identifier: tag), arguments: args)
    }

    private static func all(
        _ en: String,
        _ pt: String,
        _ es: String,
        _ fr: String,
        _ id: String,
        _ zhCn: String,
        _ zhTw: String
    ) -> [String: String] {
        [
            "en": en,
            "pt-BR": pt,
            "es": es,
            "fr": fr,
            "id": id,
            "zh-CN": zhCn,
            "zh-TW": zhTw
        ]
    }

    private static let dictionary: [String: [String: String]] = [
        "brand_name": all("NovelDrama", "NovelDrama", "NovelDrama", "NovelDrama", "NovelDrama", "NovelDrama", "NovelDrama"),
        "discover": all("Home", "Início", "Inicio", "Accueil", "Beranda", "首页", "首頁"),
        "home": all("Theater", "Teatro", "Teatro", "Théâtre", "Teater", "剧场", "劇場"),
        "rewards": all("Rewards", "Recompensas", "Recompensas", "Récompenses", "Hadiah", "奖励", "獎勵"),
        "profile": all("Me", "Perfil", "Perfil", "Moi", "Profil", "我的", "我的"),
        "for_you": all("For you", "Para você", "Para ti", "Pour vous", "Untukmu", "为你推荐", "為你推薦"),
        "recommended": all("Featured Dramas", "Dramas em destaque", "Dramas destacados", "Séries en vedette", "Drama pilihan", "精选短剧", "精選短劇"),
        "all_dramas": all("All dramas", "Todos os dramas", "Todos los dramas", "Tous les dramas", "Semua drama", "全部短剧", "全部短劇"),
        "discover_subtitle": all("Browse by mood and find your next episode.", "Navegue por estilos e encontre seu próximo episódio.", "Explora por estilo y encuentra tu próximo episodio.", "Parcourez par humeur et trouvez votre prochain épisode.", "Jelajahi sesuai suasana dan temukan episode berikutnya.", "分类浏览，快速找到想看的剧情。", "分類瀏覽，快速找到想看的劇情。"),
        "continue_watching": all("Continue watching", "Continue assistindo", "Seguir viendo", "Poursuivre le visionnage", "Lanjutkan menonton", "继续观看", "繼續觀看"),
        "home_subtitle": all("Pick up where you left off, or find a new favorite.", "Continue de onde parou ou encontre um novo favorito.", "Retoma donde lo dejaste o descubre un favorito.", "Reprenez où vous en étiez, ou trouvez un nouveau favori.", "Lanjutkan tontonan atau temukan favorit baru.", "继续上次的剧情，或发现新的心动。", "繼續上次的劇情，或發現新的心動。"),
        "watch_history_empty": all("Your watch history will appear here.", "Seu histórico aparecerá aqui.", "Tu historial aparecerá aquí.", "Votre historique apparaîtra ici.", "Riwayat tontonanmu akan muncul di sini.", "观看记录将显示在这里。", "觀看記錄將顯示在這裡。"),
        "all_history": all("All history", "Todo o histórico", "Todo el historial", "Tout l’historique", "Semua riwayat", "全部历史", "全部歷史"),
        "all_favorites": all("All favorites", "Todos os favoritos", "Todos los favoritos", "Tous les favoris", "Semua favorit", "全部收藏", "全部收藏"),
        "my_favorites": all("My favorites", "Meus favoritos", "Mis favoritos", "Mes favoris", "Favorit saya", "我的收藏", "我的收藏"),
        "favorites_subtitle": all("Saved dramas", "Dramas salvos", "Dramas guardados", "Dramas enregistrés", "Drama tersimpan", "追剧清单", "追劇清單"),
        "favorites_empty": all("Tap the heart while watching to save a drama here.", "Toque no coração enquanto assiste para salvar um drama aqui.", "Toca el corazón mientras ves para guardar un drama aquí.", "Touchez le cœur pendant la lecture pour enregistrer un drama ici.", "Ketuk hati saat menonton untuk menyimpan drama di sini.", "看剧时点击心形按钮，即可加入追剧清单。", "看劇時點擊愛心按鈕，即可加入追劇清單。"),
        "profile_subtitle": all("Your watch history and favorites", "Seu histórico e favoritos", "Tu historial y favoritos", "Votre historique et favoris", "Riwayat tontonan dan favorit", "追剧历史与我的收藏", "追劇歷史與我的收藏"),
        "other_settings": all("Other settings", "Outras configurações", "Otros ajustes", "Autres réglages", "Pengaturan lainnya", "其他设置", "其他設定"),
        "settings": all("Settings", "Configurações", "Ajustes", "Réglages", "Pengaturan", "设置", "設定"),
        "language": all("Language", "Idioma", "Idioma", "Langue", "Bahasa", "语言", "語言"),
        "privacy_terms": all("Privacy Policy", "Política de Privacidade", "Política de privacidad", "Politique de confidentialité", "Kebijakan Privasi", "隐私条款", "隱私條款"),
        "terms_of_use": all("Terms of Use", "Termos de Uso", "Términos de uso", "Conditions d'utilisation", "Ketentuan Penggunaan", "使用条款", "使用條款"),
        "open_in_browser": all("Open in browser", "Abrir no navegador", "Abrir en el navegador", "Ouvrir dans le navigateur", "Buka di browser", "在浏览器中打开", "在瀏覽器中開啟"),
        "app_version": all("Version", "Versão", "Versión", "Version", "Versi", "当前版本", "目前版本"),
        "user_uid": all("UID", "UID", "UID", "UID", "UID", "UID", "UID"),
        "watch_now": all("Watch now", "Assistir agora", "Ver ahora", "Regarder maintenant", "Tonton sekarang", "立即观看", "立即觀看"),
        "episodes": all("Episodes", "Episódios", "Episodios", "Épisodes", "Episode", "选集", "選集"),
        "episodes_count": all("%d episodes", "%d episódios", "%d episodios", "%d épisodes", "%d episode", "%d 集", "%d 集"),
        "episode_label": all("Episode %d", "Episódio %d", "Episodio %d", "Épisode %d", "Episode %d", "第 %d 集", "第 %d 集"),
        "episode_progress": all("Ep. %d / %d", "Ep. %d / %d", "Ep. %d / %d", "Ép. %d / %d", "Ep. %d / %d", "第 %d / %d 集", "第 %d / %d 集"),
        "discover_all_episodes": all("All %d Ep. · Watch now", "Todos os %d ep. · Assistir", "Los %d ep. · Ver ahora", "Les %d ép. · Regarder", "Semua %d Ep. · Tonton", "全部 %d 集 · 立即观看", "全部 %d 集 · 立即觀看"),
        "speed": all("Speed", "Velocidade", "Velocidad", "Vitesse", "Kecepatan", "倍速", "倍速"),
        "quality": all("Quality", "Qualidade", "Calidad", "Qualité", "Kualitas", "画质", "畫質"),
        "quality_hd": all("High definition", "Alta definição", "Alta definición", "Haute définition", "Definisi tinggi", "高清", "高清"),
        "quality_data_saver": all("Data saver", "Economia de dados", "Ahorro de datos", "Économie de données", "Hemat data", "省流", "省流"),
        "description": all("About", "Sobre", "Info", "À propos", "Info", "简介", "簡介"),
        "no_description": all("No description available.", "Sem descrição disponível.", "No hay descripción disponible.", "Aucune description disponible.", "Deskripsi belum tersedia.", "暂无剧集简介。", "暫無劇集簡介。"),
        "favorite": all("Favorite", "Favorito", "Favorito", "Favori", "Favorit", "收藏", "收藏"),
        "favorite_added": all("Added to favorites", "Adicionado aos favoritos", "Añadido a favoritos", "Ajouté aux favoris", "Ditambahkan ke favorit", "已加入收藏", "已加入收藏"),
        "favorite_removed": all("Removed from favorites", "Removido dos favoritos", "Eliminado de favoritos", "Retiré des favoris", "Dihapus dari favorit", "已取消收藏", "已取消收藏"),
        "add_to_favorites": all("Add to Favorites", "Adicionar aos favoritos", "Añadir a favoritos", "Ajouter aux favoris", "Tambahkan ke favorit", "加入收藏", "加入收藏"),
        "saved_in_favorites": all("Saved in Favorites", "Salvo nos favoritos", "Guardado en favoritos", "Enregistré dans les favoris", "Tersimpan di favorit", "已加入收藏", "已加入收藏"),
        "search": all("Search", "Buscar", "Buscar", "Rechercher", "Cari", "搜索", "搜尋"),
        "search_hint": all("Search dramas, genres or keywords", "Buscar dramas ou gêneros", "Busca dramas, géneros o palabras", "Recherchez des dramas, genres ou mots-clés", "Cari drama atau genre", "搜索剧名、题材或关键词", "搜尋劇名、題材或關鍵詞"),
        "search_empty": all("No dramas found. Try another title, genre or keyword.", "Nenhum drama encontrado. Tente outro termo.", "No se encontraron dramas. Prueba otro término.", "Aucun drama trouvé. Essayez un autre titre, genre ou mot-clé.", "Drama tidak ditemukan. Coba kata lain.", "没有找到相关短剧，试试其他剧名、题材或关键词。", "沒有找到相關短劇，試試其他劇名、題材或關鍵詞。"),
        "rewards_coming_soon_badge": all("COMING SOON", "EM BREVE", "PRÓXIMAMENTE", "BIENTÔT", "SEGERA HADIR", "即将上线", "即將上線"),
        "rewards_coming_soon_title": all("Rewards Center Coming Soon", "Central de Recompensas em Breve", "Centro de Recompensas Próximamente", "Centre de récompenses bientôt disponible", "Pusat Hadiah Segera Hadir", "奖励中心即将上线", "獎勵中心即將上線"),
        "rewards_coming_soon_desc": all("Viewer perks and seasonal events are on the way. Enjoy all short dramas right now!", "Novos benefícios e eventos especiais estão chegando. Aproveite todas as séries agora mesmo!", "Nuevos beneficios y eventos especiales están en camino. ¡Disfruta todas las series ahora!", "De nouveaux avantages et événements arrivent bientôt. Profitez déjà de toutes nos séries !", "Keuntungan penonton dan acara spesial segera hadir. Nikmati semua drama pendek sekarang!", "全新会员福利与精彩活动正在筹备中，敬请期待。现在即可畅享全部短剧！", "全新會員福利與精彩活動正在籌備中，敬請期待。現在即可暢享全部短劇！"),
        "rewards_coming_soon_cta": all("Explore Dramas", "Explorar Séries", "Explorar Series", "Explorer les séries", "Jelajahi Drama", "去剧场看剧", "去劇場看劇"),
        "catalog_loading": all("Loading stories", "Carregando histórias", "Cargando historias", "Chargement des histoires", "Memuat cerita", "正在加载短剧", "正在載入短劇"),
        "catalog_loading_hint": all("Preparing featured short dramas for you…", "Preparando os dramas curtos em destaque para você…", "Preparando los dramas cortos destacados para ti…", "Préparation de nos séries courtes à la une…", "Menyiapkan drama pendek pilihan untuk Anda…", "正在为您准备精选短剧，请稍候…", "正在為您準備精選短劇，請稍候…"),
        "service_unavailable_title": all("Service unavailable", "Serviço indisponível", "Servicio no disponible", "Service indisponible", "Layanan tidak tersedia", "内容暂不可用", "內容暫不可用"),
        "service_unavailable_message": all("Unable to connect to the streaming service right now. Please check your internet connection and try again.", "Não foi possível conectar ao serviço de streaming agora. Verifique sua conexão com a internet e tente novamente.", "No se puede conectar al servicio de streaming en este momento. Revisa tu conexión a internet e inténtalo otra vez.", "Impossible de se connecter au service de streaming pour le moment. Vérifiez votre connexion Internet et réessayez.", "Tidak dapat terhubung ke layanan streaming saat ini. Periksa koneksi internet Anda dan coba lagi.", "暂时无法连接视频播放服务，请检查网络连接后重试。", "暫時無法連線影片播放服務，請檢查網路連線後重試。"),
        "region_banner_title": all("Streaming is currently unavailable in your region due to licensing restrictions.", "O streaming não está disponível na sua região por restrições de licenciamento.", "La reproducción no está disponible en tu región por restricciones de licencia.", "La lecture vidéo n’est pas disponible dans votre région en raison des licences de contenu.", "Streaming tidak tersedia di wilayah Anda karena batasan lisensi konten.", "因内容版权许可限制，当前所在地区暂未开放视频播放。", "因內容版權授權限制，目前所在地區暫未開放影片播放。"),
        "region_banner_action": all("View supported regions ›", "Ver regiões suportadas ›", "Ver regiones compatibles ›", "Voir les régions prises en charge ›", "Lihat wilayah yang didukung ›", "查看支持地区 ›", "查看支援地區 ›"),
        "region_dialog_title": all("Not available in your region", "Indisponível na sua região", "No disponible en tu región", "Indisponible dans votre région", "Tidak tersedia di wilayah Anda", "当前地区暂未开放播放", "目前地區暫未開放播放"),
        "region_dialog_message": all("Due to regional content licensing agreements, video playback is only available in authorized markets across Asia-Pacific, Latin America, the Middle East, and Africa. You can still browse drama details and save favorites.", "Devido a acordos regionais de licenciamento, a reprodução de vídeo está disponível apenas em mercados autorizados na Ásia-Pacífico, América Latina, Oriente Médio e África. Você ainda pode explorar os títulos e salvar favoritos.", "Debido a acuerdos regionales de licencia, la reproducción de video solo está disponible en mercados autorizados de Asia-Pacífico, América Latina, Medio Oriente y África. Aún puedes explorar las series y guardar favoritos.", "En raison d’accords régionaux de licence, la lecture vidéo est uniquement disponible dans les marchés autorisés en Asie-Pacifique, Amérique latine, Moyen-Orient et Afrique. Vous pouvez toujours parcourir le catalogue et enregistrer vos favoris.", "Karena perjanjian lisensi konten regional, pemutaran video hanya tersedia di pasar resmi di Asia-Pasifik, Amerika Latin, Timur Tengah, dan Afrika. Anda tetap dapat menelusuri detail drama dan menyimpan favorit.", "受短剧内容版权与地域许可协议限制，视频播放仅在亚太、拉美、中东及非洲等已授权国家或地区开放。您仍可浏览剧集介绍并收藏喜欢的短剧。", "受短劇內容版權與地域授權協議限制，影片播放僅於亞太、拉美、中東及非洲等已授權國家或地區開放。您仍可瀏覽劇集介紹並收藏喜歡的短劇。"),
        "region_preview_badge": all("Catalog preview · Streaming unavailable in your region", "Prévia do catálogo · Streaming indisponível na sua região", "Vista previa · Streaming no disponible en tu región", "Aperçu du catalogue · Lecture indisponible dans votre région", "Pratinjau katalog · Streaming tidak tersedia di wilayah Anda", "剧集简介预览 · 当前地区暂未开放播放", "劇集簡介預覽 · 目前地區暫未開放播放"),
        "view_supported_regions": all("Supported regions", "Regiões suportadas", "Regiones compatibles", "Régions prises en charge", "Wilayah yang didukung", "支持的地区", "支援的地區"),
        "supported_regions_title": all("Supported regions (41)", "Regiões suportadas (41)", "Regiones compatibles (41)", "Régions prises en charge (41)", "Wilayah yang didukung (41)", "支持播放的地区（41 个）", "支援播放的地區（41 個）"),
        "supported_regions_intro": all("Video streaming is currently licensed for playback in the following countries and regions:", "O streaming de vídeo está licenciado atualmente nos seguintes países e regiões:", "La reproducción de video está autorizada actualmente en los siguientes países y regiones:", "La lecture vidéo est actuellement autorisée dans les pays et régions suivants :", "Pemutaran video saat ini berlisensi resmi di negara dan wilayah berikut:", "当前已获得短剧内容播放授权的国家与地区如下：", "目前已獲得短劇內容播放授權的國家與地區如下："),
        "supported_regions_list": all(
            "Asia-Pacific (12):\nTaiwan, Thailand, Vietnam, Malaysia, Indonesia, Philippines, Singapore, Cambodia, Japan, South Korea, Australia, New Zealand\n\nLatin America (8):\nBrazil, Argentina, Chile, Colombia, Ecuador, Peru, Uruguay, Mexico\n\nMiddle East & South/Central Asia (13):\nSaudi Arabia, United Arab Emirates, Turkey, Kazakhstan, Pakistan, Kuwait, Iraq, Qatar, Jordan, Oman, Bahrain, Lebanon, Sri Lanka\n\nEastern Europe (3):\nAzerbaijan, Belarus, Ukraine\n\nAfrica (5):\nEgypt, South Africa, Morocco, Kenya, Algeria",
            "Ásia-Pacífico (12):\nTaiwan, Tailândia, Vietnã, Malásia, Indonésia, Filipinas, Singapura, Camboja, Japão, Coreia do Sul, Austrália, Nova Zelândia\n\nAmérica Latina (8):\nBrasil, Argentina, Chile, Colômbia, Equador, Peru, Uruguai, México\n\nOriente Médio e Ásia Central/Sul (13):\nArábia Saudita, Emirados Árabes Unidos, Turquia, Cazaquistão, Paquistão, Kuwait, Iraque, Catar, Jordânia, Omã, Bahrein, Líbano, Sri Lanka\n\nEuropa Oriental (3):\nAzerbaijão, Bielorrússia, Ucrânia\n\nÁfrica (5):\nEgito, África do Sul, Marrocos, Quênia, Argélia",
            "Asia-Pacífico (12):\nTaiwán, Tailandia, Vietnam, Malasia, Indonesia, Filipinas, Singapur, Camboya, Japón, Corea del Sur, Australia, Nueva Zelanda\n\nAmérica Latina (8):\nBrasil, Argentina, Chile, Colombia, Ecuador, Perú, Uruguay, México\n\nMedio Oriente y Asia Central/Sur (13):\nArabia Saudita, Emiratos Árabes Unidos, Turquía, Kazajistán, Pakistán, Kuwait, Irak, Catar, Jordania, Omán, Baréin, Líbano, Sri Lanka\n\nEuropa del Este (3):\nAzerbaiyán, Bielorrusia, Ucrania\n\nÁfrica (5):\nEgipto, Sudáfrica, Marruecos, Kenia, Argelia",
            "Asie-Pacifique (12) :\nTaïwan, Thaïlande, Vietnam, Malaisie, Indonésie, Philippines, Singapour, Cambodge, Japon, Corée du Sud, Australie, Nouvelle-Zélande\n\nAmérique latine (8) :\nBrésil, Argentine, Chili, Colombie, Équateur, Pérou, Uruguay, Mexique\n\nMoyen-Orient et Asie centrale/du Sud (13) :\nArabie saoudite, Émirats arabes unis, Turquie, Kazakhstan, Pakistan, Koweït, Irak, Qatar, Jordanie, Oman, Bahreïn, Liban, Sri Lanka\n\nEurope de l’Est (3) :\nAzerbaïdjan, Biélorussie, Ukraine\n\nAfrique (5) :\nÉgypte, Afrique du Sud, Maroc, Kenya, Algérie",
            "Asia-Pasifik (12):\nTaiwan, Thailand, Vietnam, Malaysia, Indonesia, Filipina, Singapura, Kamboja, Jepang, Korea Selatan, Australia, Selandia Baru\n\nAmerika Latin (8):\nBrasil, Argentina, Chili, Kolombia, Ekuador, Peru, Uruguay, Meksiko\n\nTimur Tengah & Asia Tengah/Selatan (13):\nArab Saudi, Uni Emirat Arab, Turki, Kazakhstan, Pakistan, Kuwait, Irak, Qatar, Yordania, Oman, Bahrain, Lebanon, Sri Lanka\n\nEropa Timur (3):\nAzerbaijan, Belarus, Ukraina\n\nAfrika (5):\nMesir, Afrika Selatan, Maroko, Kenya, Aljazair",
            "亚太地区（12）：\n中国台湾、泰国、越南、马来西亚、印度尼西亚、菲律宾、新加坡、柬埔寨、日本、韩国、澳大利亚、新西兰\n\n拉丁美洲（8）：\n巴西、阿根廷、智利、哥伦比亚、厄瓜多尔、秘鲁、乌拉圭、墨西哥\n\n中东与中南亚（13）：\n沙特阿拉伯、阿联酋、土耳其、哈萨克斯坦、巴基斯坦、科威特、伊拉克、卡塔尔、约旦、阿曼、巴林、黎巴嫩、斯里兰卡\n\n东欧与高加索（3）：\n阿塞拜疆、白俄罗斯、乌克兰\n\n非洲（5）：\n埃及、南非、摩洛哥、肯尼亚、阿尔及利亚",
            "亞太地區（12）：\n中國台灣、泰國、越南、馬來西亞、印度尼西亞、菲律賓、新加坡、柬埔寨、日本、韓國、澳洲、紐西蘭\n\n拉丁美洲（8）：\n巴西、阿根廷、智利、哥倫比亞、厄瓜多爾、秘魯、烏拉圭、墨西哥\n\n中東與中南亞（13）：\n沙烏地阿拉伯、阿聯酋、土耳其、哈薩克、巴基斯坦、科威特、伊拉克、卡達、約旦、阿曼、巴林、黎巴嫩、斯里蘭卡\n\n東歐與高加索（3）：\n亞塞拜然、白俄羅斯、烏克蘭\n\n非洲（5）：\n埃及、南非、摩洛哥、肯亞、阿爾及利亞"
        ),
        "got_it": all("Got it", "Entendi", "Entendido", "Compris", "Mengerti", "知道了", "知道了"),
        "retry": all("Retry", "Tentar novamente", "Reintentar", "Réessayer", "Coba lagi", "重试", "重試"),
        "close": all("Close", "Fechar", "Cerrar", "Fermer", "Tutup", "关闭", "關閉"),
        "back": all("Back", "Voltar", "Volver", "Retour", "Kembali", "返回", "返回"),
        "copied_uid": all("UID copied", "UID copiado", "UID copiado", "UID copié", "UID disalin", "UID 已复制", "UID 已複製"),
        "preview_mode_banner": all("Built-in Preview Mode", "Modo de Prévia", "Modo de vista previa", "Mode aperçu intégré", "Mode Pratinjau", "内置预览模式", "內建預覽模式"),
        "qa_simulate_region": all("Simulate Restricted Region (QA)", "Simular região restrita", "Simular región restringida", "Simuler région restreinte", "Simulasi wilayah terbatas", "模拟地区受限提示（调试）", "模擬地區受限提示（偵錯）")
    ]
}
