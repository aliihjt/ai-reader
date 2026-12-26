package io.github.aliihjt.aireader;

/** What this edition of the app may do. This one is for GitHub; src/bazaar has the Cafe Bazaar edition. */
final class Store {
    /** Updates itself from GitHub (Settings › App update). */
    static final boolean SELF_UPDATE = true;
    /** Offers to install an AI's own app from a store page. */
    static final boolean APP_LINKS = true;
    /** The donation page, or null for none. */
    static final String DONATE = "https://nowpayments.io/donation/aliihjt";

    private Store() {
    }
}
