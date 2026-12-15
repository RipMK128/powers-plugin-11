package com.mythicpowers.power;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.mythicpowers.power.AbilitySpec.ab;
import static com.mythicpowers.power.AbilitySpec.ult;
import static com.mythicpowers.power.Archetype.*;
import static com.mythicpowers.power.Rarity.*;
import static com.mythicpowers.power.Status.*;

/**
 * All 50 powers. 1.21.0 took twenty out (Astral, Tempest, Verdant, Tidal, Fate, Gorgon, Soul, Venom, Nebula, Abyss,
 * Quantum, Nightmare, Prism, Anansi, Hydra, Quetzalcoatl, Anubis, Ouroboros, Banshee and Kitsune: never reuse those names,
 * or the old names below, since saved players and old config folders still use them), 1.32.0 added ten (Bramble,
 * Torrent, Miasma, Volt, Echo, Alchemist, Drakon, Reaper, Fenrir and Djinn) and 1.40.0 twenty more, five each for
 * Common, Rare, Epic and Legendary (see addedIn140), and put Eclipse back in VoidBorn next to Void. Every rarity is there
 * and every ability type is used by at least one power.
 *
 * 1.29.0: every power has a POOL of abilities and players CHOOSE the three they use (ChoiceGui): right after the roll
 * they pick ability 1 out of 3, when ability 2 unlocks they pick it out of 3 more, and when the ultimate unlocks they
 * pick 1 of the power's 3 ultimates. 100 abilities were added for that: every power got 3 abilities and 2 ultimates, so
 * it has 5 abilities and 3 ultimates (Erebus 7 and 3). Every player has exactly 3 at a time, Erebus included (it had 5
 * slots until 1.29.0). The abilities each power had before keep their numbers in the list (1, 2 and the old ultimate 3,
 * for Erebus 1 to 5), so config.yml settings and old migrations still find them; the new ones come after them.
 * No two abilities of one power share a type, so every choice plays differently.
 *
 * 1.26.0 gave every power a new name (the second name below is the old one, so saved players, old commands and old
 * config.yml folders still find it), made Erebus (Void) the only power of the ??? rarity and moved Umbra (Eclipse) and
 * Starfall (StrikeDown) down to Mythic. 1.27.0 gave every ability and passive a new name too (the 1.26 ability names are
 * in MythicPowers.abilityNames126, so config.yml can be updated).
 * ab(name, description, archetype, cooldownSec, damageHP, radius, range, duration/count, status) = an ability,
 * ult(...) = an ultimate.
 */
public enum Power {

    // ======================== THE ORIGINAL EIGHT ========================

    // 1.34.0: called Void again (it was Erebus from 1.26.0 to 1.33.0), and the VoidBorn rarity is its own. The constant
    // keeps the name EREBUS, which players' saved powers use; id() makes its config.yml folder powers.void.
    EREBUS("Void", "Void", SECRET, Material.ECHO_SHARD, "◈", "erased from existence",
            "The primordial dark, the hungry nothing that was here before the stars. The first power of the VoidBorn rarity and the strongest power there is: abilities that hit harder than any other, ten times the effects of a normal power, and an ultimate that tears the battlefield out of existence.",
            Theme.of(0x7A2CFF, 0x14002B, 0xD6A8FF, Material.BLACK_CONCRETE, Material.PURPLE_STAINED_GLASS, "◈⟡✧◇⊘◬",
                    Sound.BLOCK_END_PORTAL_FRAME_FILL, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE),
            // 1.20: Strength I (was III, which made a sword crit close to a one-shot) and Resistance I instead
            Passive.effects("Primordial", "The void walks with you: permanent Speed II, Strength I, Resistance I and Fire Resistance, and you never take fall damage.",
                    Passive.Special.NO_FALL,
                    new Passive.Buff(PotionEffectType.SPEED, 1),
                    new Passive.Buff(PotionEffectType.STRENGTH, 0),
                    new Passive.Buff(PotionEffectType.RESISTANCE, 0),
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0)),
            ab("Spear of Nothing", "Tear a triple lance of pure nothingness through space, piercing every foe in its path and leaving a wound in reality behind.", BEAM, 4, 9, 2.0, 40, 0, SLOW),
            ab("Starless Step", "Step through a rift in reality. A black hole swallows the spot you leave and another one detonates where you arrive.", BLINK, 5, 9, 5.5, 28, 0, BLIND),
            ab("Hungering Shards", "Release eight hunting fragments of the void that seek out enemies and burst into tiny black holes.", ORB, 7, 5, 4, 40, 8, DARKNESS),
            ab("Unbeing", "Brand up to eight enemies. A moment later the void tears them out of existence and silences their powers.", MARK, 10, 12, 0, 32, 30, SILENCE),
            ult("Devourer of Stars", "Rise above the battlefield and open a black hole in the sky, circled by three smaller ones. It drags everything in, void lightning tears the ground apart, then it collapses in a cataclysmic explosion.", OBLIVION, 70, 2.5, 15, 0, 140, SLOW),
            // 1.29.0: three more abilities and two more ultimates to choose from
            ab("Null Exchange", "Fold space and trade places with the enemy you look at. The void tears at them on the way, and everyone near where you land is swallowed by darkness.", SWAP, 6, 8, 3.5, 30, 0, DARKNESS),
            ab("Hollow Star", "Tear a black hole open where you look. It drags every enemy in, crushes them with every pulse and collapses in a blast of nothing.", SINGULARITY, 8, 2.5, 6, 28, 60, SLOW),
            ab("Entropy", "Curse the enemy you look at with entropy. Every second the void eats away at them and at everyone standing beside them.", HEX, 8, 2, 2.5, 32, 120, WITHER),
            ult("Dead Star", "A dead star falls out of the void onto the spot you look at. Its shadow spreads over the ground, then it crashes down and erases everything around it.", METEOR, 75, 9, 9, 40, 40, DARKNESS),
            ult("Starless Night", "The stars go out. A sea of nothing spreads around you and follows you, silencing and devouring every enemy inside it every half second.", FIELD, 70, 2, 11, 0, 140, SILENCE)),

    // 1.26.0: Mythic now (it was in the top rarity). Its first three abilities were a chain bolt, a leap and a thrown
    // mace, the same types as Pandora's Jinx Chain and Odinson's Bifrost Leap and Thunder Throw, so they got new types.
    // 1.28.0: two abilities and the ultimate, like every Mythic power (Bolt Rush and Cloudburst are gone).
    STARFALL("Starfall", "StrikeDown", MYTHIC, Material.MACE, "⚡", "struck down from the heavens",
            "When the heavens fall, they fall on your enemies. The abyss and the black sun, bound together by the storm: a black hole and a black sun in one ultimate, and meteors that fall on every enemy within 100 blocks.",
            Theme.of(0xFFD21F, 0x7A2CFF, 0xFF8A1F, Material.GOLD_BLOCK, Material.YELLOW_STAINED_GLASS, "⚡◈◉ϟ✦",
                    Sound.ITEM_TRIDENT_THUNDER, Sound.ENTITY_LIGHTNING_BOLT_THUNDER),
            // 1.20: Strength I (was II)
            Passive.effects("Skyborn", "Permanent Speed II, Fire Resistance and Strength I, and you never take fall damage.",
                    Passive.Special.NO_FALL,
                    new Passive.Buff(PotionEffectType.SPEED, 1),
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0),
                    new Passive.Buff(PotionEffectType.STRENGTH, 0)),
            ab("Skybrand", "Brand up to five enemies in front of you with lightning. A moment later the storm strikes each of them down.", MARK, 6, 7, 0, 30, 30, SLOW),
            ab("Meteor Mace", "Swing the mace of heaven in a wide arc. A cone of lightning smashes everyone in front of you and silences their powers.", CONE, 7, 6.5, 4.5, 9, 0, SILENCE),
            ult("Heavenfall", "Rise into the storm as a black hole and a black sun circle each other in the sky. Lightning strikes down everything around you, meteors fall on every enemy within 100 blocks, then the two collide in one colossal blast.", JUDGEMENT, 80, 3.5, 13, 100, 120, SLOW),
            // 1.29.0
            ab("Falling Star", "Call a star down on the spot you look at. A ring of light shows where it will land, then it crashes down and throws everyone into the air.", METEOR, 7, 6, 4, 30, 30, KNOCKUP),
            ab("Thunderstep", "Turn into a bolt of lightning and streak forward, striking and blinding everything you pass.", DASH, 6, 6, 2.5, 12, 0, BLIND),
            ab("Lightning Rod", "Plant a lightning rod where you look. For a few seconds it calls lightning down on the closest enemy every half second.", TOTEM, 9, 3, 8, 24, 80, SLOW),
            ult("Starstorm", "Rip the sky open over the spot you look at. Falling stars rain down for 4 seconds and burst on everything beneath them.", RAIN, 80, 3.5, 8, 32, 80, BLIND),
            ult("Storm Avatar", "Become the storm. Lightning bursts out around you, then for 10 seconds you move and strike with the speed and strength of a god and shrug off blows.", FRENZY, 75, 6, 6, 0, 200, KNOCKUP)),

    CIPHER("Cipher", "Null", LEGENDARY, Material.STRUCTURE_VOID, "∅", "nullified",
            "Not darkness, not light: the zero at the end of everything. Cipher deletes power and leaves only silence behind.",
            Theme.of(0xF2F2F2, 0x2A2A2A, 0x3DFFD8, Material.WHITE_CONCRETE, Material.LIGHT_GRAY_STAINED_GLASS, "∅⌀Ø⊘",
                    Sound.BLOCK_BEACON_DEACTIVATE, Sound.BLOCK_CONDUIT_DEACTIVATE),
            Passive.effect("Encrypted", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Redact", "Brand up to five enemies in front of you. A moment later their existence is set to zero, silencing their powers.", MARK, 13, 7, 0, 20, 30, SILENCE),
            ab("White Noise", "Release a crescent of static that erases everything it passes through.", WAVE, 9, 5, 3, 16, 1, WEAKNESS),
            ult("Zero Field", "Collapse an area into a null field. Enemies inside are trapped, silenced and slowly deleted.", PRISON, 75, 1.8, 6, 22, 80, SILENCE),
            // 1.29.0
            ab("Null Line", "Draw a white line of pure zero that deletes the strength of everything it passes through.", BEAM, 8, 5, 1.2, 30, 0, WEAKNESS),
            ab("Transpose", "Swap places with the enemy you look at, as if neither of you had ever been where you were. Their powers are left silenced.", SWAP, 7, 6, 3, 24, 0, SILENCE),
            ab("Firewall", "Wrap yourself in a shell of static. While it holds you take less damage, and enemies who touch it are shocked, weakened and thrown back.", BARRIER, 9, 4, 3, 0, 100, WEAKNESS),
            ult("Divide by Zero", "Divide the spot you look at by zero. A hole in the world drags everything in, erases a little of it with every pulse, then collapses into nothing.", SINGULARITY, 80, 1.8, 7, 24, 100, SILENCE),
            ult("System Purge", "Flag up to five enemies in front of you for deletion. Every second they and everyone beside them are erased a little more, their powers silenced.", HEX, 75, 1.8, 2.5, 24, 120, SILENCE)),

    SERAPH("Seraph", "Light", EPIC, Material.GLOWSTONE_DUST, "✦", "purified",
            "Blinding radiance with six burning wings. Seraph strikes from afar and passes judgement on all beneath it.",
            Theme.of(0xFFF3B0, 0xFFC93C, 0xFFFFFF, Material.PEARLESCENT_FROGLIGHT, Material.YELLOW_STAINED_GLASS, "✦✧☀✶",
                    Sound.BLOCK_BEACON_ACTIVATE, Sound.BLOCK_AMETHYST_BLOCK_CHIME),
            Passive.effect("Halo", "Permanent night vision.", PotionEffectType.NIGHT_VISION, 0),
            ab("Dawnbreak", "Fire a searing lance of light that burns through everything it pierces.", BEAM, 7, 5, 1.2, 28, 0, GLOW),
            ab("Sanctuary", "Raise a wall of holy light in front of you for 5 seconds. Enemies who touch it are thrown back, and arrows bounce off it.", WALL, 13, 5, 4.5, 4, 100, BLIND),
            ult("Choir of Spears", "Call down a storm of radiant spears from the heavens upon the target area.", RAIN, 75, 3, 7, 28, 70, GLOW),
            // 1.29.0
            ab("Radiance", "Burst with holy light. Every enemy around you is blinded and thrown back.", NOVA, 7, 5, 5, 0, 0, BLIND),
            ab("Wings of Dawn", "Spread six burning wings, soar into the sky and come down on the spot you look at in a blast of light that reveals everyone it hits.", LEAP, 8, 6, 4.5, 18, 0, GLOW),
            ab("Feather Storm", "Beat your wings and fire a fan of seven blades of light. Each one cuts the first enemy it reaches.", VOLLEY, 7, 2, 0.8, 24, 7, GLOW),
            ult("Sacred Ground", "Bless the ground around you. It follows you, and every enemy on it burns in holy light every half second and shows through walls.", FIELD, 75, 2, 9, 0, 160, GLOW),
            ult("Eye of Heaven", "Open the eye of heaven and pour its light from your hands for 4 seconds. The ray follows your aim and burns through everything in its path.", RAY, 75, 1.4, 2.5, 36, 80, BLIND)),

    NIGHTFALL("Nightfall", "Dark", EPIC, Material.WITHER_ROSE, "☽", "consumed",
            "The crimson dark that hunts. Nightfall withers its prey and smothers the light around them.",
            Theme.of(0xC41E3A, 0x1A0008, 0x5C0A1E, Material.POLISHED_BLACKSTONE, Material.RED_STAINED_GLASS, "☽✠✟☾",
                    Sound.ENTITY_WITHER_SHOOT, Sound.ENTITY_WITHER_BREAK_BLOCK),
            Passive.effect("Dusk Stalker", "Permanent Haste I.", PotionEffectType.HASTE, 0),
            ab("Crimson Sickle", "Hurl a blood-red crescent that cuts through every enemy on its way out, then curves back to your hand and cuts them again.", BOOMERANG, 9, 4.5, 2.2, 20, 0, DARKNESS),
            ab("Night Leash", "Chain the enemy you look at to yourself for 3 seconds. The chain bites into them, and if they try to run it drags them back.", TETHER, 14, 1.6, 3, 20, 60, WITHER),
            ult("Scarlet Moon", "Raise a blood moon over the battlefield. For 6 seconds it strikes the three closest enemies beneath it with crimson lightning every half second.", TOTEM, 80, 3.2, 10, 22, 120, WITHER),
            // 1.29.0
            ab("Night Hook", "Hurl a crimson hook at the enemy you look at and drag them out of the light to your feet, withering them.", HOOK, 7, 5, 1.2, 22, 0, WITHER),
            ab("Crimson Mire", "Spill a pool of living darkness where you look. Everyone standing in it withers every half second.", FIELD, 9, 1.6, 4, 22, 100, WITHER),
            ab("Night Terror", "Curse the enemy you look at with nightmares. Every second the dark bites them and everyone beside them.", HEX, 8, 1.6, 2, 24, 100, DARKNESS),
            ult("Red Night", "Raise a sigil of blood over the battlefield. Crimson lightning strikes across the area, then it ends in one great blast.", CATACLYSM, 80, 3.2, 9, 0, 80, WITHER),
            ult("Bat Swarm", "A swarm of crimson shadows circles you for 6 seconds and tears at every enemy near you.", AURA, 70, 2, 5, 0, 120, DARKNESS)),

    WRAITH("Wraith", "Shadow", RARE, Material.PHANTOM_MEMBRANE, "◐", "swallowed by shadow",
            "Swift and unseen. Wraith strikes from angles no one is watching.",
            Theme.of(0x6E6E8C, 0x0E0E14, 0xB9B9D6, Material.GRAY_CONCRETE, Material.TINTED_GLASS, "◐◑◒◓",
                    Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, Sound.ENTITY_PLAYER_ATTACK_SWEEP),
            Passive.effect("Unseen", "Permanent Speed I.", PotionEffectType.SPEED, 0),
            ab("Hollow Twin", "Melt into the shadows. A shadow double of you runs on ahead and bursts when an enemy reaches it or after 2 seconds, hurting everyone nearby.", DECOY, 9, 5.5, 3.5, 10, 40, BLIND),
            ab("Veil Strike", "Vanish and reappear where you are looking, tearing into nearby enemies.", BLINK, 10, 5, 3, 15, 0, WEAKNESS),
            ult("Ghost Waltz", "Summon orbiting shadow blades that shred everything around you.", AURA, 60, 2, 4.5, 0, 120, BLIND),
            // 1.29.0
            ab("Shadow Rush", "Dash through the shadows at blinding speed, cutting and blinding everything you pass.", DASH, 6, 5, 2.5, 11, 0, BLIND),
            ab("Switch", "Trade places with the enemy you look at in a blink of shadow. They are left weakened, and so is everyone near where you land.", SWAP, 7, 5, 3, 22, 0, WEAKNESS),
            ab("Shadow Knives", "Throw a fan of five shadow knives. Each one cuts the first enemy it reaches and smothers them in darkness.", VOLLEY, 6, 2, 0.7, 20, 5, DARKNESS),
            ult("Gloom", "Drown the ground around you in living shadow. It follows you, and every enemy in it is blinded and cut every half second.", FIELD, 65, 2, 8, 0, 160, BLIND),
            ult("Haunting", "Haunt up to five enemies in front of you. Every second ghosts claw at them and at everyone standing beside them.", HEX, 60, 1.8, 2.5, 22, 120, DARKNESS)),

    // 1.26.0: Mythic now (it was in the top rarity); none of its ability types clash with another Mythic power's.
    // 1.28.0: two abilities and the ultimate, like every Mythic power (Penumbra and Ring of Fire are gone).
    // 1.40.0: called Eclipse again and back in the top rarity, VoidBorn, next to Void. The constant keeps the name UMBRA,
    // which players' saved powers use; id() makes its config.yml folder powers.eclipse.
    UMBRA("Eclipse", "Eclipse", SECRET, Material.SUNFLOWER, "◉", "eclipsed",
            "When the moon devours the sun, the world goes dark. Eclipse is born where the light dies and walks beside Void in the VoidBorn rarity: the corona's fire in every blow, and an ultimate that hangs a burning black sun over the battlefield.",
            Theme.of(0xFF8A1F, 0x0B0B0B, 0xFFE3A3, Material.BLACK_CONCRETE, Material.ORANGE_STAINED_GLASS, "◉☉◯●",
                    Sound.BLOCK_BEACON_POWER_SELECT, Sound.ENTITY_GENERIC_EXPLODE),
            Passive.effect("Solar Fury", "The corona burns in your blows: permanent Strength I.", PotionEffectType.STRENGTH, 0),
            ab("Burning Gaze", "Pour a ray of corona fire out of your hands for 1.5 seconds. It follows your aim, pierces every foe in its path and sets them ablaze.", RAY, 7, 1.6, 1.8, 36, 30, BURN),
            ab("Moon's Maw", "Hang a miniature eclipse where you look. It drags enemies in and scorches them with every pulse before it collapses.", SINGULARITY, 13, 2, 5.5, 24, 60, BLIND),
            ult("Dying Star", "Rise into the sky and become the eclipse. A burning black sun sweeps the ground with corona flares, its pulses throw everyone back, then it explodes like a dying star.", CORONA, 90, 2, 12, 0, 140, BURN),
            // 1.29.0
            ab("Solar Flare", "Burst with corona fire. Every enemy around you is set ablaze and thrown back.", NOVA, 7, 5, 5, 0, 0, BURN),
            ab("Umbral Step", "Step into the moon's shadow and out of it where you look, blinding everyone around the spot you arrive.", BLINK, 7, 5, 3.5, 22, 0, BLIND),
            ab("Crescent Flame", "Hurl a burning crescent of the eclipse that sweeps through everyone in front of you.", WAVE, 7, 5, 3, 16, 1, BURN),
            ult("Fallen Sun", "Pull the black sun out of the sky. Its shadow spreads over the spot you look at, then it crashes down in a blast of corona fire.", METEOR, 85, 9, 9, 36, 40, BURN),
            ult("Firestorm", "Raise a pillar of corona fire that rolls forward for 6 seconds, dragging enemies in and burning them every half second.", TORNADO, 80, 2, 4, 24, 120, BURN)),

    PANDORA("Pandora", "Chaos", MYTHIC, Material.END_CRYSTAL, "✺", "torn apart by chaos",
            "The box that should never have been opened. Pandora never looks the same twice and curses everything it touches.",
            new Theme(0xFF1F5A, 0x00F0FF, 0xFFD000, Material.MAGENTA_GLAZED_TERRACOTTA, Material.MAGENTA_STAINED_GLASS, "✺✹☄✷",
                    Sound.ENTITY_EVOKER_CAST_SPELL, Sound.ENTITY_FIREWORK_ROCKET_BLAST, Theme.Mode.CHAOTIC),
            Passive.effect("Mischief", "Permanent Haste II.", PotionEffectType.HASTE, 1),
            ab("Jinx Chain", "A crackling bolt of chaos that jumps between four enemies.", CHAIN, 9, 5, 7, 22, 4, NAUSEA),
            ab("Wild Tide", "Release a wave of broken physics that flings enemies into the air.", WAVE, 11, 6, 3.5, 18, 1, LEVITATE),
            ult("The Box Opens", "Reality shatters. Chaotic strikes rain across a huge area, each carrying a random curse.", CATACLYSM, 90, 4, 10, 0, 90, RANDOM),
            // 1.29.0
            ab("Bad Omens", "Release four omens of chaos that hunt down enemies and burst with a random curse.", ORB, 7, 3, 3, 26, 4, RANDOM),
            ab("Mix-Up", "Swap places with the enemy you look at. Chaos fills the gap and scrambles the senses of everyone near where you land.", SWAP, 7, 5, 3.5, 24, 0, NAUSEA),
            ab("Jack-in-the-Box", "Hide a box of chaos where you look. When an enemy comes close it bursts open, dragging everyone nearby in with a random curse.", TRAP, 8, 6, 4, 22, 300, RANDOM),
            ult("Curse of the Box", "Curse up to five enemies in front of you. Every second a random curse strikes them and everyone standing beside them.", HEX, 80, 2, 2.5, 24, 120, RANDOM),
            ult("A Hundred Evils", "Throw the box wide open and loose a fan of twelve evils. Each one strikes the first enemy it reaches with a random curse.", VOLLEY, 75, 2, 1.0, 28, 12, RANDOM)),

    // ======================== THE REST ========================

    EMBER("Ember", "Inferno", COMMON, Material.BLAZE_POWDER, "♨", "incinerated",
            "Living wildfire. Ember sets the world ablaze and leaves nothing but ash.",
            Theme.of(0xFF5A00, 0xFFB000, 0x8B0000, Material.MAGMA_BLOCK, Material.ORANGE_STAINED_GLASS, "♨✹✦",
                    Sound.ITEM_FIRECHARGE_USE, Sound.ENTITY_BLAZE_SHOOT),
            Passive.effect("Kindled", "Permanent fire resistance.", PotionEffectType.FIRE_RESISTANCE, 0),
            ab("Scorch Beam", "Fire a lance of white-hot flame that ignites everything it pierces.", BEAM, 7, 5, 1.2, 24, 0, BURN),
            ab("Firebreath", "Breathe a roaring stream of fire for 2.5 seconds. It follows your aim and burns everything in front of you.", RAY, 12, 1.1, 1.4, 10, 50, BURN),
            ult("Magma Rain", "Rain molten meteors upon the target area.", RAIN, 75, 3, 7, 26, 70, BURN),
            // 1.29.0
            ab("Fireball", "Hurl a roaring fireball that explodes on impact and sets everyone around it ablaze.", ORB, 7, 6, 3, 28, 1, BURN),
            ab("Burning Ground", "Set the ground where you look on fire. Everyone standing in it burns every half second.", FIELD, 9, 1.4, 4, 22, 100, BURN),
            ab("Combustion", "Explode in a ring of flame that burns and throws back every enemy around you.", NOVA, 7, 5, 4.5, 0, 0, BURN),
            ult("Meteor Strike", "Call a burning meteor down on the spot you look at. Its shadow grows on the ground, then it crashes down and sets the area ablaze.", METEOR, 70, 8, 8, 34, 40, BURN),
            ult("Wildfire", "Set your blood on fire. A wave of flame bursts out around you, then for 10 seconds you move and strike faster and harder and shrug off blows.", FRENZY, 65, 5, 5, 0, 200, BURN)),

    GLACIER("Glacier", "Frost", COMMON, Material.BLUE_ICE, "❄", "shattered",
            "The bite of eternal winter. Glacier slows, freezes and shatters.",
            Theme.of(0xA8E6FF, 0xFFFFFF, 0x3FA9F5, Material.BLUE_ICE, Material.LIGHT_BLUE_STAINED_GLASS, "❄❅❆✻",
                    Sound.ENTITY_PLAYER_HURT_FREEZE, Sound.BLOCK_GLASS_BREAK),
            Passive.effect("Frozen Hide", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Hailstone", "Hurl a spinning shard of ice that shatters into a freezing burst.", ORB, 8, 6, 3, 28, 1, FREEZE),
            ab("Cold Snap", "Blast freezing air outward, frostbiting all nearby enemies.", NOVA, 12, 5, 5, 0, 0, FREEZE),
            ult("Deep Freeze", "Freeze an entire area solid. Enemies inside are locked in place and slowly shattered.", PRISON, 70, 1.6, 6, 20, 80, FREEZE),
            // 1.29.0
            ab("Ice Wall", "Raise a wall of solid ice in front of you. Enemies who touch it are frozen and thrown back, and arrows bounce off it.", WALL, 13, 4, 4, 4, 100, FREEZE),
            ab("Frost Spikes", "Spikes of ice burst out of the ground in a line in front of you, freezing everyone they hit.", ERUPTION, 10, 6, 1.8, 14, 1, FREEZE),
            ab("Ice Slide", "Slide forward on a trail of ice, slowing everyone you pass.", DASH, 6, 5, 2.5, 10, 0, SLOW),
            ult("Permafrost", "Freeze the ground around you. It follows you, and every enemy on it is frostbitten every half second.", FIELD, 65, 1.6, 8, 0, 160, FREEZE),
            ult("Blizzard", "Raise a howling blizzard that rolls forward for 6 seconds, dragging enemies in and freezing them every half second.", TORNADO, 70, 1.6, 4, 22, 120, FREEZE)),

    VAMPIRE("Vampire", "Blood", RARE, Material.REDSTONE, "✚", "drained dry",
            "Every heartbeat is a weapon. Vampire steals life from its enemies to fuel its own.",
            Theme.of(0xD0002A, 0x4A000E, 0xFF5C7A, Material.REDSTONE_BLOCK, Material.RED_STAINED_GLASS, "✚♱☩✟",
                    Sound.ENTITY_WARDEN_HEARTBEAT, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH),
            Passive.special("Lifedrinker", "Killing an enemy heals you for 2❤.", Passive.Special.HEAL_ON_KILL),
            ab("Bloodletting", "Slash a crescent of blood forward, stealing life from everyone it cuts.", WAVE, 9, 5, 3, 15, 1, LIFESTEAL),
            ab("Bite Mark", "Brand enemies in front of you; their blood bursts out and flows back to you.", MARK, 13, 6, 0, 18, 30, LIFESTEAL),
            ult("Bloodfeast", "Create a whirlpool of blood that drags enemies in and drains them.", SINGULARITY, 75, 1.6, 6.5, 22, 90, LIFESTEAL),
            // 1.29.0
            ab("Blood Bond", "Bind the enemy you look at to you with a cord of blood. It drains them every half second, and if they run it drags them back.", TETHER, 8, 1.6, 3, 18, 60, LIFESTEAL),
            ab("Blood Hook", "Throw a hook of hardened blood at the enemy you look at and rip them to you, drinking what they lose.", HOOK, 7, 5, 1.2, 20, 0, LIFESTEAL),
            ab("Bat Form", "Burst into a swarm of bats and come together again where you look, blinding everyone around the spot you arrive.", BLINK, 7, 5, 3, 18, 0, BLIND),
            ult("Crimson Tide", "Flood the ground around you with blood. It follows you, draining every enemy in it every half second, and you drink what they lose.", FIELD, 70, 1.6, 8, 0, 160, LIFESTEAL),
            ult("Bloodlust", "Give in to the thirst. Blood tears out around you, then for 10 seconds you move and strike faster and harder and shrug off blows.", FRENZY, 60, 5, 5, 0, 200, LIFESTEAL)),

    TREMOR("Tremor", "Terra", COMMON, Material.DRIPSTONE_BLOCK, "▲", "crushed",
            "The strength of the mountains. Tremor shakes the earth and buries its foes in stone.",
            Theme.of(0xC2A27A, 0x5C4033, 0xE8D5B0, Material.DRIPSTONE_BLOCK, Material.COBBLED_DEEPSLATE, "▲◆■",
                    Sound.ENTITY_IRON_GOLEM_ATTACK, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR),
            Passive.effect("Stoneskin", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Stone Bulwark", "Raise a wall of stone light in front of you for 5 seconds. Enemies who touch it are thrown back, and arrows bounce off it.", WALL, 14, 4, 4, 4, 100, SLOW),
            ab("Groundbreaker", "Leap high into the air and slam into the ground where you look, launching everyone around you skyward.", LEAP, 12, 6, 5, 14, 0, KNOCKUP),
            ult("Titan Pillar", "Raise a towering monolith where you look. For 6 seconds it hurls stone at the three closest enemies every half second.", TOTEM, 65, 3, 9, 20, 120, SLOW),
            // 1.29.0
            ab("Fault Line", "Crack the ground open in three lines in front of you. Stone spikes burst out along them and throw enemies into the air.", ERUPTION, 10, 6, 1.6, 14, 3, KNOCKUP),
            ab("Quake Stomp", "Stomp so hard the ground shakes, slowing and throwing back every enemy around you.", NOVA, 7, 5, 5, 0, 0, SLOW),
            ab("Rock Armor", "Wrap yourself in armor of living rock. While it holds you take less damage, and enemies who touch you are battered, slowed and thrown back.", BARRIER, 9, 4, 2.5, 0, 100, SLOW),
            ult("Mountain Fall", "Tear a mountain out of the sky. Its shadow spreads over the spot you look at, then it crashes down and throws everything below into the air.", METEOR, 70, 8, 8, 30, 40, KNOCKUP),
            ult("Sinkhole", "Open a sinkhole where you look. It drags everyone in and crushes them with every pulse, then caves in.", SINGULARITY, 70, 1.6, 6.5, 22, 100, SLOW)),

    ZEPHYR("Zephyr", "Gale", COMMON, Material.FEATHER, "༄", "blown away",
            "The untamed sky. Zephyr is the fastest power alive and scatters enemies like leaves.",
            Theme.of(0xE8FFF7, 0x8FE3C8, 0xFFFFFF, Material.WHITE_STAINED_GLASS, Material.GLASS, "༄≈∿",
                    Sound.ENTITY_PHANTOM_FLAP, Sound.ENTITY_ENDER_DRAGON_FLAP),
            Passive.effect("Windrunner", "Permanent Speed II.", PotionEffectType.SPEED, 1),
            ab("Slipstream", "Ride a cyclone forward, flinging enemies into the air.", DASH, 6, 4, 2.5, 10, 0, KNOCKUP),
            ab("Air Razor", "Throw a spinning blade of wind. It slices every enemy on its way out, then whirls back to you and slices them again, flinging them into the air.", BOOMERANG, 8, 4, 2.2, 16, 0, KNOCKUP),
            ult("Hurricane", "Wrap yourself in a raging cyclone of wind blades.", AURA, 60, 2, 5, 0, 120, LEVITATE),
            // 1.29.0
            ab("Gust", "Send a wall of wind rolling forward that lifts everyone it hits into the air.", WAVE, 7, 5, 3.5, 16, 1, LEVITATE),
            ab("Wind Step", "Become the wind and blow to the spot you look at, throwing everyone around where you arrive into the air.", BLINK, 6, 5, 3, 18, 0, KNOCKUP),
            ab("Feather Darts", "Flick a fan of five razor feathers. Each one cuts the first enemy it reaches and slows them.", VOLLEY, 6, 2, 0.7, 22, 5, SLOW),
            ult("Twister", "Raise a giant twister that roams forward for 6 seconds, sucking enemies in and lifting them every half second.", TORNADO, 60, 1.6, 4.5, 24, 120, LEVITATE),
            ult("Gale Force", "Become the gale. A blast of wind bursts out around you, then for 10 seconds you run and strike like a storm and shrug off blows.", FRENZY, 60, 5, 5, 0, 200, KNOCKUP)),

    AEON("Aeon", "Chrono", MYTHIC, Material.CLOCK, "⌛", "erased from the timeline",
            "Master of the second hand. Aeon freezes time, rewinds mistakes and strikes before you can blink.",
            Theme.of(0xFFC857, 0x2EC4B6, 0xFFF4D6, Material.GOLD_BLOCK, Material.YELLOW_STAINED_GLASS, "⌛ⅫⅢⅥⅨ",
                    Sound.BLOCK_BELL_RESONATE, Sound.BLOCK_NOTE_BLOCK_BELL),
            Passive.effect("Borrowed Time", "Permanent Haste II.", PotionEffectType.HASTE, 1),
            ab("Time Needle", "Fire a needle of frozen time that pierces everything in its path.", BEAM, 7, 5, 1.2, 26, 0, SLOW),
            ab("Backtrack", "Snap back to where you were 3 seconds ago, restoring the health you had then and damaging enemies you leave behind.", REWIND, 18, 5, 3.5, 0, 60, SLOW),
            ult("Frozen Hour", "Stop time in a large area. Enemies inside are frozen in place and torn apart by the stillness.", PRISON, 85, 1.6, 8, 20, 80, ROOT),
            // 1.29.0
            ab("Countdown", "Start a countdown on the enemy you look at. Every second the clock strikes them and everyone beside them, slowing them.", HEX, 8, 1.6, 2, 26, 100, SLOW),
            ab("Stasis Trap", "Hide a frozen second where you look. When an enemy comes close, time snaps shut on everyone nearby and roots them.", TRAP, 8, 6, 4, 22, 300, ROOT),
            ab("Hands of the Clock", "Fire a fan of six clock hands. Each one cuts the first enemy it reaches and slows them.", VOLLEY, 7, 2, 0.8, 24, 6, SLOW),
            ult("The Last Second", "Fold time into a vortex where you look. It drags everyone in and ages them with every pulse, then collapses.", SINGULARITY, 85, 1.8, 7, 24, 100, SLOW),
            ult("Domino Effect", "Freeze one moment and let it fall: a bolt of frozen time jumps between up to eight enemies, striking each one and rooting them.", CHAIN, 75, 5, 9, 28, 8, ROOT)),

    GRAVITON("Graviton", "Gravity", EPIC, Material.ANVIL, "⊗", "crushed under their own weight",
            "The one force nothing escapes. Graviton pulls, crushes and devours.",
            Theme.of(0xA45CFF, 0x1C1C3C, 0xE0C3FF, Material.CRYING_OBSIDIAN, Material.PURPLE_STAINED_GLASS, "⊗⊕⊙",
                    Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, Sound.BLOCK_ANVIL_LAND),
            Passive.special("Weightless", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("Crater Drop", "Leap into the air and come down with your weight multiplied, crushing the ground where you look and dragging everyone around into the crater.", LEAP, 11, 6, 5.5, 16, 0, PULL),
            ab("Gravity Snare", "Plant a well of gravity where you look. It waits for 15 seconds, and when an enemy steps close it collapses, crushing everyone nearby and pulling them into the middle.", TRAP, 13, 7, 4, 22, 300, SLOW),
            ult("Collapsar", "Create a black hole that devours everything around it before exploding.", SINGULARITY, 80, 1.8, 7.5, 22, 100, SLOW),
            // 1.29.0
            ab("Attraction", "Lock onto the enemy you look at and pull them to your feet with crushing gravity.", HOOK, 7, 5, 1.2, 22, 0, SLOW),
            ab("Implosion", "Crush gravity inward around you, slamming every enemy nearby toward you.", NOVA, 7, 5, 5.5, 0, 0, PULL),
            ab("Dark Matter", "Throw a sphere of dark matter that implodes on impact, crushing everyone around it.", ORB, 7, 6, 3, 26, 1, SLOW),
            ult("Falling Moon", "Pull a moon out of orbit. Its shadow spreads over the spot you look at, then it crashes down and crushes everything below.", METEOR, 80, 8, 8, 32, 40, SLOW),
            ult("Gravity Prison", "Multiply gravity across a wide area. Enemies inside are pinned to the ground and crushed every half second.", PRISON, 80, 1.8, 7, 22, 80, SLOW)),

    GEODE("Geode", "Crystal", RARE, Material.AMETHYST_CLUSTER, "❖", "crystallized",
            "Beauty sharp enough to kill. Geode grows spikes, cages and razor shards.",
            Theme.of(0xE58CFF, 0x7B3FD1, 0xFFE6FF, Material.AMETHYST_BLOCK, Material.PINK_STAINED_GLASS, "❖◆◇",
                    Sound.BLOCK_AMETHYST_CLUSTER_PLACE, Sound.BLOCK_AMETHYST_CLUSTER_BREAK),
            Passive.effect("Crystalline", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Shard Trail", "Crystal spikes burst from the ground in a line.", ERUPTION, 11, 6, 1.8, 15, 1, SLOW),
            ab("Prism Wall", "Grow a wall of living crystal in front of you for 6 seconds. Enemies who touch it are cut and thrown back, and arrows bounce off it.", WALL, 13, 4.5, 4, 4, 120, WEAKNESS),
            ult("Amethyst Tomb", "Encase an area in living crystal, trapping and grinding down enemies inside.", PRISON, 70, 1.7, 6, 20, 80, ROOT),
            // 1.29.0
            ab("Crystal Shards", "Fire a fan of six razor-sharp shards. Each one cuts the first enemy it reaches and slows them.", VOLLEY, 6, 2, 0.8, 22, 6, SLOW),
            ab("Crystal Shell", "Encase yourself in a shell of crystal. While it holds you take less damage, and enemies who touch it are cut, weakened and thrown back.", BARRIER, 9, 4, 2.5, 0, 100, WEAKNESS),
            ab("Crystal Bloom", "Plant a crystal seed where you look. When an enemy comes close it blooms into spikes and drags everyone nearby in.", TRAP, 8, 6, 4, 22, 300, SLOW),
            ult("Crystal Comet", "Call a giant crystal down on the spot you look at. Its shadow grows on the ground, then it shatters on impact.", METEOR, 65, 8, 7.5, 30, 40, SLOW),
            ult("Amethyst Spire", "Grow a singing crystal spire where you look. For 6 seconds it shoots shards at the three closest enemies every half second.", TOTEM, 70, 3, 10, 22, 120, WEAKNESS)),

    GRIMOIRE("Grimoire", "Arcane", EPIC, Material.ENCHANTED_BOOK, "ᚨ", "unwritten",
            "The raw language of magic, bound in one book. Grimoire writes runes into reality and detonates them.",
            Theme.of(0x8F5CFF, 0x00BFFF, 0xFF8CFF, Material.LAPIS_BLOCK, Material.BLUE_STAINED_GLASS, "ᚠᚢᚦᚨᚱᚲᚷᚹ",
                    Sound.ENTITY_ILLUSIONER_CAST_SPELL, Sound.BLOCK_ENCHANTMENT_TABLE_USE),
            Passive.special("Quickcast", "All your cooldowns are 15% shorter.", Passive.Special.COOLDOWN_REDUCTION),
            ab("Rune Darts", "Fire three homing arcane missiles in quick succession.", ORB, 8, 3, 2.5, 28, 3, GLOW),
            ab("Binding Glyph", "Seal enemies with a rune that detonates and silences them.", MARK, 13, 7, 0, 20, 30, SILENCE),
            ult("Final Chapter", "Inscribe a vast ritual circle that bombards everything inside it.", CATACLYSM, 85, 3.5, 9, 0, 80, WEAKNESS),
            // 1.29.0
            ab("Chain Lightning", "Cast a bolt of arcane lightning that jumps between four enemies, weakening each one.", CHAIN, 8, 5, 7, 22, 4, WEAKNESS),
            ab("Rune Trap", "Write a rune on the ground where you look. When an enemy comes close it detonates, dragging everyone nearby in and silencing them.", TRAP, 8, 6, 4, 22, 300, SILENCE),
            ab("Blink Spell", "Read a page of teleportation and appear where you look in a flash of arcane light that reveals everyone around you.", BLINK, 6, 5, 3, 20, 0, GLOW),
            ult("Arcane Torrent", "Unleash a torrent of raw magic from the open book for 4 seconds. The ray follows your aim and burns through everything in its path.", RAY, 80, 1.4, 2.4, 34, 80, WEAKNESS),
            ult("Living Tome", "Set the book itself floating where you look. For 6 seconds it fires spells at the three closest enemies every half second.", TOTEM, 75, 3, 10, 22, 120, GLOW)),

    ASHBORN("Ashborn", "Phoenix", LEGENDARY, Material.FIRE_CHARGE, "❂", "reduced to ashes",
            "The firebird that cannot die. Ashborn dives from the sky and rises again from its own ashes.",
            Theme.of(0xFF7B00, 0xFFD000, 0xFF2E00, Material.SHROOMLIGHT, Material.ORANGE_STAINED_GLASS, "❂✹✦",
                    Sound.ENTITY_ENDER_DRAGON_FLAP, Sound.ITEM_FIRECHARGE_USE),
            Passive.special("From the Ashes", "Once every 5 minutes, survive a killing blow and rise from the ashes.", Passive.Special.REBIRTH),
            ab("Cinder Flight", "Dash forward on wings of flame, burning everything you pass.", DASH, 7, 5, 2.5, 10, 0, BURN),
            ab("Pyre Dive", "Spread your wings, soar into the sky and dive onto the spot you are looking at in a blast of fire.", LEAP, 11, 6, 4, 18, 0, BURN),
            ult("Ashen Sky", "Soar above a burning sigil and rain phoenix fire across the area.", CATACLYSM, 85, 3.5, 9, 0, 80, BURN),
            // 1.29.0
            ab("Flame Feathers", "Beat your wings and fire a fan of six burning feathers. Each one sets the first enemy it reaches on fire.", VOLLEY, 7, 2, 0.8, 24, 6, BURN),
            ab("Ember Wreath", "Wrap yourself in a ring of phoenix fire for a few seconds that burns every enemy near you.", AURA, 8, 1.6, 3.5, 0, 60, BURN),
            ab("Phoenix Cry", "Let out the phoenix's cry: a cone of fire blasts everyone in front of you.", CONE, 7, 5, 4, 8, 0, BURN),
            ult("Phoenix Fall", "Become a falling sun. A burning shadow grows on the spot you look at, then the phoenix crashes down in a blast of fire.", METEOR, 80, 8, 8, 32, 40, BURN),
            ult("Firebird Form", "Burst into flame and rise again. A wave of phoenix fire blasts out around you, then for 10 seconds you move and strike faster and harder and shrug off blows.", FRENZY, 75, 5, 6, 0, 200, BURN)),

    // ======================== 1.16.0 ========================
    // Odinson (Mythic, a force out of myth like Pandora and Aeon) and Tengu (Legendary). Tengu brought the Cone and
    // Tornado ability types.

    ODINSON("Odinson", "Thor", MYTHIC, Material.HEAVY_CORE, "ᚦ", "hammered into the ground",
            "The son of Odin, thunderer of Asgard. His hammer flies out and always comes back, his leaps split the earth, and his storms rain hammers from the sky.",
            Theme.of(0x7EC8FF, 0x1D2A4D, 0xFFF07A, Material.IRON_BLOCK, Material.LIGHT_BLUE_STAINED_GLASS, "ᚦᚢᚱᛏ",
                    Sound.ITEM_TRIDENT_THUNDER, Sound.ENTITY_LIGHTNING_BOLT_IMPACT),
            Passive.effects("Odin's Blood", "Thunder runs in your blood: permanent Strength I and Speed I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.STRENGTH, 0),
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Thunder Throw", "Hurl Mjölnir where you look. It smashes through every enemy on its way out, then flies back to your hand and smashes them again, throwing them into the air.", BOOMERANG, 8, 4.5, 2.5, 26, 0, KNOCKUP),
            ab("Bifrost Leap", "Leap high into the storm and come down where you look with the force of a thunderclap, striking everyone around you.", LEAP, 11, 6, 5.5, 20, 0, BLIND),
            ult("Ragnarök", "Call a storm of lightning-forged hammers down on the area you look at. For 4 seconds they slam into the ground, and every hammer hits everything near where it lands.", RAIN, 80, 3.5, 7, 30, 80, SLOW),
            // 1.29.0
            ab("Lightning Arc", "Call a bolt of lightning that leaps between five enemies, slowing each one.", CHAIN, 8, 5, 7, 24, 5, SLOW),
            ab("Mjölnir's Call", "Hurl the hammer's chain at the enemy you look at and yank them to your feet.", HOOK, 7, 5, 1.2, 22, 0, SLOW),
            ab("Thunderclap", "Clap your hands with the force of thunder, blinding and throwing back every enemy around you.", NOVA, 7, 5, 5, 0, 0, BLIND),
            ult("Thunderstorm", "A raging storm cloud rolls forward for 6 seconds, dragging enemies in and striking them with lightning every half second.", TORNADO, 75, 1.6, 4.5, 22, 120, BLIND),
            ult("Wrath of Odin", "Swing the hammer three times, sending three waves of thunder rolling through everyone in front of you.", WAVE, 70, 4, 4, 20, 3, KNOCKUP)),

    TENGU("Tengu", "Susanoo", LEGENDARY, Material.DIAMOND_SWORD, "⚔", "cut down by the storm",
            "The winged mountain spirit and master of the blade, who taught swordsmen in the heart of the storm. Tengu cuts with the wind and calls thunder down from its shrine.",
            Theme.of(0xA9B8FF, 0x1A1F3D, 0xE6F3FF, Material.CALCITE, Material.BLUE_STAINED_GLASS, "嵐雷風刀",
                    Sound.ENTITY_PLAYER_ATTACK_SWEEP, Sound.ITEM_TRIDENT_HIT),
            Passive.effect("Mountain Spirit", "Permanent Strength I.", PotionEffectType.STRENGTH, 0),
            ab("Wing Slash", "Swing the storm sword in a wide arc: a cone of cutting wind slashes everyone in front of you.", CONE, 8, 5, 4, 8, 0, WEAKNESS),
            ab("Feather Fan", "Raise a cyclone that rolls forward along the ground for 4 seconds. It drags enemies in and batters them every half second.", TORNADO, 12, 1.5, 3.5, 18, 80, SLOW),
            ult("Storm Torii", "Raise a storm shrine where you look. For 6 seconds it calls lightning down on the three closest enemies every half second.", TOTEM, 75, 3, 11, 26, 120, SLOW),
            // 1.29.0
            ab("Flash Cut", "Draw and cut in one motion, dashing through everything in your path and weakening it.", DASH, 6, 5, 2.5, 11, 0, WEAKNESS),
            ab("Spinning Fan", "Throw your war fan. It cuts through every enemy on its way out, then whirls back to your hand and cuts them again.", BOOMERANG, 7, 4, 2.2, 18, 0, SLOW),
            ab("Mountain Descent", "Leap into the storm and come down on the spot you look at with a cut of wind that blinds everyone around you.", LEAP, 8, 6, 4.5, 18, 0, BLIND),
            ult("Blade Dance", "Dance with the storm sword for 6 seconds: whirling blades of wind circle you and cut every enemy near you.", AURA, 70, 2, 5, 0, 120, WEAKNESS),
            ult("Storm Domain", "Claim the ground around you as your domain. It follows you, and storm winds cut every enemy inside every half second.", FIELD, 70, 2, 8, 0, 160, SLOW)),

    // ======================== 1.32.0 ========================
    // Ten new powers, two of every rarity from Common to Mythic. Like every power they have 5 abilities and 3 ultimates
    // to choose from, none of them sharing a type. Their old name is their name: they never had another one.

    BRAMBLE("Bramble", "Bramble", COMMON, Material.SWEET_BERRIES, "❦", "overgrown",
            "The wild that takes everything back. Bramble binds its prey in roots and thorns, and the sun heals it while the forest fights for it.",
            Theme.of(0x5DBB63, 0x2E4A1E, 0xE57373, Material.MOSS_BLOCK, Material.GREEN_STAINED_GLASS, "❦✿❀✾",
                    Sound.BLOCK_CHORUS_FLOWER_GROW, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH),
            Passive.special("Sunleaf", "Heals you half a heart every 2 seconds while you stand in sunlight.", Passive.Special.PHOTOSYNTHESIS),
            ab("Rootbreaker", "Roots burst out of the ground in a line in front of you, piercing everyone they reach.", ERUPTION, 9, 6, 1.8, 15, 1, ROOT),
            ab("Vine Lash", "Whip a thorned vine at the enemy you look at and drag them through the brambles to your feet.", HOOK, 7, 5, 1.2, 20, 0, SLOW),
            ult("Overgrowth", "The wild swallows the spot you look at. Roots burst up and hold every enemy inside while thorns grind them down.", PRISON, 75, 1.8, 7, 22, 80, ROOT),
            ab("Thorn Volley", "Fling a fan of six barbed thorns. Each one sticks in the first enemy it reaches and slows them.", VOLLEY, 6, 2, 0.8, 22, 6, SLOW),
            ab("Snaretrap", "Hide a bramble snare where you look. When an enemy comes close it snaps shut, dragging everyone nearby in and holding them in place.", TRAP, 8, 6, 4, 22, 300, ROOT),
            ab("Vine Swing", "Swing on a vine to the spot you look at and crash down in a burst of thorns that slows everyone around you.", LEAP, 8, 6, 4.5, 18, 0, SLOW),
            ult("Elder Tree", "Raise an ancient tree where you look. For 6 seconds its branches lash the three closest enemies every half second.", TOTEM, 70, 3, 10, 22, 120, WEAKNESS),
            ult("Wildwood", "The forest grows wherever you walk. For 8 seconds stinging thorns burst out of the ground around you and cut every enemy inside every half second.", FIELD, 70, 2, 8, 0, 160, POISON)),

    TORRENT("Torrent", "Torrent", COMMON, Material.HEART_OF_THE_SEA, "♒", "swept away",
            "The flood that answers to no shore. Torrent hits like a breaking wave, drags its enemies into the deep and moves like water itself.",
            Theme.of(0x1E88E5, 0x0D2B4E, 0xB3E5FC, Material.PRISMARINE, Material.LIGHT_BLUE_STAINED_GLASS, "≈∿♒◌",
                    Sound.ITEM_TRIDENT_RIPTIDE_1, Sound.ENTITY_PLAYER_SPLASH),
            Passive.effects("Tideborn", "Permanent Speed I, Water Breathing and Dolphin's Grace.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 0),
                    new Passive.Buff(PotionEffectType.WATER_BREATHING, 0),
                    new Passive.Buff(PotionEffectType.DOLPHINS_GRACE, 0)),
            ab("Hydro Jet", "Blast a high-pressure jet of water that pierces every enemy in its path.", BEAM, 7, 5, 1.2, 28, 0, SLOW),
            ab("Crashing Wave", "Send a towering wave rolling forward that crashes over everyone in its path and throws them off their feet.", WAVE, 8, 5, 3.5, 18, 1, KNOCKUP),
            ult("Maelstrom", "Open a roaring whirlpool where you look. It drags every enemy in, batters them with every pulse and collapses in a burst of foam.", SINGULARITY, 75, 1.8, 7, 24, 100, NAUSEA),
            ab("Bubble Barrage", "Launch three bubbles of trapped sea that chase down enemies and burst, floating everyone around them into the air.", ORB, 8, 3, 3, 26, 3, LEVITATE),
            ab("Riptide", "Ride a rushing current forward, smashing through everyone in your way and blinding them with spray.", DASH, 6, 5, 2.5, 11, 0, BLIND),
            ab("Undertow", "A ring of crashing water bursts out around you and drags every enemy toward you.", NOVA, 7, 5, 5, 0, 0, PULL),
            ult("Monsoon", "Darken the sky over the spot you look at. For 4 seconds a pounding monsoon falls, and every drop hits like a hammer.", RAIN, 75, 3, 8, 30, 80, WEAKNESS),
            ult("Waterspout", "Raise a towering waterspout that rolls forward for 6 seconds, sucking enemies in and lifting them every half second.", TORNADO, 70, 1.6, 4.5, 24, 120, LEVITATE)),

    MIASMA("Miasma", "Miasma", RARE, Material.POISONOUS_POTATO, "☣", "rotted away",
            "The breath of the plague. Miasma poisons the air, curses its prey with sickness and walks unharmed through its own clouds.",
            Theme.of(0xA4D233, 0x33402A, 0xE6FF5C, Material.SLIME_BLOCK, Material.LIME_STAINED_GLASS, "☣◍❉☠",
                    Sound.ENTITY_PUFFER_FISH_BLOW_UP, Sound.ENTITY_SLIME_SQUISH),
            Passive.effects("Plaguebearer", "You are immune to poison, and permanent Speed I.", Passive.Special.POISON_IMMUNE,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Plague Darts", "Spit a fan of five toxic darts. Each one hits the first enemy it reaches.", VOLLEY, 6, 2, 0.7, 22, 5, POISON),
            ab("Gas Bomb", "Lob a flask of green gas that bursts on impact, choking everyone around it.", ORB, 7, 6, 3.5, 26, 1, POISON),
            ult("Pandemic", "Infect up to five enemies in front of you. Every second the sickness eats at them and spreads to everyone standing beside them.", HEX, 75, 1.8, 2.5, 24, 120, POISON),
            ab("Choking Cloud", "Release a cloud of choking gas where you look. Everyone standing in it gags and loses health every half second.", FIELD, 9, 1.5, 4, 22, 100, NAUSEA),
            ab("Rot Tendril", "Latch a rotting tendril onto the enemy you look at. It withers them every half second, and if they run it drags them back.", TETHER, 8, 1.6, 3, 18, 60, WITHER),
            ab("Fume Dash", "Burst forward in a cloud of sickly fumes, blinding everyone you pass.", DASH, 6, 5, 2.5, 11, 0, BLIND),
            ult("Pestilence", "Open a swirling pit of plague where you look. It drags enemies in, rots them with every pulse and collapses in a cloud of spores.", SINGULARITY, 75, 1.8, 6.5, 24, 100, WITHER),
            ult("Rotting Shroud", "Become the plague. For 6 seconds a swirling miasma surrounds you and poisons every enemy near you every half second.", AURA, 70, 2, 5, 0, 120, POISON)),

    VOLT("Volt", "Volt", RARE, Material.LIGHTNING_ROD, "☇", "fried",
            "Raw current in a human shape. Volt moves at the speed of a spark, chains shocks through crowds and overloads everything it touches.",
            Theme.of(0x00E5FF, 0x0A1A3F, 0xFFFF8D, Material.COPPER_BLOCK, Material.CYAN_STAINED_GLASS, "☇⌁ϟ⚡",
                    Sound.BLOCK_BEACON_POWER_SELECT, Sound.ENTITY_LIGHTNING_BOLT_IMPACT),
            Passive.effects("Live Wire", "Current runs through you: permanent Speed I and Haste I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 0),
                    new Passive.Buff(PotionEffectType.HASTE, 0)),
            ab("Arc Bolt", "Fire a bolt of electricity that arcs between four enemies, shocking each one.", CHAIN, 8, 5, 7, 22, 4, SLOW),
            ab("Spark Step", "Become a spark and zap to the spot you look at, shocking everyone around where you arrive.", BLINK, 6, 5, 3, 18, 0, BLIND),
            ult("Tesla Tower", "Raise a crackling tesla coil where you look. For 6 seconds it zaps the three closest enemies every half second.", TOTEM, 70, 3, 10, 22, 120, SLOW),
            ab("Static Shell", "Charge your body with static. While it holds you take less damage, and enemies who touch you are shocked, weakened and thrown back.", BARRIER, 9, 4, 2.5, 0, 100, WEAKNESS),
            ab("Railgun", "Fire a blinding rail of plasma that pierces every enemy in a long line and lights them up.", BEAM, 8, 5, 1.0, 40, 0, GLOW),
            ab("Overload", "Release all your charge at once in a shockwave that throws every enemy around you into the air.", NOVA, 7, 5, 5, 0, 0, KNOCKUP),
            ult("Supercharge", "Overcharge your body. Lightning bursts out around you, then for 10 seconds you move and strike with the speed of a current and shrug off blows.", FRENZY, 70, 5, 5, 0, 200, BLIND),
            ult("Overcurrent", "Pour a stream of lightning from your hands for 4 seconds. It follows your aim and fries everything in its path.", RAY, 75, 1.4, 2.4, 30, 80, SLOW)),

    ECHO("Echo", "Echo", EPIC, Material.SCULK_SHRIEKER, "♫", "deafened",
            "The scream from the deep dark. Echo hunts by sound, smothers its prey in darkness and tears them apart with sonic booms.",
            Theme.of(0x139B9E, 0x020D10, 0xD8F7F2, Material.SCULK, Material.BLACK_STAINED_GLASS, "♫♪◌◎",
                    Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, Sound.ENTITY_WARDEN_SONIC_BOOM),
            Passive.effects("Sculk Sight", "You see in the dark and move like an echo: permanent Night Vision and Speed I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.NIGHT_VISION, 0),
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Sonic Boom", "Charge a sonic boom and release it in a line. It tears through every enemy in its path.", BEAM, 8, 5, 1.5, 30, 0, DARKNESS),
            ab("Shriek", "Let out a deafening shriek. A cone of sound blasts everyone in front of you and silences their powers.", CONE, 8, 5, 4.5, 9, 0, SILENCE),
            ult("Resonance", "The deep dark awakens. Sonic shockwaves erupt all across a huge area, then it ends in one booming blast.", CATACLYSM, 80, 3, 9, 0, 80, DARKNESS),
            ab("Sculk Snare", "Plant a sculk sensor where you look. When an enemy comes close it shrieks, dragging everyone nearby in and slowing them.", TRAP, 8, 6, 4, 22, 300, SLOW),
            ab("Echo Step", "Dash through the dark as a ripple of sound, leaving everyone you pass dizzy.", DASH, 6, 5, 2.5, 11, 0, NAUSEA),
            ab("Sonic Pulse", "A pulse of sound bursts out around you, throwing every enemy back and blinding them.", NOVA, 7, 5, 5, 0, 0, BLIND),
            ult("Warden's Fist", "Bring the fist of the warden down on the spot you look at. Its shadow spreads, then the deep dark crashes down and throws everything into the air.", METEOR, 75, 8, 8, 32, 40, KNOCKUP),
            ult("The Deep Dark", "Drag the deep dark up around you. It follows you, and for 8 seconds every enemy near you is smothered in darkness and torn by sound every half second.", FIELD, 70, 2, 8, 0, 160, DARKNESS)),

    ALCHEMIST("Alchemist", "Alchemist", EPIC, Material.BREWING_STAND, "⚗", "dissolved",
            "Every bottle is a weapon. The Alchemist hurls acid, brews curses and drinks elixirs that turn any fight around.",
            Theme.of(0xE040FB, 0x1B1035, 0x76FF03, Material.CAULDRON, Material.MAGENTA_STAINED_GLASS, "⚗☿♁☉",
                    Sound.BLOCK_BREWING_STAND_BREW, Sound.ENTITY_SPLASH_POTION_BREAK),
            Passive.effects("Philosopher's Draught", "You drink your own elixirs: permanent Speed I and Fire Resistance.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 0),
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0)),
            ab("Acid Flask", "Hurl a flask of acid that shatters on impact, eating through everyone around it.", ORB, 7, 6, 3.5, 26, 1, WEAKNESS),
            ab("Quicksilver", "Drink a draught of quicksilver and flash to the spot you look at, splashing everyone around where you land.", BLINK, 7, 5, 3, 18, 0, SLOW),
            ult("Grand Transmutation", "Turn the ground where you look into molten gold. Every enemy inside is stuck fast and slowly transmuted.", PRISON, 75, 1.8, 7, 22, 80, ROOT),
            ab("Brew of Woe", "Splash a curse on the enemy you look at. Every second a random potion of misery strikes them and everyone beside them.", HEX, 8, 1.6, 2, 24, 100, RANDOM),
            ab("Volatile Mix", "Splash up to five enemies in front of you with an unstable brew. A moment later it explodes on each of them and sets them alight.", MARK, 8, 6, 0, 20, 30, BURN),
            ab("Bounding Draught", "Gulp a draught of liftweed and bound to the spot you look at, splashing everyone where you land up into the air.", LEAP, 8, 6, 4, 18, 0, LEVITATE),
            ult("Philosopher's Stone", "Drink the elixir of life. Golden light bursts out around you, then for 10 seconds you are faster, stronger and tougher.", FRENZY, 70, 5, 5, 0, 200, GLOW),
            ult("Potion Storm", "Throw a hundred potions into the sky over the spot you look at. For 4 seconds they rain down and shatter with random curses.", RAIN, 75, 3, 8, 30, 80, RANDOM)),

    DRAKON("Drakon", "Drakon", LEGENDARY, Material.DRAGON_HEAD, "⧫", "scorched",
            "The last dragon of the End. Drakon breathes searing violet flame, beats the air with vast wings and falls on its prey from the clouds.",
            Theme.of(0x9C27B0, 0x120016, 0xFF4FD8, Material.PURPUR_BLOCK, Material.PURPLE_STAINED_GLASS, "⧫◆◇⬥",
                    Sound.ENTITY_ENDER_DRAGON_GROWL, Sound.ENTITY_ENDER_DRAGON_SHOOT),
            Passive.effects("Dragonhide", "Dragon scales cover you: permanent Fire Resistance and Resistance I, and you never take fall damage.",
                    Passive.Special.NO_FALL,
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0),
                    new Passive.Buff(PotionEffectType.RESISTANCE, 0)),
            ab("Dragon's Breath", "Breathe a blast of violet dragonfire. Everyone in the cone in front of you is scorched and set ablaze.", CONE, 7, 5, 4.5, 9, 0, BURN),
            ab("Wingbeat", "Beat your vast wings and send a gale rolling forward that throws everyone it hits into the air.", WAVE, 8, 5, 4, 18, 1, KNOCKUP),
            ult("End's Fury", "Pour a torrent of dragonfire from your jaws for 4 seconds. It follows your aim and melts through everything in its path.", RAY, 80, 1.4, 2.5, 34, 80, BURN),
            ab("Dragon Dive", "Spread your wings, soar into the sky and crash down on the spot you look at, leaving everyone around you weakened.", LEAP, 8, 6, 5, 20, 0, WEAKNESS),
            ab("Ender Fireball", "Spit a fireball of the End that bursts into a cloud of withering dragon's breath.", ORB, 7, 6, 3.5, 30, 1, WITHER),
            ab("Lingering Breath", "Leave a cloud of dragon's breath where you look. Everyone standing in it burns every half second.", FIELD, 9, 1.5, 4, 22, 100, BURN),
            ult("Dragonstrike", "Call a falling star of dragonfire out of the clouds. Its shadow grows on the spot you look at, then it crashes down and sets everything around it ablaze.", METEOR, 80, 8, 8, 34, 40, BURN),
            ult("Wing Tempest", "Beat a cyclone into being with your wings. It roams forward for 6 seconds, sucking enemies in and lifting them every half second.", TORNADO, 75, 1.6, 4.5, 24, 120, LEVITATE)),

    REAPER("Reaper", "Reaper", LEGENDARY, Material.NETHERITE_HOE, "☠", "reaped",
            "Death walks the battlefield with a scythe in hand. The Reaper harvests souls, marks the doomed and grows stronger with every life it takes.",
            Theme.of(0xCFD8DC, 0x0B0B10, 0x4DD0E1, Material.SOUL_SOIL, Material.BLACK_STAINED_GLASS, "☠✝⚰☾",
                    Sound.ENTITY_VEX_CHARGE, Sound.ENTITY_PHANTOM_BITE),
            Passive.effects("Soul Harvest", "Every soul you reap heals you for 2❤, and death keeps you light on your feet: permanent Speed I.",
                    Passive.Special.HEAL_ON_KILL,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Soul Scythe", "Hurl your scythe. It reaps every enemy on its way out, then spins back to your hand and reaps them again.", BOOMERANG, 8, 4.5, 2.5, 20, 0, WITHER),
            ab("Reaping Sweep", "Sweep your scythe in a wide arc. Everyone in front of you is cut down.", CONE, 7, 5, 4.5, 8, 0, SLOW),
            ult("Graveyard", "Raise a graveyard where you look. Skeletal hands burst out of the ground and hold every enemy inside while the grave drains them.", PRISON, 75, 1.8, 7, 22, 80, ROOT),
            ab("Death Mark", "Mark up to five enemies in front of you for death. A moment later ghostly scythes cut each of them down and silence their powers.", MARK, 8, 6, 0, 24, 30, SILENCE),
            ab("Soul Chain", "Chain your soul to the enemy you look at. It drains them every half second and heals you, and if they run it drags them back.", TETHER, 8, 1.6, 3, 18, 60, LIFESTEAL),
            ab("Grim Exchange", "Trade places with the enemy you look at. Death touches them on the way, and everyone near where you land is weakened.", SWAP, 7, 5, 3, 24, 0, WEAKNESS),
            ult("Soul Vortex", "Tear open a vortex of lost souls where you look. It drags every enemy in, rips at their souls with every pulse, then collapses.", SINGULARITY, 80, 1.8, 7, 24, 100, WITHER),
            ult("Doom", "Pronounce doom on up to five enemies in front of you. Every second death claws at them and at everyone standing beside them.", HEX, 75, 1.8, 2.5, 24, 120, DARKNESS)),

    FENRIR("Fenrir", "Fenrir", MYTHIC, Material.BONE, "ᚠ", "devoured",
            "The great wolf whose jaws will swallow the sun. Fenrir broke every chain the gods forged, and now it hunts: fast as the north wind, with a howl that breaks the will of its prey.",
            Theme.of(0x9EA7B8, 0x141821, 0xFF3030, Material.BONE_BLOCK, Material.GRAY_STAINED_GLASS, "ᚠᛖᚾᚱᛁ",
                    Sound.ENTITY_RAVAGER_ROAR, Sound.ENTITY_WOLF_GROWL),
            Passive.effects("Alpha", "The hunt never ends: permanent Speed II and Strength I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 1),
                    new Passive.Buff(PotionEffectType.STRENGTH, 0)),
            ab("Pounce", "Pounce on the spot you look at like a wolf on its prey, slamming down on everyone around where you land.", LEAP, 7, 6, 4.5, 18, 0, SLOW),
            ab("Savage Bite", "Lunge at the enemy you look at, sink your fangs in and drag them to the ground at your feet.", HOOK, 7, 5, 1.2, 20, 0, WITHER),
            ult("Broken Chains", "Break every chain. A howl bursts out around you, then for 10 seconds you strike with the fury of the great wolf and shrug off blows.", FRENZY, 70, 6, 6, 0, 200, KNOCKUP),
            ab("Feral Rush", "Charge forward on all fours, tearing through everyone in your path and blinding them with flying snow.", DASH, 6, 5, 2.5, 12, 0, BLIND),
            ab("Howl", "Let out a terrifying howl. Every enemy around you is thrown back and their strength fails them.", NOVA, 7, 5, 5.5, 0, 0, WEAKNESS),
            ab("Hunter's Mark", "Mark up to five enemies in front of you as your prey. A moment later spectral fangs tear into each of them, and they glow through walls.", MARK, 8, 6, 0, 26, 30, GLOW),
            ult("Swallow the Sun", "Your jaws close around the sun. Its shadow falls on the spot you look at, then the darkness crashes down and tears everything apart.", METEOR, 80, 9, 8, 34, 40, DARKNESS),
            ult("Pack Hunt", "Unleash a pack of twelve spectral wolves in a wide fan. Each one tears into the first enemy it reaches and slows them.", VOLLEY, 75, 2, 1.0, 28, 12, SLOW)),

    DJINN("Djinn", "Djinn", MYTHIC, Material.GLASS_BOTTLE, "⚱", "wished away",
            "Bound to a lamp for a thousand years and free at last. The Djinn twists sand, smoke and wishes into weapons: it vanishes in a puff, curses with a word and grants itself power beyond measure.",
            Theme.of(0xFFC94D, 0x3A0F5C, 0x2EF2E2, Material.CUT_SANDSTONE, Material.YELLOW_STAINED_GLASS, "⚱✶✷❈",
                    Sound.ENTITY_BREEZE_WIND_BURST, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE),
            Passive.effects("Wishmaster", "Every wish comes faster: all your cooldowns are 15% shorter, and permanent Speed I.",
                    Passive.Special.COOLDOWN_REDUCTION,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Puff of Smoke", "Vanish in a puff of violet smoke and appear where you look, hitting everyone around the spot you arrive.", BLINK, 6, 5, 3.5, 22, 0, BLIND),
            ab("Twist of Fate", "Trade places with the enemy you look at, as if by a wish. Everyone near where you land is hit too.", SWAP, 7, 5, 3.5, 26, 0, NAUSEA),
            ult("Sandstorm", "Summon a roaring sandstorm that rolls forward for 6 seconds, dragging enemies in and scouring them every half second.", TORNADO, 75, 1.6, 4.5, 24, 120, BLIND),
            ab("Wish Orbs", "Release three glowing wish orbs that chase down enemies and burst with a random curse.", ORB, 8, 3, 3, 28, 3, RANDOM),
            ab("Desert Fangs", "Spikes of hardened sand burst out of the ground in three lines in front of you, slowing everyone they hit.", ERUPTION, 9, 6, 1.6, 15, 3, SLOW),
            ab("Mirage", "Leave a shimmering copy of yourself behind and turn invisible. It walks on and bursts in a storm of sand when an enemy reaches it.", DECOY, 9, 5.5, 3.5, 10, 40, WEAKNESS),
            ult("A Thousand Nights", "Turn day into the night of a thousand tales. Starlight and sand strike all across a huge area, each with a random curse, then it ends in one great blast.", CATACLYSM, 85, 3.5, 9, 0, 90, RANDOM),
            ult("Mirage Realm", "Bend the world around you into a mirage. It follows you, and for 8 seconds every enemy near you is lost in illusions and cut by sand every half second.", FIELD, 70, 2, 8, 0, 160, NAUSEA)),

    // ======================== 1.40.0 ========================
    // Twenty new powers, five each for Common, Rare, Epic and Legendary (Mythic had the most, and Eclipse went back to
    // VoidBorn). Players don't choose abilities anymore (choices.enabled is off since 1.34.0), so each of these has just
    // the three it uses: two abilities and an ultimate, of three different types. None of them promises a potion effect
    // (abilities give none since 1.35.0). Their old name is their name.

    // ---- Common
    SPORE("Spore", "Spore", COMMON, Material.RED_MUSHROOM, "⁂", "choked by spores",
            "The patient rot beneath the forest floor. Spore bursts giant mushrooms out of the ground under its enemies, lobs puffballs that explode in clouds of spores and spreads a living carpet of fungus wherever it walks.",
            Theme.of(0xD84343, 0x3E2A1F, 0xF5E6C8, Material.MUSHROOM_STEM, Material.RED_STAINED_GLASS, "⁂∴∵⁘",
                    Sound.BLOCK_FUNGUS_PLACE, Sound.BLOCK_FUNGUS_BREAK),
            Passive.effects("Sporeborn", "Half of you is fungus: you are immune to poison, and permanent Regeneration I.",
                    Passive.Special.POISON_IMMUNE,
                    new Passive.Buff(PotionEffectType.REGENERATION, 0)),
            ab("Puffball", "Lob a giant puffball that bursts on impact in a cloud of spores, hurting everyone around it.", ORB, 7, 6, 3.5, 26, 1, NONE),
            ab("Mushroom Ring", "Giant mushrooms burst out of the ground in three lines in front of you and throw everyone they hit into the air.", ERUPTION, 9, 6, 1.6, 15, 3, KNOCKUP),
            ult("Fungal Bloom", "Spores take root wherever you walk. For 8 seconds a carpet of fungus follows you, and every half second it feeds on every enemy inside and heals you.", FIELD, 70, 2, 8, 0, 160, LIFESTEAL)),

    HIVE("Hive", "Hive", COMMON, Material.HONEYCOMB, "⬡", "stung by the swarm",
            "A thousand wings, one will. Hive commands the swarm: angry bees that never miss, sticky honey that drags its enemies in, and a queen who never fights alone.",
            Theme.of(0xFFC107, 0x2B1B00, 0xFFF59D, Material.HONEY_BLOCK, Material.YELLOW_STAINED_GLASS, "⬡⬢✲❋",
                    Sound.ENTITY_BEE_LOOP_AGGRESSIVE, Sound.ENTITY_BEE_STING),
            Passive.special("Sun-Warmed", "Heals you half a heart every 2 seconds while you stand in sunlight.", Passive.Special.PHOTOSYNTHESIS),
            ab("Bee Swarm", "Release a fan of six angry bees. Each one stings the first enemy it reaches.", VOLLEY, 6, 2, 0.8, 22, 6, NONE),
            ab("Honey Trap", "Drip a pool of sticky honey where you look. When an enemy comes close it splashes up and drags everyone nearby into it.", TRAP, 8, 6, 4, 22, 300, NONE),
            ult("Queen's Wrath", "The whole hive answers its queen. For 6 seconds a roaring swarm circles you and stings every enemy near you every half second.", AURA, 70, 2, 5, 0, 120, NONE)),

    FORGE("Forge", "Forge", COMMON, Material.SMITHING_TABLE, "⚒", "hammered flat",
            "Fire, iron and a heavy hand. Forge drops anvils out of the sky, sprays molten sparks with every swing of its hammer and pours white-hot metal over anyone foolish enough to stand at the anvil.",
            Theme.of(0xFF6D00, 0x37474F, 0xFFE082, Material.IRON_BLOCK, Material.ORANGE_STAINED_GLASS, "⚒⚙✠◆",
                    Sound.BLOCK_ANVIL_USE, Sound.BLOCK_ANVIL_LAND),
            Passive.effect("Tempered", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Anvil Drop", "An anvil falls out of the sky onto the spot you look at. A ring shows where it will land, then it crashes down and throws everyone into the air.", METEOR, 7, 6, 4, 30, 30, KNOCKUP),
            ab("Spark Shower", "Strike your hammer and spray a cone of molten sparks that sets everyone in front of you alight.", CONE, 7, 6, 4.5, 9, 0, BURN),
            ult("Molten Rain", "Tip a giant crucible over the spot you look at. For 4 seconds molten metal pours down and burns everything beneath it.", RAIN, 75, 3, 8, 30, 80, BURN)),

    REEF("Reef", "Reef", COMMON, Material.BRAIN_CORAL, "⚓", "dragged to the reef",
            "The living city under the waves. Reef grows walls of coral, sends glowing jellyfish after its prey and raises the reef itself to hold its enemies while the current grinds them down.",
            Theme.of(0xFF6F91, 0x004D61, 0x7FFFD4, Material.TUBE_CORAL_BLOCK, Material.CYAN_STAINED_GLASS, "⚓≋❋◌",
                    Sound.ENTITY_DOLPHIN_PLAY, Sound.ENTITY_GUARDIAN_ATTACK),
            Passive.effects("Saltblood", "Permanent Water Breathing and Dolphin's Grace.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.WATER_BREATHING, 0),
                    new Passive.Buff(PotionEffectType.DOLPHINS_GRACE, 0)),
            ab("Coral Wall", "Grow a wall of living coral in front of you for 5 seconds. Enemies who touch it are cut and thrown back, and arrows bounce off it.", WALL, 13, 4, 4, 4, 100, NONE),
            ab("Jellyfish", "Release three glowing jellyfish that drift after enemies and burst in a sting that lifts everyone around them into the air.", ORB, 8, 3, 3, 26, 3, LEVITATE),
            ult("Living Reef", "The reef rises around the spot you look at. Coral bursts up and holds every enemy inside while the current grinds them down.", PRISON, 75, 1.8, 7, 22, 80, NONE)),

    CROW("Crow", "Crow", COMMON, Material.INK_SAC, "ᛉ", "pecked apart",
            "An omen on black wings. Crow calls down the murder: a gale of black feathers, ravens that dive on whoever it marks, and a living storm of wings.",
            Theme.of(0x4A3F6B, 0x0B0B0F, 0xC9D1FF, Material.BLACK_WOOL, Material.BLACK_STAINED_GLASS, "ᛉᚺᛟ✧",
                    Sound.ENTITY_PHANTOM_FLAP, Sound.ENTITY_PHANTOM_BITE),
            Passive.special("Featherfall", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("Feather Storm", "Beat a gale of razor-sharp black feathers forward. It cuts everyone in its path and throws them off their feet.", WAVE, 8, 5, 3.5, 18, 1, KNOCKUP),
            ab("Raven's Mark", "Mark up to five enemies in front of you. A moment later a raven dives out of the sky onto each of them.", MARK, 7, 7, 0, 26, 30, NONE),
            ult("The Murder", "A murder of crows whirls into a living cyclone that rolls forward for 6 seconds, dragging enemies in and pecking at them every half second.", TORNADO, 70, 1.6, 4.5, 24, 120, NONE)),

    // ---- Rare
    LODESTONE("Lodestone", "Lodestone", RARE, Material.LODESTONE, "∩", "crushed together",
            "The pull at the heart of the earth. Lodestone drags its enemies in, flings them away and crushes them together like iron filings.",
            Theme.of(0xE53935, 0x263238, 0x42A5F5, Material.LODESTONE, Material.RED_STAINED_GLASS, "∩⊕⊖⇄",
                    Sound.BLOCK_LODESTONE_PLACE, Sound.ENTITY_IRON_GOLEM_ATTACK),
            Passive.effect("Iron Will", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Magnet Pull", "Lock onto the enemy you look at with a magnetic field and yank them to your feet.", HOOK, 7, 5, 1.2, 20, 0, NONE),
            ab("Repulse", "Reverse your field: a magnetic shockwave bursts out around you and throws every enemy into the air.", NOVA, 7, 5, 5, 0, 0, KNOCKUP),
            ult("Polarity", "Tear open a magnetic vortex where you look. It drags every enemy in, crushes them together with every pulse, then collapses.", SINGULARITY, 75, 1.8, 7, 24, 100, NONE)),

    PUPPETEER("Puppeteer", "Puppeteer", RARE, Material.STRING, "♟", "cut loose",
            "Every body has strings, if you know where to look. The Puppeteer ties its prey to its fingers, drags them where it wants and makes them dance.",
            Theme.of(0xC62828, 0x1A1020, 0xFFD54F, Material.RED_WOOL, Material.RED_STAINED_GLASS, "♟♞♜✣",
                    Sound.ITEM_LEAD_TIED, Sound.ITEM_LEAD_BREAK),
            Passive.effect("Stagecraft", "Permanent Speed I.", PotionEffectType.SPEED, 0),
            ab("Puppet String", "Tie a string to the enemy you look at. It cuts into them every half second, and if they run it drags them back.", TETHER, 8, 1.6, 3, 18, 60, NONE),
            ab("Marionette Swap", "Pull the strings and trade places with the enemy you look at. Everyone near where you land is cut by the strings.", SWAP, 7, 5, 3, 24, 0, NONE),
            ult("Grand Finale", "Tie strings to up to five enemies in front of you. Every second the strings cut into them and everyone standing beside them, and their powers are silenced.", HEX, 75, 1.8, 2.5, 24, 120, SILENCE)),

    SANDMAN("Sandman", "Sandman", RARE, Material.SAND, "☁", "put to sleep forever",
            "The keeper of dreams and nightmares. The Sandman blows golden dream sand into his enemies' eyes, slips through their dreams and sings the whole battlefield to sleep.",
            Theme.of(0xFFD180, 0x1A237E, 0xB39DDB, Material.SANDSTONE, Material.YELLOW_STAINED_GLASS, "☁✧☾⁂",
                    Sound.BLOCK_AMETHYST_BLOCK_RESONATE, Sound.BLOCK_SAND_BREAK),
            Passive.effect("Dreamwalker", "Permanent Night Vision.", PotionEffectType.NIGHT_VISION, 0),
            ab("Dream Dust", "Blow a cone of golden dream sand in front of you. Everyone in it is hurt and their powers fall asleep.", CONE, 8, 5, 4.5, 9, 0, SILENCE),
            ab("Drowsy Step", "Fade into a dream and wake up where you look, scattering sand on everyone around the spot you arrive.", BLINK, 6, 5, 3, 18, 0, NONE),
            ult("Lullaby", "Sing the world to sleep. A haze of dream sand spreads around you and follows you, and for 8 seconds it hurts every enemy inside every half second and silences their powers.", FIELD, 70, 2, 8, 0, 160, SILENCE)),

    WISP("Wisp", "Wisp", RARE, Material.SOUL_LANTERN, "☼", "led astray",
            "A light in the marsh that should not be followed. The Wisp sends flickering lights after its prey, leaves false lights shaped like itself behind and burns its enemies with ghost fire.",
            Theme.of(0x7CF7FF, 0x0B2A2F, 0xD4FF7A, Material.SEA_LANTERN, Material.LIGHT_BLUE_STAINED_GLASS, "☼✧∗◦",
                    Sound.ENTITY_ALLAY_ITEM_THROWN, Sound.ENTITY_ALLAY_HURT),
            Passive.special("Weightless", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("Wisp Lights", "Release three flickering lights that drift after enemies and burst when they reach them.", ORB, 8, 3, 3, 28, 3, NONE),
            ab("False Light", "Leave a false light shaped like you behind and slip away. It walks on and bursts when an enemy reaches it.", DECOY, 9, 5.5, 3.5, 10, 40, NONE),
            ult("Marsh Lantern", "Raise a lantern of ghost fire where you look. For 6 seconds it lashes the three closest enemies with spirit flame every half second and sets them alight.", TOTEM, 70, 3, 10, 22, 120, BURN)),

    OOZE("Ooze", "Ooze", RARE, Material.SLIME_BALL, "◒", "swallowed whole",
            "A hungry blob that bounces, spits and splits. Ooze flops onto its prey from above, spits sticky slime and splits into a dozen bouncing copies of itself.",
            Theme.of(0x76FF03, 0x1B3A0F, 0xE6FFB3, Material.LIME_CONCRETE, Material.LIME_STAINED_GLASS, "◒◓●○",
                    Sound.ENTITY_SLIME_JUMP, Sound.BLOCK_SLIME_BLOCK_FALL),
            Passive.special("Bouncy", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("Belly Flop", "Bounce high into the air and flop down on the spot you look at, throwing everyone around where you land into the air.", LEAP, 7, 6, 4.5, 18, 0, KNOCKUP),
            ab("Slime Spit", "Spit a long stream of sticky slime that splatters every enemy in its path.", BEAM, 7, 5, 1.2, 26, 0, NONE),
            ult("Mitosis", "Split into a dozen little slimes that bounce out in a wide fan. Each one smothers the first enemy it reaches.", VOLLEY, 75, 2, 1.0, 28, 12, NONE)),

    // ---- Epic
    VALKYRIE("Valkyrie", "Valkyrie", EPIC, Material.GOLDEN_SWORD, "⚜", "carried to Valhalla",
            "The chooser of the slain, on wings of silver. The Valkyrie hurls spears of light, dives on the worthy from the sky and calls her sisters down in a storm of golden spears.",
            Theme.of(0xE0E7FF, 0x1E3A8A, 0xFFD54A, Material.QUARTZ_BLOCK, Material.WHITE_STAINED_GLASS, "⚜ᛞᛏ✧",
                    Sound.ENTITY_PHANTOM_SWOOP, Sound.ITEM_TRIDENT_HIT),
            Passive.special("Silver Wings", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("Spear of Light", "Hurl a spear of pure light that pierces every enemy in a long line.", BEAM, 8, 5, 1.0, 36, 0, NONE),
            ab("Valkyrie's Dive", "Spread your wings, soar up and dive on the spot you look at, throwing everyone around where you land into the air.", LEAP, 8, 6, 5, 20, 0, KNOCKUP),
            ult("Ride of the Valkyries", "Call your sisters from the sky. For 4 seconds a storm of golden spears rains down on the spot you look at.", RAIN, 75, 3, 8, 30, 80, NONE)),

    SIREN("Siren", "Siren", EPIC, Material.NAUTILUS_SHELL, "♬", "lured into the deep",
            "A voice from the rocks that no sailor can resist. The Siren sings her enemies closer, drowns their powers in her song and drags them to her one note at a time.",
            Theme.of(0x4DD0E1, 0x0D1B3E, 0xF8BBD0, Material.DARK_PRISMARINE, Material.CYAN_STAINED_GLASS, "♬♪≈◌",
                    Sound.BLOCK_CONDUIT_ACTIVATE, Sound.ENTITY_ELDER_GUARDIAN_CURSE),
            Passive.effects("Sea-Born", "Permanent Water Breathing and Dolphin's Grace.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.WATER_BREATHING, 0),
                    new Passive.Buff(PotionEffectType.DOLPHINS_GRACE, 0)),
            ab("Enchanting Note", "Sing one perfect note. A ring of song bursts out around you and draws every enemy toward you.", NOVA, 7, 5, 5.5, 0, 0, PULL),
            ab("Singing Tide", "Send a singing wave rolling forward. It crashes over everyone in its path and silences their powers.", WAVE, 8, 5, 3.5, 18, 1, SILENCE),
            ult("Song of the Deep", "Sing to up to five enemies in front of you. Every second her song hurts them and everyone standing beside them, and draws them toward you.", HEX, 75, 1.8, 2.5, 24, 120, PULL)),

    MINOTAUR("Minotaur", "Minotaur", EPIC, Material.GOAT_HORN, "♉", "trampled",
            "The beast at the heart of the labyrinth. The Minotaur charges through everything in its way, walls its prey in with ancient stone and stamps the ground until it breaks.",
            Theme.of(0xC0392B, 0x3E2723, 0xD4A373, Material.MUD_BRICKS, Material.BROWN_STAINED_GLASS, "♉◆◇✠",
                    Sound.ENTITY_HOGLIN_ANGRY, Sound.ENTITY_RAVAGER_ATTACK),
            Passive.effect("Bull Hide", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Gore", "Lower your horns and charge forward, goring everyone in your path and throwing them into the air.", DASH, 6, 6, 2.5, 12, 0, KNOCKUP),
            ab("Labyrinth Wall", "Raise a wall of ancient stone in front of you for 5 seconds. Enemies who touch it are thrown back, and arrows bounce off it.", WALL, 13, 4, 4, 4, 100, NONE),
            ult("Stampede", "Stamp the ground until it breaks. Shockwaves of stone burst all across a huge area and throw everyone into the air, then it ends in one crushing blast.", CATACLYSM, 80, 3, 9, 0, 80, KNOCKUP)),

    WENDIGO("Wendigo", "Wendigo", EPIC, Material.PACKED_ICE, "Ψ", "devoured in the cold",
            "The hunger that walks the frozen woods. The Wendigo rakes its prey with frozen claws, drags them in to feed and buries the battlefield in a howling blizzard.",
            Theme.of(0xB3E5FC, 0x1B0F12, 0xC62828, Material.PACKED_ICE, Material.WHITE_STAINED_GLASS, "Ψ❄✶⁂",
                    Sound.ENTITY_POLAR_BEAR_WARNING, Sound.ENTITY_PLAYER_HURT_FREEZE),
            Passive.special("Endless Hunger", "Every enemy you kill heals you for 2❤.", Passive.Special.HEAL_ON_KILL),
            ab("Frozen Claws", "Rake the air with frozen claws. Everyone in the cone in front of you is cut and frozen.", CONE, 7, 6, 4.5, 9, 0, FREEZE),
            ab("Hungry Bite", "Lunge at the enemy you look at, bite down and drag them to your feet, feeding on them.", HOOK, 7, 5, 1.2, 20, 0, LIFESTEAL),
            ult("Whiteout", "A howling blizzard rolls forward for 6 seconds, dragging enemies in and freezing them every half second.", TORNADO, 75, 1.6, 4.5, 24, 120, FREEZE)),

    CLOCKWORK("Clockwork", "Clockwork", EPIC, Material.COMPARATOR, "⚙", "wound down",
            "Brass, springs and perfect timing. Clockwork flings spinning cogs, hides wind-up mines and builds turrets out of gears, and it winds itself up faster than anyone can keep pace.",
            Theme.of(0xD4A017, 0x3B2A14, 0x7FDBFF, Material.RAW_GOLD_BLOCK, Material.ORANGE_STAINED_GLASS, "⚙✣⊙◎",
                    Sound.BLOCK_PISTON_EXTEND, Sound.BLOCK_DISPENSER_LAUNCH),
            Passive.special("Overclocked", "All your cooldowns are 15% shorter.", Passive.Special.COOLDOWN_REDUCTION),
            ab("Cog Shot", "Fling a spinning cog. It cuts through every enemy on its way out, then whirls back to your hand and cuts them again.", BOOMERANG, 8, 4.5, 2.5, 20, 0, NONE),
            ab("Wind-up Mine", "Set a wind-up mine where you look. When an enemy comes close it springs, dragging everyone nearby in and throwing them into the air.", TRAP, 8, 6, 4, 22, 300, KNOCKUP),
            ult("Gear Turret", "Build a clockwork turret where you look. For 6 seconds it fires cogs at the three closest enemies every half second.", TOTEM, 70, 3, 10, 22, 120, NONE)),

    // ---- Legendary
    LEVIATHAN("Leviathan", "Leviathan", LEGENDARY, Material.CONDUIT, "♆", "swallowed by the deep",
            "The serpent older than the oceans. When the Leviathan rises the sea rises with it: waves that crush, jaws that drag their prey under and whirlpools that swallow everything.",
            Theme.of(0x0277BD, 0x01161E, 0x80FFEA, Material.PRISMARINE_BRICKS, Material.BLUE_STAINED_GLASS, "♆≋∿◎",
                    Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, Sound.ENTITY_GENERIC_SPLASH),
            Passive.effects("Abyssal", "Permanent Water Breathing, Dolphin's Grace and Conduit Power.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.WATER_BREATHING, 0),
                    new Passive.Buff(PotionEffectType.DOLPHINS_GRACE, 0),
                    new Passive.Buff(PotionEffectType.CONDUIT_POWER, 0)),
            ab("Tidal Crush", "Raise a towering wave and send it crashing forward over everyone in its path, throwing them off their feet.", WAVE, 8, 5, 4, 18, 1, KNOCKUP),
            ab("Abyssal Jaws", "The serpent's jaws close on the enemy you look at and drag them to your feet.", HOOK, 7, 5, 1.2, 22, 0, NONE),
            ult("Drowning Depths", "Open a whirlpool of the deep sea where you look. It drags every enemy in, crushes them with every pulse, then collapses.", SINGULARITY, 80, 1.8, 7, 24, 100, NONE)),

    CERBERUS("Cerberus", "Cerberus", LEGENDARY, Material.BLAZE_ROD, "∴", "torn apart by three jaws",
            "The three-headed hound at the gates of the underworld. Cerberus breathes hellfire from three throats, bounds through its prey like a hound off its chain and never lets anything leave.",
            Theme.of(0xFF3D00, 0x1A0000, 0xFFAB00, Material.NETHER_BRICKS, Material.RED_STAINED_GLASS, "∴✠◆✦",
                    Sound.ENTITY_WOLF_GROWL, Sound.ENTITY_BLAZE_SHOOT),
            Passive.special("Gatekeeper", "Every enemy you kill heals you for 2❤.", Passive.Special.HEAL_ON_KILL),
            ab("Triple Breath", "All three heads breathe hellfire at once. Everyone in the cone in front of you burns.", CONE, 7, 6, 4.5, 9, 0, BURN),
            ab("Hellhound Lunge", "Bound forward like a hound off its chain, tearing through everyone in your path and setting them alight.", DASH, 6, 6, 2.5, 12, 0, BURN),
            ult("Gates of Hell", "Tear open the gates of the underworld where you look. Chains of fire hold every enemy inside while hellfire burns them.", PRISON, 80, 1.8, 7, 22, 80, BURN)),

    GRYPHON("Gryphon", "Gryphon", LEGENDARY, Material.ELYTRA, "♛", "carried off",
            "Lion and eagle in one, master of the high winds. The Gryphon dives on its prey with talons of gold, cuts them with feathers sharp as blades and falls on them like a star.",
            Theme.of(0xFFC857, 0x5D4037, 0xE3F2FD, Material.HAY_BLOCK, Material.YELLOW_STAINED_GLASS, "♛✦⟡◇",
                    Sound.ENTITY_ENDER_DRAGON_FLAP, Sound.ENTITY_PLAYER_ATTACK_SWEEP),
            Passive.special("Skylord", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("Talon Dive", "Climb into the sky and dive on the spot you look at with your talons, slamming into everyone around where you land.", LEAP, 8, 6, 5, 22, 0, NONE),
            ab("Feather Blades", "Beat your wings and loose a fan of seven golden feathers. Each one cuts the first enemy it reaches.", VOLLEY, 6, 2, 0.8, 24, 7, NONE),
            ult("King of the Skies", "Soar so high you vanish, then dive like a falling star on the spot you look at. Your shadow grows on the ground, then you crash down and throw everything into the air.", METEOR, 80, 8, 8, 34, 40, KNOCKUP)),

    BEHEMOTH("Behemoth", "Behemoth", LEGENDARY, Material.RAVAGER_SPAWN_EGG, "⛰", "trampled into the earth",
            "A beast the size of a mountain. The Behemoth hurls boulders like pebbles, splits the ground with a single stamp and shakes the earth with every step.",
            Theme.of(0x8D6E63, 0x1B2A1B, 0xC5E1A5, Material.MOSSY_COBBLESTONE, Material.GREEN_STAINED_GLASS, "⛰▲◆▼",
                    Sound.ENTITY_WARDEN_ROAR, Sound.ENTITY_GENERIC_EXPLODE),
            Passive.effects("Colossus", "Permanent Resistance I and Strength I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.RESISTANCE, 0),
                    new Passive.Buff(PotionEffectType.STRENGTH, 0)),
            ab("Boulder Toss", "Rip a boulder out of the ground and hurl it. It bursts on impact and throws everyone around it into the air.", ORB, 8, 6, 3.5, 26, 1, KNOCKUP),
            ab("Earthshaker", "Stamp once and the ground splits in three lines in front of you. Spikes of rock burst out along them.", ERUPTION, 9, 6, 1.6, 15, 3, NONE),
            ult("World Breaker", "Roar until the ground shakes. A shockwave bursts out around you, then for 10 seconds you hit like a mountain and shrug off blows.", FRENZY, 75, 6, 6, 0, 200, KNOCKUP)),

    MANTICORE("Manticore", "Manticore", LEGENDARY, Material.SPIDER_EYE, "♏", "skewered",
            "A lion with a scorpion's tail and a mouthful of spines. The Manticore fires volleys of spines, strikes with its tail like a spear and fills the sky with a hail of spikes.",
            Theme.of(0xD84315, 0x2B1A0A, 0xB2FF59, Material.RED_SANDSTONE, Material.ORANGE_STAINED_GLASS, "♏✣⁎◆",
                    Sound.ENTITY_EVOKER_FANGS_ATTACK, Sound.ENTITY_ARROW_HIT),
            Passive.effects("Venomous", "You are immune to poison, and permanent Speed I.", Passive.Special.POISON_IMMUNE,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Spine Volley", "Flick your tail and fire a fan of six spines. Each one hits the first enemy it reaches.", VOLLEY, 6, 2, 0.8, 22, 6, NONE),
            ab("Tail Lance", "Strike with your tail like a spear: a lance of venom pierces every enemy in a long line.", BEAM, 8, 5, 1.0, 30, 0, NONE),
            ult("Hail of Spines", "Fling your spines high into the sky. For 4 seconds they rain down on the spot you look at and skewer everything beneath them.", RAIN, 80, 3.5, 8, 32, 80, NONE));

    /** How many abilities every player has at a time: ability 1, ability 2 and the ultimate (Erebus too, since 1.29.0). */
    public static final int SLOTS = 3;

    private final String displayName;
    /** The name the power had before 1.26.0, like "Void". */
    private final String oldName;
    private final Rarity rarity;
    private final Material icon;
    private final String glyph;
    private final String verb;
    private final String lore;
    private final Theme theme;
    private final Passive passive;
    /** Every ability a player of this power can choose from (the abilities first had before 1.29.0 come first). */
    private final AbilitySpec[] abilities;

    Power(String displayName, String oldName, Rarity rarity, Material icon, String glyph, String verb, String lore,
          Theme theme, Passive passive, AbilitySpec... abilities) {
        this.displayName = displayName;
        this.oldName = oldName;
        this.rarity = rarity;
        this.icon = icon;
        this.glyph = glyph;
        this.verb = verb;
        this.lore = lore;
        this.theme = theme;
        this.passive = passive;
        this.abilities = abilities.clone();
    }

    public String displayName() { return displayName; }
    public Rarity rarity() { return rarity; }
    public Material icon() { return icon; }
    public String glyph() { return glyph; }
    public String verb() { return verb; }
    public String lore() { return lore; }
    public Theme theme() { return theme; }
    public Passive passive() { return passive; }

    /** The name this power had before 1.26.0, like "Void" for Erebus. */
    public String oldName() { return oldName; }

    /** Its folder in config.yml before 1.26.0, like "void" (powers.void). */
    public String oldId() { return oldName.toLowerCase(Locale.ROOT); }

    /**
     * The rarity this power had before 1.26.0: Umbra and Starfall were in the top rarity with Erebus. Only used to work
     * out the default numbers of old versions, so an old config.yml is still updated correctly.
     */
    public Rarity rarityBefore126() {
        return this == UMBRA || this == STARFALL ? SECRET : rarity;
    }

    /**
     * The rarity this power had from 1.26.0 to 1.39.0: Eclipse (UMBRA) was Mythic then (1.40.0 put it back in VoidBorn).
     * Only used to work out the default numbers of those versions, so an older config.yml is still updated correctly.
     */
    public Rarity rarityBefore140() {
        return this == UMBRA ? MYTHIC : rarity;
    }

    /**
     * One ability of this power by its number in the list (1 to poolSize(), the same number as its folder in config.yml:
     * powers.<id>.abilities.<number>). Use PowerManager.spec(...) for the version with config changes.
     */
    public AbilitySpec ability(int number) {
        return abilities[Math.max(1, Math.min(abilities.length, number)) - 1];
    }

    /** How many abilities a player has at a time: 3 for every power (Erebus had 5 until 1.29.0). */
    public int abilityCount() {
        return SLOTS;
    }

    /** How many abilities (ultimates included) this power has to choose from: 8, Erebus 10. */
    public int poolSize() {
        return abilities.length;
    }

    /**
     * How many abilities this power had in 1.28.0 (3, Erebus 5): they are the first ones in its list. Only used to bring
     * an old config.yml up to date and to mark the abilities added in 1.29.0 as new. A power added later came with all
     * of its abilities, so for it this is all of them.
     */
    public int originalCount() {
        if (addedIn132() || addedIn140()) return abilities.length;
        return this == EREBUS ? 5 : 3;
    }

    /** True for an ability added in 1.29.0 (the choice menu shows a NEW badge on it). */
    public boolean isNew(int number) {
        return number > originalCount() && number <= abilities.length;
    }

    /** True for the ten powers added in 1.32.0 (Bramble, Torrent, Miasma, Volt, Echo, Alchemist, Drakon, Reaper, Fenrir, Djinn). */
    public boolean addedIn132() {
        return switch (this) {
            case BRAMBLE, TORRENT, MIASMA, VOLT, ECHO, ALCHEMIST, DRAKON, REAPER, FENRIR, DJINN -> true;
            default -> false;
        };
    }

    /**
     * True for the twenty powers added in 1.40.0: Spore, Hive, Forge, Reef, Crow (Common), Lodestone, Puppeteer, Sandman,
     * Wisp, Ooze (Rare), Valkyrie, Siren, Minotaur, Wendigo, Clockwork (Epic), Leviathan, Cerberus, Gryphon, Behemoth and
     * Manticore (Legendary). They have only the three abilities they use (2 and an ultimate).
     */
    public boolean addedIn140() {
        return switch (this) {
            case SPORE, HIVE, FORGE, REEF, CROW, LODESTONE, PUPPETEER, SANDMAN, WISP, OOZE, VALKYRIE, SIREN, MINOTAUR,
                 WENDIGO, CLOCKWORK, LEVIATHAN, CERBERUS, GRYPHON, BEHEMOTH, MANTICORE -> true;
            default -> false;
        };
    }

    /** True if the ability with this number is an ultimate. */
    public boolean isUltimate(int number) {
        return ability(number).ultimate();
    }

    /** True for the slot that holds the ultimate (slot 3). */
    public static boolean isUltimateSlot(int slot) {
        return slot == SLOTS;
    }

    /** The numbers of every ability (ultimate = false) or every ultimate (true) this power has, in list order. */
    public List<Integer> choices(boolean ultimate) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < abilities.length; i++) {
            if (abilities[i].ultimate() == ultimate) out.add(i + 1);
        }
        return out;
    }

    /**
     * The ability a slot has when players don't choose (choices.enabled: false): the abilities the power had before
     * 1.29.0, so slot 1 and 2 are its first two abilities and slot 3 its first ultimate.
     */
    public int defaultAbility(int slot) {
        List<Integer> list = choices(isUltimateSlot(slot));
        if (list.isEmpty()) return 0;
        int index = isUltimateSlot(slot) ? 0 : Math.max(0, Math.min(list.size() - 1, slot - 1));
        return list.get(index);
    }

    /**
     * The strongest power: it gets extra effect layers in AbilityEngine and Displays. Up to 1.28.0 that code asked for
     * "a power with 5 abilities", which was only Erebus; every power has 3 slots now.
     */
    public boolean topTier() {
        return this == EREBUS;
    }

    /**
     * The keys everybody starts with (each player can pick their own in /power -> Controls, see PowerManager.combos).
     * controls.layout: shift (the default since 1.17.1). F on its own swaps items between your hands like normal. Hold
     * Shift and tap F once, twice or three times for abilities 1 to 3. (The 5-key layouts are from when Erebus had 5
     * abilities; they are only kept so nothing that asks for them breaks.)
     */
    private static final Combo[] SHIFT_3 = {Combo.SHIFT_F, Combo.SHIFT_F2, Combo.SHIFT_F3};
    private static final Combo[] SHIFT_5 = {Combo.SHIFT_F, Combo.SHIFT_F2, Combo.SHIFT_F3, Combo.F3, Combo.F2};
    /** controls.layout: classic. F alone casts too, so it never swaps hands: F, Shift+F, Shift+F F. */
    private static final Combo[] CLASSIC_3 = {Combo.F, Combo.SHIFT_F, Combo.SHIFT_F2};
    private static final Combo[] CLASSIC_5 = {Combo.F, Combo.SHIFT_F, Combo.SHIFT_F3, Combo.SHIFT_F2, Combo.F2};

    /** True = the shift controls, false = the classic ones. Set from controls.layout whenever config.yml is loaded. */
    private static volatile boolean shiftLayout = true;

    public static void useShiftLayout(boolean shift) {
        shiftLayout = shift;
    }

    /** True if the server's keys are the shift controls (F on its own swaps hands like normal). */
    public static boolean shiftLayout() {
        return shiftLayout;
    }

    /** The keys a player starts with for a power with this many abilities (3; 5 is only for old saved keys). */
    public static Combo[] defaultCombos(int abilityCount) {
        if (abilityCount >= 5) return (shiftLayout ? SHIFT_5 : CLASSIC_5).clone();
        return (shiftLayout ? SHIFT_3 : CLASSIC_3).clone();
    }

    /** True if any ability this power can have (chosen or not) is of this type. */
    public boolean hasArchetype(Archetype type) {
        for (AbilitySpec a : abilities) if (a.type() == type) return true;
        return false;
    }

    /**
     * Its folder in config.yml (powers.<id>) and its name in commands: the constant's name in lower case, except Void,
     * whose constant is still called EREBUS (saved players use it) but whose folder is powers.void since 1.34.0.
     */
    public String id() {
        if (this == EREBUS) return "void";
        // 1.40.0: Umbra is called Eclipse again, and its folder is powers.eclipse (the constant stays UMBRA)
        if (this == UMBRA) return "eclipse";
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.text(glyph + " " + displayName, theme.text())
                .decoration(TextDecoration.BOLD, true)
                .decoration(TextDecoration.ITALIC, false);
    }

    /** A power from its id or name, new or old: "void", "Void" and "erebus" (its name from 1.26.0 to 1.33.0) all give Void. */
    public static Power fromId(String id) {
        if (id == null) return null;
        String s = id.trim();
        for (Power p : values()) {
            if (p.name().equalsIgnoreCase(s) || p.displayName.equalsIgnoreCase(s) || p.oldName.equalsIgnoreCase(s)) return p;
        }
        return null;
    }
}
