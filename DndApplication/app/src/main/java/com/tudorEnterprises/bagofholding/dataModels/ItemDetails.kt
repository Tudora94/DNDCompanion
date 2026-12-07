package com.tudorEnterprises.bagofholding.dataModels

/**
 * An item's details (#176), matching the server's ItemDetails. Every field has a default so a response from an
 * older server, or an item made before these existed, still reads.
 */
data class ItemDetails(
    /** What players see while the item is unidentified. Only the GM receives it. */
    val shownName: String? = null,
    val nameRevealed: Boolean = true,
    val category: Int? = null,
    /** Null for players while the item is unidentified. */
    val rarity: Int? = null,
    val attunement: Boolean = false,
    val quantity: Int = 1,
    val maxCharges: Int? = null,
    val charges: Int? = null,
    val chargeRecovery: Int = 0,
    val damage: String? = null,
    val properties: String? = null,
    val armorClass: Int? = null,
    val useEffect: Int = 0,
    val useRoll: String? = null,
    /** A magic weapon's +1 to +3 on attack and damage rolls (#221). 0 for players while the item is unidentified. */
    val magicBonus: Int = 0,
) {
    /** True while players see the shown name instead of the real one. */
    val isUnidentified: Boolean get() = !nameRevealed && !shownName.isNullOrBlank()
    val hasCharges: Boolean get() = (maxCharges ?: 0) > 0
}

enum class ItemCategory(val value: Int, val label: String) {
    Weapon(1, "Weapon"), Armour(2, "Armour"), Wondrous(3, "Wondrous"), Consumable(4, "Consumable"), Gear(5, "Gear");

    companion object {
        fun fromValue(value: Int?): ItemCategory? = entries.firstOrNull { it.value == value }
    }
}

enum class ItemRarity(val value: Int, val label: String) {
    Common(1, "Common"), Uncommon(2, "Uncommon"), Rare(3, "Rare"), VeryRare(4, "Very rare"), Legendary(5, "Legendary"), Artifact(6, "Artifact");

    companion object {
        fun fromValue(value: Int?): ItemRarity? = entries.firstOrNull { it.value == value }
    }
}

enum class ChargeRecovery(val value: Int, val label: String) {
    Never(0, "Never"), Dawn(1, "At dawn"), LongRest(2, "After a long rest"), ShortRest(3, "After a short rest");

    companion object {
        fun fromValue(value: Int): ChargeRecovery = entries.firstOrNull { it.value == value } ?: Never
    }
}

enum class UseEffect(val value: Int, val label: String) {
    None(0, "Nothing"), Heals(1, "Heals"), Damage(2, "Deals damage"), Other(3, "Other");

    companion object {
        fun fromValue(value: Int): UseEffect = entries.firstOrNull { it.value == value } ?: None
    }
}

/** One line for an item row or header: category, rarity and attunement, e.g. "Wondrous · Rare · Attunement". */
fun ItemDetails.summary(): String = listOfNotNull(
    ItemCategory.fromValue(category)?.label,
    ItemRarity.fromValue(rarity)?.label,
    if (attunement) "Attunement" else null,
    if (quantity > 1) "×$quantity" else null,
).joinToString(" · ")

/**
 * Tidies details before they're saved: blank text becomes null, quantity is at least 1, charges stay within
 * 0..maxCharges, and fields that don't apply to the category are cleared (damage and a magic bonus only for weapons, AC only for
 * armour, a use effect only for consumables). [refill] fills the charges, as for a new item.
 */
fun ItemDetails.cleaned(refill: Boolean = false): ItemDetails {
    val category = ItemCategory.fromValue(category)
    val max = maxCharges?.takeIf { it > 0 }
    return copy(
        shownName = shownName?.trim()?.takeIf { it.isNotEmpty() },
        nameRevealed = nameRevealed || shownName.isNullOrBlank(),
        category = category?.value,
        rarity = ItemRarity.fromValue(rarity)?.value,
        quantity = quantity.coerceAtLeast(1),
        maxCharges = max,
        charges = max?.let { if (refill) it else (charges ?: it).coerceIn(0, it) },
        chargeRecovery = if (max == null) 0 else ChargeRecovery.fromValue(chargeRecovery).value,
        damage = damage?.trim()?.takeIf { it.isNotEmpty() && category == ItemCategory.Weapon },
        properties = properties?.trim()?.takeIf { it.isNotEmpty() && category == ItemCategory.Weapon },
        armorClass = armorClass?.takeIf { it > 0 && category == ItemCategory.Armour },
        useEffect = if (category == ItemCategory.Consumable) UseEffect.fromValue(useEffect).value else 0,
        useRoll = useRoll?.trim()?.takeIf { it.isNotEmpty() && category == ItemCategory.Consumable && useEffect != 0 },
        magicBonus = if (category == ItemCategory.Weapon) magicBonus.coerceIn(0, 3) else 0,
    )
}

/** The stat line for an item's page, e.g. "1d8 slashing · Versatile", "AC 14" or "Heals 2d4+2". Empty if none. */
fun ItemDetails.statLine(): String = when (ItemCategory.fromValue(category)) {
    ItemCategory.Weapon -> listOfNotNull(magicBonus.takeIf { it > 0 }?.let { "+$it" }, damage, properties).joinToString(" · ")
    ItemCategory.Armour -> armorClass?.let { "AC $it" } ?: ""
    ItemCategory.Consumable -> when (UseEffect.fromValue(useEffect)) {
        UseEffect.None -> ""
        UseEffect.Other -> useRoll ?: ""
        else -> listOfNotNull(UseEffect.fromValue(useEffect).label, useRoll).joinToString(" ")
    }
    else -> ""
}
