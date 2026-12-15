package com.example.model

enum class VoiceEngine(val label: String, val badge: String) {
    AI_NEURAL("AI Neural Voice", "FREE AI"),
    OFFLINE_DEVICE("Device Offline", "OFFLINE")
}

enum class VoiceCategory(val label: String) {
    ALL("All"),
    NARRATION("Narration"),
    PODCAST("Podcast"),
    ENERGETIC("Shorts & Reels"),
    CALM("Calm & ASMR")
}

enum class EmotionMood(
    val id: String,
    val label: String,
    val shortLabel: String,
    val prosodyDirective: String,
    val offlinePitchOffset: Float,
    val offlineSpeedMultiplier: Float,
    val accentHex: Long
) {
    AUTO(
        id = "auto",
        label = "✨ অটো ইমোশন • Auto",
        shortLabel = "Auto",
        prosodyDirective = "Automatically understand the exact emotion, feelings, and state of mind from the script or prompt and perform it like a real human.",
        offlinePitchOffset = 0.0f,
        offlineSpeedMultiplier = 1.0f,
        accentHex = 0xFF00E5FF
    ),
    NATURAL(
        id = "natural",
        label = "স্বাভাবিক • Natural",
        shortLabel = "Natural",
        prosodyDirective = "Speak like a real person in genuine conversation—relaxed breathing, natural warmth, subtle pitch rise and fall, never robotic or flat.",
        offlinePitchOffset = 0.0f,
        offlineSpeedMultiplier = 1.0f,
        accentHex = 0xFF00E5FF
    ),
    JOYFUL(
        id = "joyful",
        label = "আনন্দিত • Joyful",
        shortLabel = "Joyful",
        prosodyDirective = "Speak with genuine happiness and a bright smile in your voice—lively melody, warm lightheartedness, gentle joyful energy.",
        offlinePitchOffset = 0.12f,
        offlineSpeedMultiplier = 1.08f,
        accentHex = 0xFF34D399
    ),
    SAD_HEARTFELT(
        id = "sad",
        label = "দুঃখিত / আবেগী • Sad",
        shortLabel = "Sad",
        prosodyDirective = "Speak with deep heartfelt sorrow and emotional vulnerability—soft breathy tone, unhurried emotional pacing, heavy poignant pauses, subtle tremor of feeling.",
        offlinePitchOffset = -0.14f,
        offlineSpeedMultiplier = 0.84f,
        accentHex = 0xFF60A5FA
    ),
    ROMANTIC_TENDER(
        id = "romantic",
        label = "কোমল / রোমান্টিক • Tender",
        shortLabel = "Tender",
        prosodyDirective = "Speak with intimate tenderness, affection, and gentle warmth—soft closeness, lingering pauses, loving sincerity in every word.",
        offlinePitchOffset = -0.04f,
        offlineSpeedMultiplier = 0.88f,
        accentHex = 0xFFF472B6
    ),
    EXCITED_AMAZED(
        id = "excited",
        label = "উত্তেজিত • Excited",
        shortLabel = "Excited",
        prosodyDirective = "Speak with sparkling excitement, wonder, and authentic human enthusiasm—dynamic pitch swings, crisp energy, eager breath.",
        offlinePitchOffset = 0.18f,
        offlineSpeedMultiplier = 1.16f,
        accentHex = 0xFFF59E0B
    ),
    ANGRY_INTENSE(
        id = "angry",
        label = "রাগান্বিত / তীব্র • Intense",
        shortLabel = "Intense",
        prosodyDirective = "Speak with raw human frustration, firmness, and sharp emotional intensity—strong stressed consonants, urgent assertive cadence.",
        offlinePitchOffset = -0.08f,
        offlineSpeedMultiplier = 1.12f,
        accentHex = 0xFFFF6B7A
    ),
    FEARFUL_SUSPENSE(
        id = "fearful",
        label = "ভীত / সাসপেন্স • Suspense",
        shortLabel = "Suspense",
        prosodyDirective = "Speak with hushed nervous tension and suspense—tightened breath, cautious whispers, sudden suspenseful pauses as if sensing danger.",
        offlinePitchOffset = 0.06f,
        offlineSpeedMultiplier = 0.90f,
        accentHex = 0xFFA78BFA
    ),
    PEACEFUL_CALM(
        id = "calm",
        label = "শান্ত / প্রশান্ত • Peaceful",
        shortLabel = "Peaceful",
        prosodyDirective = "Speak with serene peace and mindful tranquility—slow soothing breath, silky soft tone, comforting calm presence.",
        offlinePitchOffset = -0.07f,
        offlineSpeedMultiplier = 0.86f,
        accentHex = 0xFF22D3EE
    ),
    MOTIVATED_BOLD(
        id = "motivated",
        label = "আত্মবিশ্বাসী • Inspiring",
        shortLabel = "Inspiring",
        prosodyDirective = "Speak with heartfelt conviction, confidence, and inspiring passion—deep resonant chest tone, purposeful pauses that move the listener.",
        offlinePitchOffset = -0.03f,
        offlineSpeedMultiplier = 1.02f,
        accentHex = 0xFF818CF8
    )
}

enum class EmotionIntensity(
    val id: String,
    val label: String,
    val directive: String,
    val offlineScale: Float
) {
    SUBTLE(
        id = "subtle",
        label = "Subtle",
        directive = "Keep the emotion natural, understated, and grounded.",
        offlineScale = 0.5f
    ),
    EXPRESSIVE(
        id = "expressive",
        label = "Expressive",
        directive = "Express the emotion clearly with natural human breathing, organic inflection, and realistic pauses.",
        offlineScale = 1.0f
    ),
    DEEP(
        id = "deep",
        label = "Deep Human",
        directive = "Deliver a deeply immersive, cinematic human performance—let the emotion shape every breath, pause, sigh, and pitch shift vividly.",
        offlineScale = 1.35f
    )
}

enum class DeliveryStyle(
    val id: String,
    val label: String,
    val promptDirective: String
) {
    NATURAL(
        id = "natural",
        label = "Conversational",
        promptDirective = "Deliver like a real person talking naturally face-to-face."
    ),
    STORYTELLER(
        id = "storyteller",
        label = "Storyteller",
        promptDirective = "Deliver like a captivating human audiobook narrator with vivid rhythm."
    ),
    ENERGETIC(
        id = "energetic",
        label = "Creator Reels",
        promptDirective = "Deliver with crisp modern creator pacing for Reels and Shorts."
    ),
    NEWS_ANCHOR(
        id = "news",
        label = "Broadcast",
        promptDirective = "Deliver with clear, poised broadcast journalism articulation."
    ),
    CALM_WHISPER(
        id = "calm",
        label = "Intimate Close",
        promptDirective = "Deliver close to the microphone in a soft, intimate, gentle voice."
    ),
    DRAMATIC(
        id = "dramatic",
        label = "Cinematic",
        promptDirective = "Deliver like a seasoned film actor performing a powerful scene."
    )
}

enum class VoiceLanguage(
    val code: String,
    val label: String,
    val sampleText: String
) {
    BENGALI(
        code = "bn-BD",
        label = "বাংলা (Bengali)",
        sampleText = "জানো তো… [sighs softly] কিছু স্মৃতি কখনোই পুরোনো হয় না। [pause] মনের গভীরে যেন আজও সেই একই সুর বেজে ওঠে।"
    ),
    ENGLISH_US(
        code = "en-US",
        label = "English (US)",
        sampleText = "You know… [sighs softly] some moments stay with us forever. [pause] Even in silence, you can still feel every heartbeat."
    ),
    ENGLISH_UK(
        code = "en-GB",
        label = "English (UK)",
        sampleText = "Listen closely… [pause] behind every quiet word lies a story waiting to be felt, not merely heard."
    ),
    HINDI(
        code = "hi-IN",
        label = "हिन्दी (Hindi)",
        sampleText = "सच कहूँ तो… [sighs softly] कुछ यादें वक़्त के साथ भी फीकी नहीं पड़तीं, बस दिल के और करीब आ जाती हैं।"
    )
}

data class VoicePersona(
    val id: String,
    val displayName: String,
    val geminiVoiceName: String,
    val roleTitle: String,
    val genderTag: String,
    val toneDescription: String,
    val category: VoiceCategory,
    val accentHex: Long,
    val sampleLine: String
)

object VoiceCatalog {
    val personas: List<VoicePersona> = listOf(
        VoicePersona(
            id = "kore",
            displayName = "Aria (Kore)",
            geminiVoiceName = "Kore",
            roleTitle = "Studio Narrator",
            genderTag = "Female",
            toneDescription = "Firm, balanced, crystal-clear clarity for explainers and stories.",
            category = VoiceCategory.NARRATION,
            accentHex = 0xFF00E5FF,
            sampleLine = "Every great story begins with a single captivating voice."
        ),
        VoicePersona(
            id = "charon",
            displayName = "Zayan (Charon)",
            geminiVoiceName = "Charon",
            roleTitle = "Documentary Deep",
            genderTag = "Male",
            toneDescription = "Grounded, informative, rich baritone ideal for documentaries.",
            category = VoiceCategory.NARRATION,
            accentHex = 0xFF38BDF8,
            sampleLine = "Beneath the quiet surface of history lies a forgotten chapter."
        ),
        VoicePersona(
            id = "aoede",
            displayName = "Nila (Aoede)",
            geminiVoiceName = "Aoede",
            roleTitle = "Breezy Podcast Host",
            genderTag = "Female",
            toneDescription = "Warm, conversational, natural rhythm for podcasts & chats.",
            category = VoiceCategory.PODCAST,
            accentHex = 0xFFA78BFA,
            sampleLine = "Hey everyone, welcome back to today's deep-dive episode!"
        ),
        VoicePersona(
            id = "puck",
            displayName = "Rafi (Puck)",
            geminiVoiceName = "Puck",
            roleTitle = "Creator Shorts",
            genderTag = "Male",
            toneDescription = "Upbeat, punchy, lively delivery built for Reels & Shorts.",
            category = VoiceCategory.ENERGETIC,
            accentHex = 0xFF34D399,
            sampleLine = "Stop scrolling! Here are three tricks you wish you knew earlier."
        ),
        VoicePersona(
            id = "fenrir",
            displayName = "Kabir (Fenrir)",
            geminiVoiceName = "Fenrir",
            roleTitle = "Trailer & Promo",
            genderTag = "Male",
            toneDescription = "Excitable, bold, high-impact cinematic voice for intros.",
            category = VoiceCategory.ENERGETIC,
            accentHex = 0xFFF59E0B,
            sampleLine = "Get ready for a journey that changes everything you thought you knew."
        ),
        VoicePersona(
            id = "leda",
            displayName = "Meera (Leda)",
            geminiVoiceName = "Leda",
            roleTitle = "Youthful Lifestyle",
            genderTag = "Female",
            toneDescription = "Bright, expressive, modern voice for vlogs and tutorials.",
            category = VoiceCategory.PODCAST,
            accentHex = 0xFFF472B6,
            sampleLine = "Let's walk through this step by step—it's easier than you think."
        ),
        VoicePersona(
            id = "zephyr",
            displayName = "Tania (Zephyr)",
            geminiVoiceName = "Zephyr",
            roleTitle = "Bright Assistant",
            genderTag = "Female",
            toneDescription = "Clear, welcoming, cheerful tone for apps and announcements.",
            category = VoiceCategory.NARRATION,
            accentHex = 0xFF22D3EE,
            sampleLine = "Your daily audio briefing is ready whenever you are."
        ),
        VoicePersona(
            id = "enceladus",
            displayName = "Sami (Enceladus)",
            geminiVoiceName = "Enceladus",
            roleTitle = "Late-Night Calm",
            genderTag = "Male",
            toneDescription = "Breathy, soft-spoken, soothing cadence for meditation and sleep.",
            category = VoiceCategory.CALM,
            accentHex = 0xFF818CF8,
            sampleLine = "Take a slow breath in, let the noise fade, and listen closely."
        ),
        VoicePersona(
            id = "sulafat",
            displayName = "Ruhi (Sulafat)",
            geminiVoiceName = "Sulafat",
            roleTitle = "Warm Storyteller",
            genderTag = "Female",
            toneDescription = "Gentle, heartfelt warmth for poetry, audiobooks, and bedtime tales.",
            category = VoiceCategory.CALM,
            accentHex = 0xFFFB7185,
            sampleLine = "Under the silver moonlight, the quiet river carried its secret song."
        ),
        VoicePersona(
            id = "orus",
            displayName = "Arjun (Orus)",
            geminiVoiceName = "Orus",
            roleTitle = "Executive Brief",
            genderTag = "Male",
            toneDescription = "Firm, confident, sharp studio tone for business and tech.",
            category = VoiceCategory.PODCAST,
            accentHex = 0xFF60A5FA,
            sampleLine = "Precision and clarity turn complex ideas into lasting impact."
        )
    )

    fun findById(id: String): VoicePersona =
        personas.firstOrNull { it.id == id } ?: personas.first()
}

data class DeviceVoiceOption(
    val name: String,
    val localeTag: String,
    val displayLabel: String
)

enum class ScriptAssistantMode(val title: String, val subtitle: String) {
    HUMANIZE_EMOTION("Humanize Emotion", "Auto-detect mood & add lifelike sighs, pauses, and warmth"),
    WRITE_NEW("Write Script", "Generate a fresh voiceover script from your idea"),
    POLISH_EXPRESSIVE("Add Expression", "Enhance pacing and emotion cues for natural delivery"),
    TRANSLATE_BENGALI("To Bengali", "Translate and adapt script into natural Bengali"),
    PODCAST_DIALOGUE("2-Speaker Dialogue", "Turn topic into a Speaker 1 & Speaker 2 conversation")
}

data class QuickPromptIdea(
    val chipLabel: String,
    val promptText: String,
    val isDialogue: Boolean = false
)

object QuickPromptCatalog {
    val ideas: List<QuickPromptIdea> = listOf(
        QuickPromptIdea(
            chipLabel = "💔 আবেগী",
            promptText = "বৃষ্টির রাতে প্রিয় মানুষের কথা মনে পড়ে যাওয়ার একটি আবেগী ও হৃদয়স্পর্শী বাংলা ভয়েস তৈরি করো"
        ),
        QuickPromptIdea(
            chipLabel = "❤️ রোমান্টিক",
            promptText = "প্রিয়জনকে বলা খুব কোমল ও ভালোবাসায় ভরা একটি ছোট্ট বাংলা মেসেজ তৈরি করো"
        ),
        QuickPromptIdea(
            chipLabel = "🔥 মোটিভেশনাল",
            promptText = "কখনো হার না মানা নিয়ে আত্মবিশ্বাসী ও অনুপ্রেরণাদায়ক একটি বাংলা ভয়েসওভার তৈরি করো"
        ),
        QuickPromptIdea(
            chipLabel = "👻 রহস্য",
            promptText = "মাঝরাতের নির্জন রাস্তার এক রহস্যময় ও গা ছমছমে ছোট গল্প ফিসফিসে ভয়েসে শোনাও"
        ),
        QuickPromptIdea(
            chipLabel = "🎙️ পডকাস্ট",
            promptText = "Speaker 1 আর Speaker 2 এর মধ্যে এআই প্রযুক্তি নিয়ে একটি প্রাণবন্ত ও মজার বাংলা পডকাস্ট আড্ডা তৈরি করো",
            isDialogue = true
        )
    )
}

fun detectEmotionLocally(text: String): EmotionMood {
    val lower = text.lowercase()
    val sadKeys = listOf("দুঃখ", "কষ্ট", "কান্না", "মন খারাপ", "বিরহ", "অশ্রু", "হারিয়ে", "একা", "মনে পড়ে", "বেদনা", "sad", "cry", "heartbreak", "lonely", "sorry", "miss you", "tears", "pain", "दर्द", "उदास", "रो")
    val romanticKeys = listOf("ভালোবাস", "প্রিয়", "হৃদয়", "তুমি আমার", "কোমল", "প্রেম", "মায়া", "love", "darling", "sweetheart", "romantic", "tender", "adore", "प्यार", "दिल")
    val suspenseKeys = listOf("ভয়", "রহস্য", "ভূতের", "অন্ধকার", "আতঙ্ক", "মাঝরাত", "চমকে", "রক্ত", "fear", "scary", "ghost", "dark", "horror", "suspense", "creepy", "whisper", "डर", "भूतिया")
    val angryKeys = listOf("রাগ", "বিরক্ত", "সহ্য", "ক্ষোভ", "মিথ্যা", "ধোঁকা", "angry", "furious", "hate", "rage", "enough", "stop it", "गुस्सा")
    val motivatedKeys = listOf("সফল", "স্বপ্ন", "হার মান", "এগিয়ে", "লড়াই", "শক্তি", "জয়", "পারবে", "motivat", "inspire", "dream", "success", "never give up", "strong", "winner", "जीत", "हौसला")
    val joyfulKeys = listOf("খুশি", "আনন্দ", "হাসি", "উৎসব", "অভিনন্দন", "মজা", "দারুণ", "শুভ জন্মদিন", "happy", "joy", "laugh", "congrat", "birthday", "smile", "celebrate", "खुशी", "बधाई")
    val excitedKeys = listOf("ওয়াও", "অবিশ্বাস্য", "চমক", "তাড়াতাড়ি", "ফাটাফাটি", "ব্রেকিং", "wow", "amazing", "incredible", "unbelievable", "excited", "awesome", "crazy", "!!")
    val calmKeys = listOf("শান্ত", "প্রশান্ত", "ঘুম", "নীরব", "ধ্যান", "স্বস্তি", "ধীরে", "peace", "calm", "sleep", "relax", "breathe", "meditat", "quiet", "gentle", "शांति")

    return when {
        suspenseKeys.any { it in lower } -> EmotionMood.FEARFUL_SUSPENSE
        sadKeys.any { it in lower } -> EmotionMood.SAD_HEARTFELT
        romanticKeys.any { it in lower } -> EmotionMood.ROMANTIC_TENDER
        angryKeys.any { it in lower } -> EmotionMood.ANGRY_INTENSE
        motivatedKeys.any { it in lower } -> EmotionMood.MOTIVATED_BOLD
        excitedKeys.any { it in lower } -> EmotionMood.EXCITED_AMAZED
        joyfulKeys.any { it in lower } -> EmotionMood.JOYFUL
        calmKeys.any { it in lower } -> EmotionMood.PEACEFUL_CALM
        text.contains("…") || text.contains("...") -> EmotionMood.SAD_HEARTFELT
        text.count { it == '!' } >= 2 -> EmotionMood.EXCITED_AMAZED
        else -> EmotionMood.NATURAL
    }
}

