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

enum class DeliveryStyle(
    val id: String,
    val label: String,
    val promptDirective: String
) {
    NATURAL(
        id = "natural",
        label = "Natural",
        promptDirective = "Speak naturally with balanced pacing and clear articulation."
    ),
    STORYTELLER(
        id = "storyteller",
        label = "Storyteller",
        promptDirective = "Speak like an engaging audiobook narrator with warm, expressive cadence and thoughtful pauses."
    ),
    ENERGETIC(
        id = "energetic",
        label = "Energetic",
        promptDirective = "Speak with upbeat, high-energy enthusiasm suitable for YouTube Shorts and Reels."
    ),
    NEWS_ANCHOR(
        id = "news",
        label = "Broadcast",
        promptDirective = "Speak with crisp, authoritative broadcast news clarity and steady rhythm."
    ),
    CALM_WHISPER(
        id = "calm",
        label = "Soft & Calm",
        promptDirective = "Speak softly, gently, and soothingly in a relaxed, intimate tone."
    ),
    DRAMATIC(
        id = "dramatic",
        label = "Dramatic",
        promptDirective = "Speak with cinematic intensity, emotional contrast, and dramatic pauses."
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
        sampleText = "স্বাগতম ভয়েসক্রাফট স্টুডিওতে! এখন একদম বিনামূল্যে আপনার গল্প, রিলস আর পডকাস্টের জন্য জীবন্ত ভয়েসওভার তৈরি করুন।"
    ),
    ENGLISH_US(
        code = "en-US",
        label = "English (US)",
        sampleText = "Welcome to VoiceCraft Studio. Craft expressive, lifelike voiceovers for your stories, reels, and podcasts in seconds."
    ),
    ENGLISH_UK(
        code = "en-GB",
        label = "English (UK)",
        sampleText = "Good evening. Step into a world of crisp narration and studio-grade AI voice synthesis, completely free."
    ),
    HINDI(
        code = "hi-IN",
        label = "हिन्दी (Hindi)",
        sampleText = "वॉइसक्राफ्ट स्टूडियो में आपका स्वागत है। अपनी कहानियों और वीडियो के लिए शानदार आवाज़ तुरंत तैयार करें।"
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
    WRITE_NEW("Write Script", "Generate a fresh voiceover script from your idea"),
    POLISH_EXPRESSIVE("Add Expression", "Enhance pacing and emotion cues for natural delivery"),
    TRANSLATE_BENGALI("To Bengali", "Translate and adapt script into natural Bengali"),
    PODCAST_DIALOGUE("2-Speaker Dialogue", "Turn topic into a Speaker 1 & Speaker 2 conversation")
}
