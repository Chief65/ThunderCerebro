package com.thundermc.mounts.model;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;

/**
 * Catalogo completo de 23 Skins de Caballo con rareza, precio en Zafiros,
 * particula de estela (trace), animacion de entrada y animacion de salida.
 */
public enum MountSkin {

    // ================= COMUNES (Base gratuita + pelajes puros) =================
    WHITE_PURE("white_pure", "Corcel Blanco Imperial", Rarity.COMUN, 0,
            EntityType.HORSE, Horse.Color.WHITE, Horse.Style.NONE, Material.WHITE_WOOL,
            "Pelaje níveo puro de linaje real. Tu fiel corcel inicial.",
            TraceType.NONE, AnimType.DESTELLO_IMPERIAL, AnimType.NUBE_SUAVE),

    BROWN_PURE("brown_pure", "Pardo Roble", Rarity.COMUN, 45,
            EntityType.HORSE, Horse.Color.BROWN, Horse.Style.NONE, Material.BROWN_WOOL,
            "Pelaje marrón clásico de gran templanza y porte noble.",
            TraceType.NONE, AnimType.DESTELLO_IMPERIAL, AnimType.NUBE_SUAVE),

    CHESTNUT_PURE("chestnut_pure", "Alazán de la Corona", Rarity.COMUN, 50,
            EntityType.HORSE, Horse.Color.CHESTNUT, Horse.Style.NONE, Material.ORANGE_WOOL,
            "Castaño cobrizo tradicional de la caballería real.",
            TraceType.CHISPAS_DORADAS, AnimType.DESTELLO_IMPERIAL, AnimType.NUBE_SUAVE),

    GRAY_PURE("gray_pure", "Niebla Plateada", Rarity.COMUN, 55,
            EntityType.HORSE, Horse.Color.GRAY, Horse.Style.NONE, Material.LIGHT_GRAY_WOOL,
            "Tono gris plata sobrio, elegante y resistente.",
            TraceType.BRISA_BLANCA, AnimType.RAFAGA_VIENTO, AnimType.NUBE_SUAVE),

    CREAMY_PURE("creamy_pure", "Palomino Dorado", Rarity.COMUN, 65,
            EntityType.HORSE, Horse.Color.CREAMY, Horse.Style.NONE, Material.YELLOW_WOOL,
            "Corcel crema luminoso con destellos cálidos al galope.",
            TraceType.CHISPAS_DORADAS, AnimType.DESTELLO_IMPERIAL, AnimType.CENIZA_DORADA),

    BLACK_PURE("black_pure", "Azabache Sombrío", Rarity.COMUN, 75,
            EntityType.HORSE, Horse.Color.BLACK, Horse.Style.NONE, Material.BLACK_WOOL,
            "Corcel de medianoche veloz y de presencia imponente.",
            TraceType.HUMO_OSCURO, AnimType.PULSO_SOMBRA, AnimType.DISIPACION_OSCURA),

    DARK_BROWN_PURE("dark_brown_pure", "Caoba Crepuscular", Rarity.COMUN, 75,
            EntityType.HORSE, Horse.Color.DARK_BROWN, Horse.Style.NONE, Material.TERRACOTTA,
            "Castaño profundo forjado en senderos de montaña.",
            TraceType.HOJAS_BOSQUE, AnimType.RAFAGA_VIENTO, AnimType.NUBE_SUAVE),

    // ================= RARAS (Luceros y Pintos con estelas tematicas) =================
    WHITE_SOCKS("white_socks", "Blanco Lucero", Rarity.RARA, 120,
            EntityType.HORSE, Horse.Color.WHITE, Horse.Style.WHITE, Material.WHITE_CARPET,
            "Blanco resplandeciente con calcetines y testuz luminosa.",
            TraceType.BRISA_BLANCA, AnimType.DESTELLO_IMPERIAL, AnimType.NUBE_SUAVE),

    CREAMY_SOCKS("creamy_socks", "Palomino Lucero", Rarity.RARA, 130,
            EntityType.HORSE, Horse.Color.CREAMY, Horse.Style.WHITE, Material.YELLOW_CARPET,
            "Palomino real con pezuñas níveas y estela solar.",
            TraceType.CHISPAS_DORADAS, AnimType.DESTELLO_IMPERIAL, AnimType.CENIZA_DORADA),

    BLACK_SOCKS("black_socks", "Medianoche Lucero", Rarity.RARA, 140,
            EntityType.HORSE, Horse.Color.BLACK, Horse.Style.WHITE, Material.BLACK_CARPET,
            "Negro azabache con marcas blancas de velocidad nocturna.",
            TraceType.POLVO_ESTELAR, AnimType.PULSO_SOMBRA, AnimType.DISIPACION_OSCURA),

    CHESTNUT_PAINT("chestnut_paint", "Alazán Pinto", Rarity.RARA, 150,
            EntityType.HORSE, Horse.Color.CHESTNUT, Horse.Style.WHITEFIELD, Material.ORANGE_CARPET,
            "Manto pinto cobrizo con energía ardiente al trotar.",
            TraceType.BRASAS_FUEGO, AnimType.ANILLO_FUEGO, AnimType.CENIZA_DORADA),

    BROWN_PAINT("brown_paint", "Overo Boscoso", Rarity.RARA, 150,
            EntityType.HORSE, Horse.Color.BROWN, Horse.Style.WHITEFIELD, Material.BROWN_CARPET,
            "Pinto salvaje de los bosques antiguos con aura esmeralda.",
            TraceType.HOJAS_BOSQUE, AnimType.BROTE_ESMERALDA, AnimType.NUBE_SUAVE),

    GRAY_PAINT("gray_paint", "Tormenta Pintada", Rarity.RARA, 165,
            EntityType.HORSE, Horse.Color.GRAY, Horse.Style.WHITEFIELD, Material.LIGHT_GRAY_CARPET,
            "Mantos claros como nubes de tempestad en pleno vuelo.",
            TraceType.GOTAS_TORMENTA, AnimType.RAFAGA_VIENTO, AnimType.TORBELLINO_HIELO),

    DARK_BROWN_PAINT("dark_brown_paint", "Caoba Salpicado", Rarity.RARA, 175,
            EntityType.HORSE, Horse.Color.DARK_BROWN, Horse.Style.WHITEFIELD, Material.RED_CARPET,
            "Pelaje oscuro con parches asimétricos de guerra.",
            TraceType.BRASAS_FUEGO, AnimType.ANILLO_FUEGO, AnimType.DISIPACION_OSCURA),

    // ================= EPICAS (Apaloosas y Moteados con VFX completos) =================
    WHITE_APPALOOSA_SNOW("white_appaloosa_snow", "Apaloosa Nevado", Rarity.EPICA, 260,
            EntityType.HORSE, Horse.Color.WHITE, Horse.Style.WHITE_DOTS, Material.SNOWBALL,
            "Manto glacial salpicado de escarcha pura de las cumbres.",
            TraceType.COPOS_HIELO, AnimType.EXPLOSION_ESCARCHA, AnimType.TORBELLINO_HIELO),

    WHITE_APPALOOSA_COAL("white_appaloosa_coal", "Apaloosa Carbón", Rarity.EPICA, 275,
            EntityType.HORSE, Horse.Color.WHITE, Horse.Style.BLACK_DOTS, Material.COAL,
            "Contraste volcánico de ceniza blanca y brasas oscuras.",
            TraceType.HUMO_OSCURO, AnimType.ANILLO_FUEGO, AnimType.DISIPACION_OSCURA),

    GRAY_DAPPLED("gray_dappled", "Tordo Tempestuoso", Rarity.EPICA, 285,
            EntityType.HORSE, Horse.Color.GRAY, Horse.Style.WHITE_DOTS, Material.FLINT,
            "Gris perla cargado con estática de cielo tormentoso.",
            TraceType.GOTAS_TORMENTA, AnimType.IMPACTO_RAYO, AnimType.TORBELLINO_HIELO),

    CHESTNUT_DAPPLED("chestnut_dappled", "Alazán Ígneo", Rarity.EPICA, 300,
            EntityType.HORSE, Horse.Color.CHESTNUT, Horse.Style.BLACK_DOTS, Material.BLAZE_POWDER,
            "Motas de carbón ardiente que dejan chispas al galopar.",
            TraceType.LLAMA_INFERNAL, AnimType.ANILLO_FUEGO, AnimType.CENIZA_DORADA),

    CREAMY_DAPPLED("creamy_dappled", "Marfil Celestial", Rarity.EPICA, 320,
            EntityType.HORSE, Horse.Color.CREAMY, Horse.Style.WHITE_DOTS, Material.GLOWSTONE_DUST,
            "Destellos áureos dignos de la guardia solar de ThunderMC.",
            TraceType.CHISPAS_DORADAS, AnimType.DESTELLO_IMPERIAL, AnimType.CENIZA_DORADA),

    DARK_BROWN_DAPPLED("dark_brown_dappled", "Nogal Encantado", Rarity.EPICA, 320,
            EntityType.HORSE, Horse.Color.DARK_BROWN, Horse.Style.WHITE_DOTS, Material.SPORE_BLOSSOM,
            "Corcel místico de los bosques profundos con esporas vivas.",
            TraceType.HOJAS_BOSQUE, AnimType.BROTE_ESMERALDA, AnimType.NUBE_SUAVE),

    BLACK_APPALOOSA_STARS("black_appaloosa_stars", "Ébano Estrellado", Rarity.EPICA, 360,
            EntityType.HORSE, Horse.Color.BLACK, Horse.Style.WHITE_DOTS, Material.AMETHYST_SHARD,
            "Pelaje nocturno sembrado de constelaciones arcanas.",
            TraceType.POLVO_ESTELAR, AnimType.PORTAL_ARCANO, AnimType.IMPLOSION_ARCANA),

    // ================= MITICA & DIVINA (Especiales No-Muertos) =================
    ZOMBIE_HORSE("zombie_horse", "Corcel de la Cripta", Rarity.MITICA, 600,
            EntityType.ZOMBIE_HORSE, null, null, Material.ZOMBIE_HEAD,
            "Corcel no-muerto resurgido de las tumbas arcanas con aura tóxica.",
            TraceType.AURA_CRIPTA, AnimType.ERUPCION_CRIPTA, AnimType.DISIPACION_OSCURA),

    SKELETON_HORSE("skeleton_horse", "Espectro del Rayo", Rarity.DIVINA, 900,
            EntityType.SKELETON_HORSE, null, null, Material.SKELETON_SKULL,
            "Corcel esquelético invocado por el trueno. Estela eléctrica pura.",
            TraceType.RAYO_ESPECTRAL, AnimType.IMPACTO_RAYO, AnimType.RELAMPAGO_SALIDA);

    public enum Rarity {
        COMUN("COMÚN", "#B8C4D4", "&7"),
        RARA("RARA", "#4DB2FF", "&b"),
        EPICA("ÉPICA", "#C86BFF", "&d"),
        MITICA("MÍTICA", "#59E94F", "&a"),
        DIVINA("DIVINA", "#FEEB00", "&6");

        private final String label;
        private final String hex;
        private final String legacy;

        Rarity(String label, String hex, String legacy) {
            this.label = label;
            this.hex = hex;
            this.legacy = legacy;
        }
        public String getLabel() { return label; }
        public String getHex() { return hex; }
        public String getLegacy() { return legacy; }
    }

    public enum TraceType {
        NONE("Sin estela", null, null),
        CHISPAS_DORADAS("Chispas Doradas", Particle.DUST, Color.fromRGB(254, 224, 52)),
        BRISA_BLANCA("Brisa Plateada", Particle.CLOUD, null),
        HUMO_OSCURO("Bruma Sombría", Particle.SMOKE, null),
        HOJAS_BOSQUE("Esporas del Bosque", Particle.HAPPY_VILLAGER, null),
        POLVO_ESTELAR("Polvo Estelar", Particle.END_ROD, null),
        BRASAS_FUEGO("Brasas Ardientes", Particle.FLAME, null),
        LLAMA_INFERNAL("Llama Infernal", Particle.SOUL_FIRE_FLAME, null),
        GOTAS_TORMENTA("Chispas de Tormenta", Particle.DUST, Color.fromRGB(80, 190, 255)),
        COPOS_HIELO("Copos de Escarcha", Particle.SNOWFLAKE, null),
        AURA_CRIPTA("Aura de Cripta", Particle.DUST, Color.fromRGB(72, 232, 86)),
        RAYO_ESPECTRAL("Estela Eléctrica", Particle.ELECTRIC_SPARK, null);

        private final String displayName;
        private final Particle particle;
        private final Color dustColor;

        TraceType(String displayName, Particle particle, Color dustColor) {
            this.displayName = displayName;
            this.particle = particle;
            this.dustColor = dustColor;
        }
        public String getDisplayName() { return displayName; }
        public Particle getParticle() { return particle; }
        public Color getDustColor() { return dustColor; }
    }

    public enum AnimType {
        // Entradas
        DESTELLO_IMPERIAL("Destello Imperial"),
        RAFAGA_VIENTO("Ráfaga de Viento"),
        PULSO_SOMBRA("Pulso de Sombras"),
        ANILLO_FUEGO("Anillo de Fuego"),
        BROTE_ESMERALDA("Brote Esmeralda"),
        EXPLOSION_ESCARCHA("Explosión de Escarcha"),
        PORTAL_ARCANO("Portal Arcano"),
        ERUPCION_CRIPTA("Erupción de Cripta"),
        IMPACTO_RAYO("Impacto de Rayo"),
        // Salidas
        NUBE_SUAVE("Desvanecimiento Suave"),
        CENIZA_DORADA("Cenizas Doradas"),
        DISIPACION_OSCURA("Disipación Sombría"),
        TORBELLINO_HIELO("Torbellino Glacial"),
        IMPLOSION_ARCANA("Implosión Arcana"),
        RELAMPAGO_SALIDA("Relámpago Espectral");

        private final String displayName;
        AnimType(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    private final String id;
    private final String displayName;
    private final Rarity rarity;
    private final int zafiroPrice;
    private final EntityType entityType;
    private final Horse.Color color;
    private final Horse.Style style;
    private final Material icon;
    private final String description;
    private final TraceType trace;
    private final AnimType enterAnim;
    private final AnimType exitAnim;

    MountSkin(String id, String displayName, Rarity rarity, int zafiroPrice,
              EntityType entityType, Horse.Color color, Horse.Style style, Material icon,
              String description, TraceType trace, AnimType enterAnim, AnimType exitAnim) {
        this.id = id;
        this.displayName = displayName;
        this.rarity = rarity;
        this.zafiroPrice = zafiroPrice;
        this.entityType = entityType;
        this.color = color;
        this.style = style;
        this.icon = icon;
        this.description = description;
        this.trace = trace;
        this.enterAnim = enterAnim;
        this.exitAnim = exitAnim;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public Rarity getRarity() { return rarity; }
    public int getZafiroPrice() { return zafiroPrice; }
    public EntityType getEntityType() { return entityType; }
    public Horse.Color getColor() { return color; }
    public Horse.Style getStyle() { return style; }
    public Material getIcon() { return icon; }
    public String getDescription() { return description; }
    public TraceType getTrace() { return trace; }
    public AnimType getEnterAnim() { return enterAnim; }
    public AnimType getExitAnim() { return exitAnim; }
    public boolean isUndead() { return entityType != EntityType.HORSE; }

    public static MountSkin fromId(String id) {
        if (id == null) return WHITE_PURE;
        for (MountSkin s : values()) {
            if (s.id.equalsIgnoreCase(id) || s.name().equalsIgnoreCase(id)) return s;
        }
        return WHITE_PURE;
    }
}
