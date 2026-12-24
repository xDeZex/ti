package orrery.combat

import kotlin.test.Test
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

/**
 * The odds against those of a separate simulator, written from docs/rules by someone who had not seen this engine:
 * 500,000 combats a case, so its numbers are good to about 0.002.
 */
class ReferenceTest {
    @Test
    fun `sustain`() = space(
        party(Cruiser to 1),
        party(Dreadnought to 1),
    ).assertOdds(0.0443, 0.0665, 0.8893, within = 0.004)

    @Test
    fun `barrage`() = space(
        party(Destroyer to 2),
        party(Fighter to 4),
    ).assertOdds(0.1924, 0.0186, 0.7889, within = 0.004)

    @Test
    fun `upgraded barrage`() = space(
        party(Destroyer to 2, Carrier to 1, Fighter to 3).copy(upgraded = setOf(Destroyer)),
        party(Dreadnought to 1, Fighter to 6),
    ).assertOdds(0.5856, 0.0262, 0.3882, within = 0.004)

    @Test
    fun `space cannon`() = space(
        party(Cruiser to 3),
        party(Cruiser to 2, Pds to 2),
    ).assertOdds(0.4454, 0.0791, 0.4754, within = 0.004)

    @Test
    fun `war sun`() = space(
        party(WarSun to 1, Fighter to 2),
        party(Dreadnought to 2, Carrier to 1, Fighter to 4),
    ).assertOdds(0.0771, 0.1004, 0.8225, within = 0.004)

    @Test
    fun `a bonus`() = space(
        party(Dreadnought to 2, Cruiser to 2),
        party(Dreadnought to 2, Cruiser to 2).copy(bonus = 1),
    ).assertOdds(0.2929, 0.0715, 0.6357, within = 0.004)

    @Test
    fun `rerolls`() = space(
        party(Cruiser to 3).copy(reroll = true),
        party(Cruiser to 3),
    ).assertOdds(0.7340, 0.0888, 0.1772, within = 0.004)

    @Test
    fun `two rounds`() = space(
        party(WarSun to 1, Fighter to 2),
        party(Dreadnought to 2, Carrier to 1, Fighter to 4),
        rounds = 2,
    ).assertOdds(0.0021, 0.0008, 0.6685, undecided = 0.3287, within = 0.004)

    @Test
    fun `L1Z1X flagship`() = space(
        party(Flagship to 1, Dreadnought to 2).of("l1z1x"),
        party(Cruiser to 2, Fighter to 5),
    ).assertOdds(0.8690, 0.0236, 0.1074, within = 0.004)

    @Test
    fun `Jol-Nar flagship`() = space(
        party(Flagship to 1, Cruiser to 2).of("jolnar"),
        party(Dreadnought to 2, Fighter to 2),
    ).assertOdds(0.3433, 0.1577, 0.4991, within = 0.004)

    @Test
    fun `Winnu flagship`() = space(
        party(Flagship to 1, Cruiser to 1).of("winnu"),
        party(Cruiser to 3, Fighter to 4),
    ).assertOdds(0.0325, 0.0172, 0.9503, within = 0.004)

    @Test
    fun `Mentak flagship and Ambush`() = space(
        party(Flagship to 1, Cruiser to 2).of("mentak"),
        party(Dreadnought to 2, Carrier to 1),
    ).assertOdds(0.8812, 0.0454, 0.0734, within = 0.004)

    @Test
    fun `Sardakk and Letnev flagships`() = space(
        party(Flagship to 1, Dreadnought to 1, Fighter to 2).of("sardakk"),
        party(Flagship to 1, Destroyer to 2).of("letnev"),
    ).assertOdds(0.7274, 0.0801, 0.1925, within = 0.004)

    @Test
    fun `Yin flagship`() = space(
        party(Flagship to 1, Fighter to 2).of("yin"),
        party(Cruiser to 2, Dreadnought to 1),
    ).assertOdds(0.1631, 0.8369, 0.0000, within = 0.004)

    @Test
    fun `Raid Formation`() = space(
        party(Destroyer to 2).of("argent").copy(upgraded = setOf(Destroyer)),
        party(Fighter to 1, Dreadnought to 2),
    ).assertOdds(0.1649, 0.1089, 0.7262, within = 0.004)

    @Test
    fun `Assault Cannon and Duranium Armor`() = space(
        party(Cruiser to 3).using("asc"),
        party(Dreadnought to 1, Fighter to 2, Cruiser to 1).using("da"),
    ).assertOdds(0.1673, 0.0252, 0.8076, within = 0.004)

    @Test
    fun `Non-Euclidean Shielding`() = space(
        party(Dreadnought to 2, Fighter to 2).of("letnev").using("nes"),
        party(WarSun to 1, Cruiser to 1),
    ).assertOdds(0.7332, 0.1444, 0.1223, within = 0.004)

    @Test
    fun `bombardment`() = ground(
        party(Infantry to 4, Mech to 1, Dreadnought to 2).of("hacan"),
        party(Infantry to 3, Mech to 1).of("hacan"),
    ).assertOdds(0.8902, 0.0195, 0.0903, within = 0.004)

    @Test
    fun `planetary shield`() = ground(
        party(Infantry to 4, Mech to 1, Dreadnought to 2).of("hacan"),
        party(Infantry to 3, Mech to 1, Pds to 1).of("hacan"),
    ).assertOdds(0.6399, 0.0433, 0.3168, within = 0.004)

    @Test
    fun `war sun over PDS`() = ground(
        party(Infantry to 3, WarSun to 1),
        party(Infantry to 4, Pds to 2),
    ).assertOdds(0.5975, 0.0573, 0.3452, within = 0.004)

    @Test
    fun `X-89`() = ground(
        party(Infantry to 4, Dreadnought to 1).using("x89c4"),
        party(Infantry to 5),
    ).assertOdds(0.7701, 0.0249, 0.2050, within = 0.004)

    @Test
    fun `Harrow`() = ground(
        party(Infantry to 3, Dreadnought to 2).of("l1z1x"),
        party(Infantry to 5),
    ).assertOdds(0.7155, 0.0949, 0.1896, within = 0.004)

    @Test
    fun `Sardakk mechs`() = ground(
        party(Infantry to 2, Mech to 2).of("sardakk"),
        party(Infantry to 5, Mech to 1).of("hacan"),
    ).assertOdds(0.7758, 0.0418, 0.1825, within = 0.004)

    @Test
    fun `Hel-Titan`() = ground(
        party(Infantry to 5),
        party(Pds to 1, Infantry to 2).of("titans"),
    ).assertOdds(0.6205, 0.0308, 0.3486, within = 0.004)

    @Test
    fun `Jol-Nar mech`() = ground(
        party(Infantry to 3, Mech to 1).of("jolnar"),
        party(Infantry to 4),
    ).assertOdds(0.7552, 0.0254, 0.2194, within = 0.004)

    @Test
    fun `space cannon technologies`() = space(
        party(Cruiser to 3).using("amd"),
        party(Cruiser to 2, Pds to 2).copy(upgraded = setOf(Pds)).using("ps", "gls"),
    ).assertOdds(0.2964, 0.0652, 0.6384, within = 0.004)

    @Test
    fun `Naaz-Rokha flagship`() = space(
        party(Flagship to 1, Mech to 2).of("naaz"),
        party(Cruiser to 3),
    ).assertOdds(0.9000, 0.0232, 0.0768, within = 0.004)

    @Test
    fun `the Letnev flagship does not repair what a barrage did`() = assertAgrees(
        "Raid Formation at the Letnev flagship",
        Matchup(
            attacker = party(Destroyer to 2).of("argent").upgraded(Destroyer),
            defender = party(Flagship to 1).of("letnev"),
        ),
    )
}
