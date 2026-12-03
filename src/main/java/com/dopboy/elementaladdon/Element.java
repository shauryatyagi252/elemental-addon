package com.dopboy.elementaladdon;

import net.kyori.adventure.text.format.NamedTextColor;

public enum Element {
    FIRE(NamedTextColor.RED, "Lava Spout", "Comet Crash", "Fire Wall", "Molten Armor", "Hellfire Nova"),
    WATER(NamedTextColor.BLUE, "Water Whip", "Tsunami", "Tidal Surf", "Frost Nova", "Aqua Prison"),
    EARTH(NamedTextColor.DARK_GREEN, "Boulder Grenade", "Earthquake", "Flying Platform", "Colosseum", "Terraform"),
    AIR(NamedTextColor.WHITE, "Gale Gust", "Tornado", "Wind Dash", "Updraft", "Suffocate"),
    LIGHT(NamedTextColor.YELLOW, "Searing Ray", "Holy Nova", "Flashbang", "Light Dash", "Heavenly Smite"),
    LIFE(NamedTextColor.GREEN, "Nature's Grasp", "Verdant Pulse", "Healing Blossom", "Entangling Roots", "Tree of Life"),
    TIME(NamedTextColor.LIGHT_PURPLE, "Time Rewind", "Time Bomb", "Chrono Stasis", "Temporal Dash", "Time Warp"),
    POWER(NamedTextColor.GOLD, "Power Strike", "Berserker Rage", "Titan Leap", "Iron Skin", "Ground Smash");

    public final NamedTextColor color;
    private final String[] abilities;

    Element(NamedTextColor color, String... abilities) {
        this.color = color;
        this.abilities = abilities;
    }

    public String display() {
        return name().charAt(0) + name().substring(1).toLowerCase();
    }

    /** slot is 1-5 */
    public String ability(int slot) {
        return abilities[slot - 1];
    }

    public static Element parse(String s) {
        if (s == null) return null;
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
