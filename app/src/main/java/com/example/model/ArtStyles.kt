package com.example.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R

data class ArtStyle(
    val id: String,
    val name: String,
    val era: String,
    val shortLabel: String,
    val description: String,
    val swatchColors: List<Color>,
    val promptDirective: String,
    @DrawableRes val previewRes: Int? = null
)

enum class StyleStrength(val label: String, val guidance: String) {
    SUBTLE(
        label = "Subtle",
        guidance = "Preserve the original subject's exact geometry, faces, and crisp details while gently infusing the painterly color harmony and subtle surface brushwork."
    ),
    BALANCED(
        label = "Balanced",
        guidance = "Maintain clear recognizability of the subject and composition while fully transforming textures, lighting, outlines, and color palette into the target artistic medium."
    ),
    BOLD(
        label = "Bold",
        guidance = "Commit dramatically to the classic masterwork style with expressive visible strokes, stylized form interpretation, rich medium texture, and museum-grade painterly atmosphere."
    )
}

object ClassicArtStyles {
    val all: List<ArtStyle> = listOf(
        ArtStyle(
            id = "post_impressionism",
            name = "Post-Impressionism",
            era = "1880s–1900s",
            shortLabel = "Impasto",
            description = "Swirling thick impasto brushstrokes, vibrant cobalt blues, ochre golds, and emotional luminous rhythm.",
            swatchColors = listOf(Color(0xFF1E4C8A), Color(0xFFF2B63D), Color(0xFFE07A3F), Color(0xFFEFE4C8)),
            promptDirective = "Post-Impressionist oil painting in the spirit of swirling thick impasto brushwork, bold directional strokes, vivid cobalt blue, luminous ochre gold, rich ultramarine shadows, and tactile canvas grain.",
            previewRes = R.drawable.img_style_impasto
        ),
        ArtStyle(
            id = "watercolor_wash",
            name = "Watercolor Wash",
            era = "19th c. Atelier",
            shortLabel = "Watercolor",
            description = "Luminous translucent pigment bleeds, soft wet-on-wet gradients, and delicate cold-press cotton paper.",
            swatchColors = listOf(Color(0xFF28536B), Color(0xFF5DA9A4), Color(0xFFF4B98C), Color(0xFFF3ECE1)),
            promptDirective = "Traditional fine-art watercolor painting on textured cold-press cotton paper with translucent layered washes, delicate wet-on-wet pigment blooms, gentle granulation, soft luminous highlights leaving bare paper, and refined ink-light edges.",
            previewRes = R.drawable.img_style_watercolor
        ),
        ArtStyle(
            id = "ukiyoe",
            name = "Ukiyo-e Woodblock",
            era = "Edo Period",
            shortLabel = "Woodblock",
            description = "Carved black ink outlines, flat mineral pigments, stylized clouds, and poised Japanese print harmony.",
            swatchColors = listOf(Color(0xFF1F3A52), Color(0xFFC94A38), Color(0xFFD8B979), Color(0xFFEDE2CC)),
            promptDirective = "Classic Edo-period Japanese ukiyo-e woodblock print on aged washi paper, crisp sumi-ink contour outlines, flat mineral color blocks of Prussian blue, vermilion, muted ochre, and ivory, subtle woodgrain texture, and stylized graphic waves or clouds."
        ),
        ArtStyle(
            id = "impressionism",
            name = "Impressionism",
            era = "1870s–1880s",
            shortLabel = "Monet Light",
            description = "Dappled plein-air sunlight, broken pastel color dabs, shimmering reflections, and poetic soft atmosphere.",
            swatchColors = listOf(Color(0xFF6B8EC4), Color(0xFF9AC5C2), Color(0xFFEFC6A2), Color(0xFFF6E8B1)),
            promptDirective = "Classic French Impressionist plein-air oil painting capturing fleeting natural sunlight with delicate broken dabs of color, soft atmospheric haze, shimmering violet-blue shadows, warm sunlit highlights, and luminous optical blending."
        ),
        ArtStyle(
            id = "renaissance_oil",
            name = "Renaissance Oil",
            era = "15th–16th c.",
            shortLabel = "Old Master",
            description = "Dramatic chiaroscuro lighting, velvet dark shadows, warm golden glazes, and timeless museum depth.",
            swatchColors = listOf(Color(0xFF2B1E16), Color(0xFF7B4F2C), Color(0xFFC89B5B), Color(0xFFE5D2B5)),
            promptDirective = "Old Master Renaissance oil painting on primed wood panel with dramatic chiaroscuro lighting, deep warm umber shadows, luminous golden skin and surface glazes, subtle fine craquelure varnish texture, and noble classical composition."
        ),
        ArtStyle(
            id = "cubism",
            name = "Cubism",
            era = "1907–1920s",
            shortLabel = "Cubist",
            description = "Fragmented geometric planes, overlapping facets, muted terracotta and slate tones, bold modernist structure.",
            swatchColors = listOf(Color(0xFF45515C), Color(0xFF9D6B53), Color(0xFFC9A678), Color(0xFF262A30)),
            promptDirective = "Early 20th-century analytical and synthetic Cubist painting decomposing forms into interlocking angular geometric planes, shifted simultaneous perspectives, crisp charcoal edge shading, and a refined palette of ochre, slate blue, sienna, ivory, and charcoal."
        ),
        ArtStyle(
            id = "art_nouveau",
            name = "Art Nouveau",
            era = "1890s–1910s",
            shortLabel = "Nouveau",
            description = "Flowing whiplash ink lines, gilded botanical motifs, stained-glass jewel tones, and decorative elegance.",
            swatchColors = listOf(Color(0xFF284B47), Color(0xFFD4A24C), Color(0xFF9B4F5B), Color(0xFFF0DFC2)),
            promptDirective = "Ornate Art Nouveau decorative illustration with graceful sweeping dark ink outlines, gilded gold-leaf accents, stylized botanical curves, harmonious jewel-toned sage, muted rose, teal, and antique gold palette on aged lithograph paper."
        ),
        ArtStyle(
            id = "charcoal_sketch",
            name = "Charcoal Sketch",
            era = "Academic Studio",
            shortLabel = "Charcoal",
            description = "Expressive vine charcoal shading, cross-hatched contours, smudged velvety midtones on cream cotton rag.",
            swatchColors = listOf(Color(0xFF171717), Color(0xFF4B4947), Color(0xFF9E9A92), Color(0xFFEAE3D5)),
            promptDirective = "Fine-art academic charcoal and white chalk drawing on toned warm-cream laid cotton paper, expressive gestural linework, dynamic tonal cross-hatching, soft smudged atmospheric shadows, and crisp chalk highlights."
        ),
        ArtStyle(
            id = "pop_art",
            name = "Pop Art Print",
            era = "1960s Studio",
            shortLabel = "Pop Art",
            description = "Electric screenprint blocks, bold black ink contours, Ben-Day halftone dots, and punchy graphic contrast.",
            swatchColors = listOf(Color(0xFFE63946), Color(0xFFFFCA3A), Color(0xFF1982C4), Color(0xFF141414)),
            promptDirective = "Vibrant 1960s Pop Art silkscreen print with bold flat graphic color blocks of crimson, canary yellow, cyan, and magenta, crisp heavy black ink outlines, subtle Ben-Day halftone dot shading, and high-impact editorial contrast."
        ),
        ArtStyle(
            id = "surrealism",
            name = "Surrealism",
            era = "1930s–1950s",
            shortLabel = "Surreal",
            description = "Dreamlike golden twilight, poetic hyper-clarity, long dramatic shadows, and serene twilight skies.",
            swatchColors = listOf(Color(0xFF23395B), Color(0xFF547AA5), Color(0xFFE09F5A), Color(0xFF3E2D4C)),
            promptDirective = "Classic Surrealist oil painting blending meticulous hyper-clear detail with dreamlike atmospheric lighting, elongated poetic shadows, luminous amber twilight against deep cerulean sky, smooth seamless painterly brushwork, and quiet enigmatic wonder."
        )
    )

    fun findByIdOrName(query: String): ArtStyle? {
        val normalized = query.trim().lowercase()
        return all.firstOrNull {
            it.id == normalized ||
                it.name.lowercase() == normalized ||
                it.shortLabel.lowercase() == normalized ||
                normalized in it.name.lowercase() ||
                it.name.lowercase() in normalized
        }
    }

    fun buildPrompt(
        style: ArtStyle,
        strength: StyleStrength,
        customNote: String
    ): String {
        val trimmedNote = customNote.trim()
        val noteClause = if (trimmedNote.isNotEmpty()) {
            " Additional artistic direction from the creator: $trimmedNote."
        } else {
            ""
        }
        return buildString {
            append("Reimagine this photograph as an authentic ")
            append(style.name)
            append(" artwork. ")
            append(style.promptDirective)
            append(" Fidelity instruction: ")
            append(strength.guidance)
            append(" Fill the entire frame cleanly with the artwork, with no picture frame, no wall mockup, no borders, no signature, and no watermarks.")
            append(noteClause)
        }
    }
}
