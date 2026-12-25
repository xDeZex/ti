package orrery.catalog

/** The units that belong to no player. */
object NeutralUnits {
    val faction = FactionId("neutral")

    /** The order in which neutral ships are lost: by their place on the neutral units' card, whatever their dice. */
    val lossOrder = listOf(
        UnitType.Fighter,
        UnitType.Destroyer,
        UnitType.Cruiser,
        UnitType.Carrier,
        UnitType.Dreadnought,
        UnitType.WarSun,
        UnitType.Flagship,
    )
}
