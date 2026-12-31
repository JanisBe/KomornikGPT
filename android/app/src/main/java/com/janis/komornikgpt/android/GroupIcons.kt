package com.janis.komornikgpt.android

import androidx.annotation.DrawableRes

internal data class GroupIcon(val label: String, @DrawableRes val drawable: Int)

// Tabler Icons Outline 3.65.0 (MIT), see assets/Tabler-Icons-LICENSE.txt.
internal val groupIcons = linkedMapOf(
    "groups" to GroupIcon("Grupa", R.drawable.tabler_users),
    "home" to GroupIcon("Dom", R.drawable.tabler_home),
    "flight" to GroupIcon("Podróż", R.drawable.tabler_plane),
    "restaurant" to GroupIcon("Jedzenie", R.drawable.tabler_tools_kitchen_2),
    "directions_car" to GroupIcon("Samochód", R.drawable.tabler_car),
    "pets" to GroupIcon("Zwierzęta", R.drawable.tabler_paw),
    "sports_soccer" to GroupIcon("Sport", R.drawable.tabler_ball_football),
    "celebration" to GroupIcon("Impreza", R.drawable.tabler_confetti),
    "work" to GroupIcon("Praca", R.drawable.tabler_briefcase),
    "favorite" to GroupIcon("Serce", R.drawable.tabler_heart),
    "family" to GroupIcon("Rodzina", R.drawable.tabler_users_group),
    "baby" to GroupIcon("Dzieci", R.drawable.tabler_baby_carriage),
    "school" to GroupIcon("Nauka", R.drawable.tabler_school),
    "shopping" to GroupIcon("Zakupy", R.drawable.tabler_shopping_cart),
    "coffee" to GroupIcon("Kawiarnia", R.drawable.tabler_coffee),
    "beer" to GroupIcon("Pub", R.drawable.tabler_beer),
    "music" to GroupIcon("Muzyka", R.drawable.tabler_music),
    "movie" to GroupIcon("Kino", R.drawable.tabler_movie),
    "games" to GroupIcon("Gry", R.drawable.tabler_device_gamepad_2),
    "fitness" to GroupIcon("Siłownia", R.drawable.tabler_barbell),
    "bike" to GroupIcon("Rower", R.drawable.tabler_bike),
    "mountains" to GroupIcon("Góry", R.drawable.tabler_mountain),
    "camping" to GroupIcon("Kemping", R.drawable.tabler_tent),
    "beach" to GroupIcon("Plaża", R.drawable.tabler_beach),
    "sailing" to GroupIcon("Żagle", R.drawable.tabler_sailboat),
    "train" to GroupIcon("Pociąg", R.drawable.tabler_train),
    "hotel" to GroupIcon("Hotel", R.drawable.tabler_bed),
    "garden" to GroupIcon("Ogród", R.drawable.tabler_plant),
    "renovation" to GroupIcon("Remont", R.drawable.tabler_tools),
    "savings" to GroupIcon("Oszczędności", R.drawable.tabler_pig_money),
)
