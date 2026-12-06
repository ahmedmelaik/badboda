package com.melaik.badboda.core.model

import kotlinx.serialization.Serializable

/** Badboda's look-and-feel themes. Each one comes from a design reference. */
@Serializable
enum class BadbodaThemeStyle {
    /** Blue/purple space sky with stars (follows the dark mode setting). */
    SPACE,

    /** Clean white store with colorful candy cards. */
    CANDY,

    /** Bright yellow movie app with black chips. */
    SUNNY,

    /** Navy gaming dashboard with neon accents. */
    ARCADE,

    /** Charcoal video app with peach accents. */
    CINEMA,

    /** Soft cream pastel dashboard. */
    PASTEL,

    /** Clean minimal white: lots of space, black text, one accent. */
    MINIMAL_LIGHT,

    /** Clean minimal black: near-black surfaces, white text, one accent. */
    MINIMAL_DARK,

    /** Dark navy car-dashboard music look with soft blue light. */
    MIDNIGHT,

    /** Purple neon party look with glowing colorful cards and lime buttons. */
    NEON,

    /** Sleek black music app with a lime accent and soft color glow. */
    LIME,

    /** Soft embossed dark grey (neumorphic) with a glowing orange accent. */
    EMBER,

    /** Calm wellness look: warm cream, forest green, soft squircle icons. */
    CALM,

    /** Dark teal music look with orange glow and colorful gradient tiles. */
    TEAL,

    /** Blue glassmorphism: frosted see-through cards and glass icons. */
    GLASS,

    /** Slate night with lavender trail cards and a glowing moon. */
    TWILIGHT,

    /** Warm orange meditation glow with arch-shaped artwork. */
    SUNSET,

    /** Dark meditation app with layered desert dunes and wavy artwork. */
    DUNES,

    /** Soft neumorphic light: pale lavender-grey, raised white tiles, blue accent. */
    SOFT,

    /** Fresh white with a sky-teal header, peach accent and capsule artwork. */
    BREEZE,

    /** Deep purple night with lavender accents, like Badboda IPTV. */
    PURPLE,
}
