package com.aura.agent.ai

import com.aura.agent.model.AvatarEmotion

object EmotionDetector {

    fun detectFromText(text: String, fallback: AvatarEmotion = AvatarEmotion.NEUTRAL): AvatarEmotion {
        val lower = text.lowercase()
        return when {
            listOf("haha", "lol", "😂", "😄", "🤣", "joke", "funny", "சிரிப்பு", "நகைச்சுவை", "தமாஷ்", "அட்டகாசம்").any { lower.contains(it) } ->
                AvatarEmotion.LAUGHING

            listOf("wow", "amazing", "omg", "surpris", "😮", "😲", "ஆச்சரியம்", "வாவ்", "அற்புதம்", "நம்பமுடியாது").any { lower.contains(it) } ->
                AvatarEmotion.SURPRISED

            listOf("பாதுகாப்பு", "அனுமதி", "எச்சரிக்கை", "warning", "security", "careful", "sorry", "மன்னிக்கவும்", "முடியாது", "தவறு", "error", "bank", "otp", "வங்கி").any { lower.contains(it) } ->
                AvatarEmotion.SERIOUS

            listOf("சிந்திக்க", "யோசி", "காரணம்", "ஏன்", "எப்படி", "think", "analyze", "why ", "how ", "🤔", "?", "தெரியவில்லை").any { lower.contains(it) } ->
                AvatarEmotion.THINKING

            listOf("வணக்கம்", "மகிழ்ச்சி", "நல்லது", "நன்றி", "சூப்பர்", "great", "happy", "awesome", "welcome", "thanks", "good", "😊", "👍", "வாழ்த்து").any { lower.contains(it) } ->
                AvatarEmotion.HAPPY

            else -> fallback
        }
    }
}
