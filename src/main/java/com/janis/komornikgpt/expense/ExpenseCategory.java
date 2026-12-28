package com.janis.komornikgpt.expense;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

@Getter
public enum ExpenseCategory {
    // Main category constants are defined as enum values with their subcategories

    // Main category: No Category
    NO_CATEGORY_GENERAL(Labels.NO_CATEGORY, "Ogólne", "category"),

    // Main category: Home
    HOME_APPLIANCES(Labels.HOME, "AGD", "kitchen"),
    HOME_RENT(Labels.HOME, "Czynsz", "home"),
    HOME_ELECTRONICS(Labels.HOME, "Elektronika", "devices"),
    HOME_OTHER(Labels.HOME, "Inne", Labels.MORE_ICON),
    HOME_MORTGAGE(Labels.HOME, "Kredyt", "account_balance"),
    HOME_FURNITURE(Labels.HOME, "Meble", "chair"),
    HOME_SERVICES(Labels.HOME, "Usługi", "handyman"),
    HOME_MAINTENANCE(Labels.HOME, "Utrzymanie", "build"),
    HOME_PETS(Labels.HOME, "Zwierzęta", "pets"),

    // Main category: Entertainment
    ENTERTAINMENT_MOVIES(Labels.ENTERTAINMENT, "Filmy", "movie"),
    ENTERTAINMENT_GAMES(Labels.ENTERTAINMENT, "Gry", "sports_esports"),
    ENTERTAINMENT_OTHER(Labels.ENTERTAINMENT, "Inne", Labels.MORE_ICON),
    ENTERTAINMENT_MUSIC(Labels.ENTERTAINMENT, "Muzyka", "music_note"),
    ENTERTAINMENT_SPORTS(Labels.ENTERTAINMENT, "Sporty", "sports_soccer"),

    // Main category: Life
    LIFE_EDUCATION(Labels.LIFE, "Edukacja", "school"),
    LIFE_OTHER(Labels.LIFE, "Inne", Labels.MORE_ICON),
    LIFE_CHILDCARE(Labels.LIFE, "Opieka nad dziećmi", "child_care"),
    LIFE_TAXES(Labels.LIFE, "Podatki", "receipt_long"),
    LIFE_GIFTS(Labels.LIFE, "Prezenty", "card_giftcard"),
    LIFE_INSURANCE(Labels.LIFE, "Ubezpieczenie", "health_and_safety"),
    LIFE_CLOTHING(Labels.LIFE, "Ubrania", "checkroom"),
    LIFE_MEDICAL(Labels.LIFE, "Wydatki medyczne", "medical_services"),

    // Main category: Food and Drinks
    FOOD_ALCOHOL(Labels.FOOD_DRINKS, "Alkohol", "liquor"),
    FOOD_GROCERIES(Labels.FOOD_DRINKS, "Artykuły spożywcze", "shopping_basket"),
    FOOD_OTHER(Labels.FOOD_DRINKS, "Inne", Labels.MORE_ICON),
    FOOD_RESTAURANT(Labels.FOOD_DRINKS, "Jedzenie na mieście", "restaurant");

    ExpenseCategory(String mainCategory, String subCategory, String icon) {
        this.mainCategory = mainCategory;
        this.subCategory = subCategory;
        this.icon = icon;
        this.parentCategory = Labels.NO_CATEGORY.equals(mainCategory) ? null : mainCategory;
    }

    private final String mainCategory;
    private final String subCategory;
    private final String icon;
    private final String parentCategory;

    /**
     * Get all main categories
     *
     * @return List of main category names
     */
    public static List<String> getMainCategories() {
        return List.of(Labels.HOME, Labels.ENTERTAINMENT, Labels.LIFE, Labels.FOOD_DRINKS, Labels.NO_CATEGORY);
    }

    /**
     * Get all subcategories for a given main category
     *
     * @param mainCategory The main category name
     * @return List of ExpenseCategory objects belonging to the main category
     */
    public static List<ExpenseCategory> getSubcategoriesFor(String mainCategory) {
        return Arrays.stream(ExpenseCategory.values())
                .filter(category -> category.getMainCategory().equals(mainCategory))
                .toList();
    }

    private static final class Labels {
        private static final String HOME = "Dom";
        private static final String ENTERTAINMENT = "Rozrywka";
        private static final String LIFE = "Życie";
        private static final String FOOD_DRINKS = "Jedzenie i napoje";
        private static final String NO_CATEGORY = "Bez Kategorii";
        private static final String MORE_ICON = "more_horiz";
    }

    /**
     * Find a category by main and subcategory names
     *
     * @param mainCategory The main category name
     * @param subCategory  The subcategory name
     * @return The matching ExpenseCategory or null if not found
     */
    public static ExpenseCategory findCategory(String mainCategory, String subCategory) {
        return Arrays.stream(ExpenseCategory.values())
                .filter(category -> category.getMainCategory().equals(mainCategory)
                        && category.getSubCategory().equals(subCategory))
                .findFirst()
                .orElse(NO_CATEGORY_GENERAL);
    }
}
