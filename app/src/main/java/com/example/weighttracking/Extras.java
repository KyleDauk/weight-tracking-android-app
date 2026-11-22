package com.example.weighttracking;

/**
 * Intent extra keys shared across activities.
 *
 * Centralizing these in one place means a typo in the key used to put a
 * value into an Intent cannot silently fail to match the key used to read
 * it back in the activity that receives it.
 */
public final class Extras {

    private Extras() {
    }

    /** The signed-in user's row id in the users table. Set by LoginActivity
     *  on every successful log in or account creation, and forwarded by
     *  every activity that launches another so the whole app stays scoped
     *  to one user's data. */
    public static final String USER_ID = "com.example.weighttracking.extra.USER_ID";

    /** The weights row id being edited. Present only when WeightGridActivity
     *  opens AddWeightActivity on an existing row; its absence is how
     *  AddWeightActivity tells "add" and "edit" apart. */
    public static final String ENTRY_ID = "com.example.weighttracking.extra.ENTRY_ID";

    /** The date string of the row being edited, used to prefill the form. */
    public static final String ENTRY_DATE = "com.example.weighttracking.extra.ENTRY_DATE";

    /** The weight value of the row being edited, used to prefill the form. */
    public static final String ENTRY_VALUE = "com.example.weighttracking.extra.ENTRY_VALUE";
}
