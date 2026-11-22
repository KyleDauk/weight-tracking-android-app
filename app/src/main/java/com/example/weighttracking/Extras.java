/*
 * File:     Extras.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Intent extra keys shared across screens.
 */
package com.example.weighttracking;

/**
 * Intent extra keys, defined once so the key used to write a value always
 * matches the key used to read it.
 *
 * Version 2.0 removed USER_ID. The signed-in user is now held by
 * SessionManager, so the id is no longer copied through every Intent.
 */
public final class Extras {

    private Extras() {
    }

    /** The weights row id being edited. Its absence means "add" mode. */
    public static final String ENTRY_ID = "com.example.weighttracking.extra.ENTRY_ID";

    /** The date text of the row being edited, used to prefill the form. */
    public static final String ENTRY_DATE = "com.example.weighttracking.extra.ENTRY_DATE";

    /** The weight value of the row being edited, used to prefill the form. */
    public static final String ENTRY_VALUE = "com.example.weighttracking.extra.ENTRY_VALUE";

    /** Set on the login Intent when a session timed out, so the screen can say why. */
    public static final String SESSION_EXPIRED = "com.example.weighttracking.extra.SESSION_EXPIRED";
}
